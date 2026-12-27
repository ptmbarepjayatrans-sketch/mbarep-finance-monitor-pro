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
import kotlin.math.PI
import kotlin.math.sin

/**
 * One process-wide voice pipeline for every announcement source.
 * Transaction jobs are served before battery/test jobs; only one MP3 can play at a time.
 */
object VoiceAnnouncementManager {
    private data class Job(val context: Context, val endpoint: String, val text: String, val onFinished: (() -> Unit)?)
    private val transactions = LinkedBlockingQueue<Job>()
    private val general = LinkedBlockingQueue<Job>()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var workerStarted = false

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
        val job = Job(context.applicationContext, endpoint, text.take(600), onFinished)
        if (transaction) transactions.offer(job) else general.offer(job)
        startWorker()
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
            if (!completionSent) try { job.onFinished?.invoke() } catch (e: Exception) { Log.w("SmartMoneyVoice", "Queue completion callback failed", e) }
            completionSent = true
            val ready = CountDownLatch(1)
            val audioFile = readyFile
            main.post { play(audioFile, job.context) { ready.countDown() } }
            if (!ready.await(90, TimeUnit.SECONDS)) {
                main.post { audioFile.delete() }
                Log.w("SmartMoneyVoice", "Voice playback timed out")
            }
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
        try {
            val player = MediaPlayer()
            // Route speech explicitly to Android's ALARM stream so its volume is controlled
            // only by the alarm-volume slider, not media or notification volume.
            player.setAudioAttributes(AudioAttributes.Builder()
                .setLegacyStreamType(AudioManager.STREAM_ALARM).build())
            player.setVolume(1.0f, 1.0f)
            player.setDataSource(file.absolutePath)
            player.setOnPreparedListener { mp ->
                val startPlayback = {
                    try { mp.start() } catch (e: Exception) {
                        Log.w("SmartMoneyVoice", "Unable to start announcement", e)
                        try { mp.release() } catch (_: Exception) {}
                        file.delete()
                        finished()
                    }
                }
                if (context.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("announce_chime", true)) {
                    // Play the signature first, then speak. This prevents the two sounds overlapping.
                    premiumChime { startPlayback() }
                } else {
                    startPlayback()
                }
            }
            player.setOnCompletionListener {
                try { it.release() } catch (_: Exception) {}
                file.delete()
                finished()
            }
            player.setOnErrorListener { mp, what, extra ->
                Log.w("SmartMoneyVoice", "MediaPlayer error $what/$extra")
                try { mp.release() } catch (_: Exception) {}
                file.delete()
                finished()
                true
            }
            player.prepareAsync()
        } catch (e: Exception) {
            Log.e("SmartMoneyVoice", "Unable to prepare voice audio", e)
            file.delete()
            finished()
        }
    }

    private fun premiumChime(done: () -> Unit) {
        Thread({
            try {
                // A short four-note musical signature, not a single sine-wave beep.
                // The overlapping bell partials create a warm, glassy "cring" sound.
                val rate = 44100
                val duration = 1.18
                val count = (rate * duration).toInt()
                val notes = listOf(
                    Triple(1046.50, 0.00, 0.62), // C6
                    Triple(1318.51, 0.17, 0.66), // E6
                    Triple(1567.98, 0.34, 0.70), // G6
                    Triple(2093.00, 0.52, 0.62)  // C7
                )
                val samples = ShortArray(count)
                for (i in 0 until count) {
                    val t = i.toDouble() / rate
                    var mix = 0.0
                    for ((frequency, startAt, noteLength) in notes) {
                        val local = t - startAt
                        if (local < 0.0 || local >= noteLength) continue
                        val attack = (local / 0.009).coerceIn(0.0, 1.0)
                        val decay = kotlin.math.exp(-4.2 * local / noteLength)
                        val envelope = attack * decay
                        val fundamental = sin(2.0 * PI * frequency * local)
                        val second = 0.32 * sin(2.0 * PI * frequency * 2.01 * local)
                        val third = 0.11 * sin(2.0 * PI * frequency * 3.98 * local)
                        mix += (fundamental + second + third) * envelope
                    }
                    val shaped = (mix * 4200.0).toInt().coerceIn(-32768, 32767)
                    samples[i] = shaped.toShort()
                }
                @Suppress("DEPRECATION")
                val track = AudioTrack(
                    AudioManager.STREAM_ALARM, rate,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    samples.size * 2, AudioTrack.MODE_STATIC
                )
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(1250)
                try { track.stop() } catch (_: Exception) {}
                track.release()
            } catch (e: Exception) {
                Log.w("SmartMoneyVoice", "Musical alarm signature unavailable", e)
            }
            main.post(done)
        }, "SmartMoneyVoice-MusicalSignature").start()
    }
}
