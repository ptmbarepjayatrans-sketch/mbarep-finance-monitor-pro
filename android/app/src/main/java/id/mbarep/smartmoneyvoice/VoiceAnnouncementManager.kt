package id.mbarep.smartmoneyvoice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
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
        if (!endpoint.startsWith("https://") || text.isBlank()) return
        val job = Job(context.applicationContext, endpoint, text.take(600), onFinished)
        if (transaction) transactions.offer(job) else general.offer(job)
        startWorker()
    }

    private fun process(job: Job) {
        var connection: HttpURLConnection? = null
        var file: File? = null
        var completionSent = false
        try {
            connection = (URL(job.endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "audio/mpeg")
            }
            val prefs = job.context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            val voiceSettings = JSONObject()
                .put("speed", 0.7 + prefs.getInt("voice_speed", 24) / 100.0)
                .put("pitch", prefs.getInt("voice_pitch", 6) - 5)
            val requestBody = JSONObject()
                .put("text", job.text)
                .put("voiceId", prefs.getString("voice_id", ""))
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
            if (!completionSent) try { job.onFinished?.invoke() } catch (e: Exception) { Log.w("SmartMoneyVoice", "Queue completion callback failed", e) }
            completionSent = true
            val ready = CountDownLatch(1)
            val audioFile = file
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
        }
    }

    private fun play(file: File, context: Context, finished: () -> Unit) {
        try {
            val player = MediaPlayer()
            player.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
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
                    // Fire the short chime in parallel; never make speech wait for the chime to finish.
                    premiumChime { }
                }
                startPlayback()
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
                val rate = 44100
                // Very short premium cue; do not hold the spoken announcement behind a long chime.
                val duration = 0.18
                val count = (rate * duration).toInt()
                val samples = ShortArray(count)
                for (i in 0 until count) {
                    val t = i.toDouble() / rate
                    val envelope = (1.0 - t / duration).coerceAtLeast(0.0).let { it * it }
                    val wave = sin(2.0 * PI * 1046.5 * t) +
                        0.55 * sin(2.0 * PI * 1568.0 * t) +
                        0.22 * sin(2.0 * PI * 2093.0 * t)
                    samples[i] = (wave * envelope * 9000).toInt().coerceIn(-32768, 32767).toShort()
                }
                @Suppress("DEPRECATION")
                val track = AudioTrack(AudioManager.STREAM_ALARM, rate,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    samples.size * 2, AudioTrack.MODE_STATIC)
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(200)
                track.stop()
                track.release()
            } catch (e: Exception) {
                Log.w("SmartMoneyVoice", "Premium chime unavailable", e)
            }
            main.post(done)
        }, "SmartMoneyVoice-Chime").start()
    }
}
