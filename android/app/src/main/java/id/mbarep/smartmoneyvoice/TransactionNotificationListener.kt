package id.mbarep.smartmoneyvoice

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.media.AudioManager
import android.media.ToneGenerator
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class TransactionNotificationListener : NotificationListenerService() {
    private val executor = Executors.newSingleThreadExecutor()
    private val recent = LinkedHashMap<String, Long>()
    private var activePlayer: android.media.MediaPlayer? = null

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
        val body = extras.getCharSequence("android.bigText")?.toString()
            ?: extras.getCharSequence("android.text")?.toString().orEmpty()
        val rawText = listOf(title, body).filter { it.isNotBlank() }.joinToString(". ")
        val direction = if (listOf("diterima", "masuk", "menerima", "kredit", "top up", "topup").any { rawText.contains(it, true) }) "Transaksi masuk." else if (listOf("dikirim", "keluar", "transfer", "debit", "pembayaran", "dibayar").any { rawText.contains(it, true) }) "Transaksi berhasil diproses." else "Ada pembaruan transaksi."
        val text = "$direction $rawText".take(600)
        if (text.isBlank()) return
        val lower = text.lowercase()
        val transactionWords = listOf("transfer", "diterima", "berhasil", "pembayaran", "top up", "topup", "masuk", "keluar", "debit", "kredit", "transaksi", "rp", "saldo", "menerima", "mengirim", "dibayar", "penerimaan")
        if (transactionWords.none { lower.contains(it) }) return
        // Never speak likely credentials, even if a notification also contains transaction words.
        val sensitivePatterns = listOf(
            Regex("\\b(otp|pin|password|kata sandi|kode verifikasi|verification code)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(?:kode|code|otp)\\s*[:=-]?\\s*\\d{4,8}\\b", RegexOption.IGNORE_CASE)
        )
        if (sensitivePatterns.any { it.containsMatchIn(text) }) return

        // Notification updates can receive a new postTime despite identical content.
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
            if (conn.responseCode !in 200..299) {
                Log.w("SmartMoneyVoice", "AI voice endpoint returned ${conn.responseCode}")
                return
            }
            val audio = conn.inputStream.use { it.readBytes() }
            if (audio.isEmpty() || audio.size > 8 * 1024 * 1024) return
            val file = java.io.File(cacheDir, "voice-${System.currentTimeMillis()}.mp3")
            file.writeBytes(audio)
            val player = android.media.MediaPlayer()
            player.setDataSource(file.absolutePath)
            player.setOnCompletionListener { it.release(); file.delete(); activePlayer = null }
            player.setOnErrorListener { mp, _, _ -> mp.release(); file.delete(); activePlayer = null; true }
            player.prepare()
            activePlayer?.let { try { it.stop(); it.release() } catch (_: Exception) {} }
            activePlayer = player
            val chime = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 72)
            chime.startTone(ToneGenerator.TONE_PROP_ACK, 180)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ chime.release() }, 350)
            player.start()
        } catch (e: Exception) {
            Log.e("SmartMoneyVoice", "AI voice request failed", e)
        } finally {
            conn?.disconnect()
        }
    }

    override fun onDestroy() {
        try { activePlayer?.release() } catch (_: Exception) {}
        activePlayer = null
        executor.shutdown()
        super.onDestroy()
    }
}
