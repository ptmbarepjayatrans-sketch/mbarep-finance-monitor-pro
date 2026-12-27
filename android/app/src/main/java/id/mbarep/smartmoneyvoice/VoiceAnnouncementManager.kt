package id.mbarep.smartmoneyvoice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.sin

/**
 * One process-wide voice pipeline for every announcement source.
 * Transaction jobs are served before optional test announcements; only one audio item plays at a time.
 */
object VoiceAnnouncementManager {
    private data class Job(val context: Context, val endpoint: String, val text: String, val transaction: Boolean, val generation: Long, val onFinished: (() -> Unit)?)
    private val transactions = LinkedBlockingQueue<Job>()
    private val general = LinkedBlockingQueue<Job>()
    private val main = Handler(Looper.getMainLooper())
    private const val MAX_TRANSACTION_QUEUE = 32
    private const val MAX_GENERAL_QUEUE = 8
    @Volatile private var workerStarted = false
    @Volatile private var stopGeneration = 0L
    private var activeStop: (() -> Unit)? = null
    @Volatile private var activeChime: MediaPlayer? = null

    @Synchronized private fun startWorker() {
        if (workerStarted) return
        workerStarted = true
        Thread({
            while (true) {
                try {
                    // Block instead of polling: a transaction is picked up immediately when queued.
                    val job = transactions.poll(250, TimeUnit.MILLISECONDS) ?: general.poll()
                    if (job != null) process(job)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return@Thread
                } catch (e: Exception) {
                    Log.e("SmartMoneyVoice", "Voice queue worker failed", e)
                }
            }
        }, "SmartMoneyVoice-Queue").apply { isDaemon = true }.start()
    }

    fun enqueue(context: Context, endpoint: String, text: String, transaction: Boolean = false, onFinished: (() -> Unit)? = null) {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val localVoice = prefs.getString("voice_provider", "local_nina") == "local_nina"
        if ((!localVoice && !endpoint.startsWith("https://")) || text.isBlank()) return
        val job = Job(context.applicationContext, endpoint, text.take(600), transaction, stopGeneration, onFinished)
        val queue = if (transaction) transactions else general
        val limit = if (transaction) MAX_TRANSACTION_QUEUE else MAX_GENERAL_QUEUE
        synchronized(queue) {
            while (queue.size >= limit) {
                val dropped = queue.poll()
                if (dropped != null) Log.w("SmartMoneyVoice", "Oldest queued announcement dropped to keep the queue bounded")
            }
            queue.offer(job)
        }
        startWorker()
    }

    /** Immediately stop current speech and discard pending announcements. */
    fun stopAll() {
        stopGeneration += 1L
        synchronized(transactions) { transactions.clear() }
        synchronized(general) { general.clear() }
        main.post {
            try { activeChime?.stop() } catch (_: Exception) {}
            try { activeChime?.release() } catch (_: Exception) {}
            activeChime = null
            activeStop?.invoke()
        }
    }

    private fun process(job: Job) {
        var connection: HttpURLConnection? = null
        var file: File? = null
        var completionSent = false
        var wakeLock: PowerManager.WakeLock? = null
        try {
            val power = job.context.getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MitraAbadi:TransactionVoice")
            wakeLock.acquire(180_000L)
            val prefs = job.context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            if (job.transaction && !prefs.getBoolean("voice_enabled", true)) return
            val localVoice = prefs.getString("voice_provider", "local_nina") == "local_nina"
            if (localVoice) {
                file = LocalFemaleTts.synthesize(job.context, job.text)
            } else {
                connection = (URL(job.endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "audio/mpeg")
            }
            val voiceSettings = JSONObject()
                .put("speed", 0.7 + prefs.getInt("voice_speed", 24) / 100.0)
                .put("pitch", prefs.getInt("voice_pitch", 6) - 5)
            val requestBody = JSONObject()
                .put("text", job.text)
                .put("voice", prefs.getString("voice_id", ""))
                .put("voiceSettings", voiceSettings)
            connection.outputStream.use {
                it.write(requestBody.toString().toByteArray(Charsets.UTF_8))
            }
            if (connection.responseCode !in 200..299) {
                Log.w("SmartMoneyVoice", "Voice service HTTP ${connection.responseCode}")
                return
            }
            val type = connection.contentType.orEmpty().lowercase()
            if (!type.startsWith("audio/mpeg") && !type.startsWith("audio/mp3")) {
                Log.w("SmartMoneyVoice", "Voice service returned non-MP3: $type")
                return
            }
            val out = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= 8 * 1024 * 1024) { "Audio exceeds 8 MB limit" }
                    out.write(buffer, 0, n)
                }
            }
            if (out.size() == 0) return
            file = File(job.context.cacheDir, "voice-${System.currentTimeMillis()}-${out.size()}.mp3")
            file.writeBytes(out.toByteArray())
            }
            val readyFile = file ?: return
            if (!readyFile.exists() || readyFile.length() == 0L) return
            if (job.generation != stopGeneration) {
                readyFile.delete()
                return
            }
            if (job.transaction && !prefs.getBoolean("voice_enabled", true)) {
                readyFile.delete()
                return
            }
            val ready = CountDownLatch(1)
            val audioFile = readyFile
            main.post {
                if (job.generation == stopGeneration) {
                    play(audioFile, job.context) { ready.countDown() }
                } else {
                    audioFile.delete()
                    ready.countDown()
                }
            }
            if (!ready.await(150, TimeUnit.SECONDS)) {
                main.post { audioFile.delete() }
                Log.w("SmartMoneyVoice", "Voice playback timed out; queue will advance")
            }
        } catch (e: OutOfMemoryError) {
            // The embedded neural model is memory intensive on entry-level phones.
            // Fail this announcement cleanly and release native model memory instead of killing the queue worker.
            Log.e("SmartMoneyVoice", "Not enough memory for this voice announcement; releasing local voice engine")
            try { LocalFemaleTts.release() } catch (_: Exception) {}
            try { file?.delete() } catch (_: Exception) {}
            System.gc()
        } catch (e: Exception) {
            Log.e("SmartMoneyVoice", "Voice announcement failed", e)
            file?.delete()
        } finally {
            connection?.disconnect()
            if (!completionSent) try { job.onFinished?.invoke() } catch (e: Exception) { Log.w("SmartMoneyVoice", "Queue completion callback failed", e) }
            try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
        }
    }

    private fun play(file: File, context: Context, finished: () -> Unit) {
        val completed = AtomicBoolean(false)
        var player: MediaPlayer? = null
        val watchdog = Runnable {
            if (completed.compareAndSet(false, true)) {
                Log.w("SmartMoneyVoice", "Playback watchdog stopped a stuck announcement")
                try { player?.stop() } catch (_: Exception) {}
                activeStop = null
                try { player?.release() } catch (_: Exception) {}
                player = null
                file.delete()
                finished()
            }
        }
        main.postDelayed(watchdog, 120_000L)
        fun finishOnce() {
            if (!completed.compareAndSet(false, true)) return
            main.removeCallbacks(watchdog)
            activeStop = null
            try { player?.release() } catch (_: Exception) {}
            player = null
            file.delete()
            finished()
        }
        try {
            player = MediaPlayer()
            activeStop = { finishOnce() }
            val mp = player!!
            // Route speech explicitly to Android's ALARM stream.
            mp.setAudioAttributes(AudioAttributes.Builder()
                .setLegacyStreamType(AudioManager.STREAM_ALARM).build())
            mp.setVolume(1.0f, 1.0f)
            mp.setDataSource(file.absolutePath)
            mp.setOnPreparedListener {
                val startPlayback = {
                    if (!completed.get()) try { it.start() } catch (e: Exception) {
                        Log.w("SmartMoneyVoice", "Unable to start announcement", e)
                        finishOnce()
                    }
                }
                if (context.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("announce_chime", true)) {
                    premiumChime(context) { startPlayback() }
                } else startPlayback()
            }
            mp.setOnCompletionListener { finishOnce() }
            mp.setOnErrorListener { _, what, extra ->
                Log.w("SmartMoneyVoice", "MediaPlayer error $what/$extra")
                finishOnce()
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            Log.e("SmartMoneyVoice", "Unable to prepare voice audio", e)
            finishOnce()
        }
    }

    private fun premiumChime(context: Context, done: () -> Unit) {
        Thread({
            var player: MediaPlayer? = null
            try {
                // Original four-note resonant chime, bundled offline in the APK.
                val sample = File(context.cacheDir, "mitra-abadi-chime.wav")
                if (!sample.exists() || sample.length() < 50_000L) {
                    context.assets.open("sounds/glass-bell.wav").use { input ->
                        sample.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                val completed = CountDownLatch(1)
                player = MediaPlayer().apply {
                    setAudioAttributes(AudioAttributes.Builder()
                        .setLegacyStreamType(AudioManager.STREAM_ALARM).build())
                    setDataSource(sample.absolutePath)
                    setOnCompletionListener { completed.countDown() }
                    setOnErrorListener { _, what, extra ->
                        Log.w("SmartMoneyVoice", "Bell sample playback error $what/$extra")
                        completed.countDown()
                        true
                    }
                    prepare()
                }
                activeChime = player
                player?.start()
                if (!completed.await(5, TimeUnit.SECONDS)) {
                    Log.w("SmartMoneyVoice", "Bell sample playback timed out")
                }
            } catch (e: Exception) {
                Log.w("SmartMoneyVoice", "Recorded bell sample unavailable", e)
            } finally {
                if (activeChime === player) activeChime = null
                try { player?.release() } catch (_: Exception) {}
                // The bundled chime is copied only for playback; remove its cache copy afterwards.
                try { File(context.cacheDir, "mitra-abadi-chime.wav").delete() } catch (_: Exception) {}
                main.post(done)
            }
        }, "SmartMoneyVoice-RecordedBell").start()
    }
}
