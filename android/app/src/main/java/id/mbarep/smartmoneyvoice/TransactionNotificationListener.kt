package id.mbarep.smartmoneyvoice

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.ArrayDeque
import java.util.concurrent.Executors

class TransactionNotificationListener : NotificationListenerService() {
    private val executor = Executors.newSingleThreadExecutor()
    private val recent = LinkedHashMap<String, Long>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val playbackQueue = ArrayDeque<File>()
    private var activePlayer: android.media.MediaPlayer? = null
    private var activeFile: File? = null
    private var isPlaying = false
    @Volatile private var destroyed = false

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val selected = prefs.getStringSet("selected_packages", emptySet()).orEmpty()
        if (selected.isEmpty() || !selected.contains(sbn.packageName)) return
        if (!prefs.getBoolean("online_voice_consent", false)) return
        if (!prefs.getBoolean("voice_enabled", true)) return
        val endpoint = prefs.getString("voice_endpoint", "").orEmpty()
        if (!endpoint.startsWith("https://")) return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val body = (extras.getCharSequence("android.bigText")?.toString()?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence("android.text")?.toString().orEmpty())
        val rawText = listOf(title, body).filter { it.isNotBlank() }.joinToString(". ")
        if (rawText.isBlank()) return

        val lowerRaw = rawText.lowercase()
        val direction = if (listOf("diterima", "masuk", "menerima", "kredit", "top up", "topup").any { lowerRaw.contains(it) }) {
            "Transaksi masuk."
        } else if (listOf("dikirim", "keluar", "transfer", "debit", "pembayaran", "dibayar").any { lowerRaw.contains(it) }) {
            "Transaksi berhasil diproses."
        } else {
            "Ada pembaruan transaksi."
        }
        val text = "$direction $rawText".take(600)
        val lower = text.lowercase()
        val transactionWords = listOf("transfer", "diterima", "berhasil", "pembayaran", "top up", "topup", "masuk", "keluar", "debit", "kredit", "transaksi", "rp", "saldo", "menerima", "mengirim", "dibayar", "penerimaan")
        if (transactionWords.none { lower.contains(it) }) return

        // Never send or speak likely credentials, even when transaction words are also present.
        val sensitivePatterns = listOf(
            Regex("\\b(otp|pin|password|kata sandi|kode verifikasi|verification code)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(?:kode|code|otp)\\s*[:=-]?\\s*\\d{4,8}\\b", RegexOption.IGNORE_CASE)
        )
        if (sensitivePatterns.any { it.containsMatchIn(text) }) return

        val key = "${sbn.packageName}:${text.lowercase().hashCode()}"
        val now = System.currentTimeMillis()
        synchronized(recent) {
            val previous = recent[key]
            if (previous != null && now - previous < 90_000L) return
            recent[key] = now
            recent.filterValues { now - it > 10 * 60_000L }.keys.toList().forEach { recent.remove(it) }
            while (recent.size > 200) recent.remove(recent.keys.first())
        }
        executor.execute { requestAiVoice(endpoint, text) }
    }

    private fun readBoundedAudio(input: java.io.InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        input.use {
            while (true) {
                val count = it.read(buffer)
                if (count < 0) break
                total += count
                if (total > 8 * 1024 * 1024) throw IllegalStateException("Audio exceeds size limit")
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
    }

    private fun requestAiVoice(endpoint: String, text: String) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "audio/mpeg")
            }
            conn.outputStream.use { it.write(JSONObject().put("text", text).toString().toByteArray(Charsets.UTF_8)) }
            val responseCode = conn.responseCode
            if (responseCode !in 200..299) {
                Log.w("SmartMoneyVoice", "AI voice endpoint returned $responseCode")
                return
            }
            val contentType = conn.contentType.orEmpty().lowercase()
            if (!contentType.startsWith("audio/mpeg") && !contentType.startsWith("audio/mp3")) {
                Log.w("SmartMoneyVoice", "AI voice endpoint returned unexpected content type: $contentType")
                return
            }
            val audio = readBoundedAudio(conn.inputStream)
            if (audio.isEmpty()) return
            val file = File(cacheDir, "voice-${System.currentTimeMillis()}-${audio.size}.mp3")
            file.writeBytes(audio)
            if (destroyed) {
                file.delete()
                return
            }
            mainHandler.post {
                if (destroyed) {
                    file.delete()
                } else {
                    playbackQueue.addLast(file)
                    playNextAudio()
                }
            }
        } catch (e: Exception) {
            Log.e("SmartMoneyVoice", "AI voice request failed", e)
        } finally {
            conn?.disconnect()
        }
    }

    // MediaPlayer is created and controlled on the main looper; queued announcements
    // are played in order instead of cutting off the previous transaction.
    private fun playNextAudio() {
        if (destroyed || isPlaying || playbackQueue.isEmpty()) return
        val file = playbackQueue.removeFirst()
        val player = android.media.MediaPlayer()
        activePlayer = player
        activeFile = file
        isPlaying = true
        player.setOnPreparedListener { mp ->
            if (!destroyed) {
                val chime = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 72)
                chime.startTone(ToneGenerator.TONE_PROP_ACK, 180)
                mainHandler.postDelayed({ chime.release() }, 350)
                mp.start()
            }
        }
        player.setOnCompletionListener {
            finishPlayback(it)
        }
        player.setOnErrorListener { mp, what, extra ->
            Log.w("SmartMoneyVoice", "MediaPlayer error: $what/$extra")
            finishPlayback(mp)
            true
        }
        try {
            player.setDataSource(file.absolutePath)
            player.prepareAsync()
        } catch (e: Exception) {
            Log.e("SmartMoneyVoice", "Unable to prepare transaction audio", e)
            finishPlayback(player)
        }
    }

    private fun finishPlayback(player: android.media.MediaPlayer) {
        try { player.reset() } catch (_: Exception) {}
        try { player.release() } catch (_: Exception) {}
        if (activePlayer === player) activePlayer = null
        activeFile?.delete()
        activeFile = null
        isPlaying = false
        playNextAudio()
    }

    override fun onDestroy() {
        destroyed = true
        executor.shutdownNow()
        mainHandler.post {
            try { activePlayer?.release() } catch (_: Exception) {}
            activePlayer = null
            activeFile?.delete()
            activeFile = null
            while (playbackQueue.isNotEmpty()) playbackQueue.removeFirst().delete()
            isPlaying = false
        }
        super.onDestroy()
    }
}
