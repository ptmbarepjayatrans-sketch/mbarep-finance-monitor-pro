package id.mbarep.smartmoneyvoice

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class TransactionNotificationListener : NotificationListenerService() {
    private val executor = Executors.newSingleThreadExecutor()
    private val recent = LinkedHashSet<String>()
    private val allowedPackages = setOf(
        "com.bca", "com.bni", "id.co.bri.brimo", "com.bankmandiri",
        "com.dana", "com.gojek.app", "com.tokopedia.tkpd", "ovo.id",
        "com.shopeepay.id", "com.linkaja"
    )

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!allowedPackages.contains(sbn.packageName)) return
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        if (!prefs.getBoolean("online_voice_consent", false)) return
        val endpoint = prefs.getString("voice_endpoint", "").orEmpty()
        if (!endpoint.startsWith("https://")) return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val body = extras.getCharSequence("android.text")?.toString().orEmpty()
        val text = listOf(title, body).filter { it.isNotBlank() }.joinToString(". ")
        if (text.isBlank()) return
        val lower = text.lowercase()
        val transactionWords = listOf("transfer", "diterima", "berhasil", "pembayaran", "top up", "topup", "masuk", "keluar", "debit", "kredit", "transaksi", "rp")
        if (transactionWords.none { lower.contains(it) }) return
        if (Regex("\\b(otp|pin|password|kata sandi|kode verifikasi)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) return
        val key = "${sbn.packageName}:${sbn.postTime}:${text.hashCode()}"
        synchronized(recent) {
            if (!recent.add(key)) return
            while (recent.size > 80) recent.remove(recent.first())
        }
        executor.execute { requestAiVoice(endpoint, text) }
    }

    private fun requestAiVoice(endpoint: String, text: String) {
        try {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(JSONObject().put("text", text).toString().toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) {
                Log.w("SmartMoneyVoice", "AI voice endpoint returned ${conn.responseCode}")
                conn.disconnect()
                return
            }
            val audio = conn.inputStream.use { it.readBytes() }
            conn.disconnect()
            val file = java.io.File(cacheDir, "transaction-${System.currentTimeMillis()}.mp3")
            file.writeBytes(audio)
            val player = android.media.MediaPlayer()
            player.setDataSource(file.absolutePath)
            player.setOnCompletionListener { it.release(); file.delete() }
            player.setOnErrorListener { mp, _, _ -> mp.release(); file.delete(); true }
            player.prepare()
            player.start()
        } catch (e: Exception) {
            Log.e("SmartMoneyVoice", "AI voice request failed", e)
        }
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
