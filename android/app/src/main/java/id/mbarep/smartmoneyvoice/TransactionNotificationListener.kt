package id.mbarep.smartmoneyvoice

import android.service.notification.NotificationListenerService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.notification.StatusBarNotification
import android.util.Log
import android.media.AudioManager
import android.media.AudioTrack
import android.media.AudioFormat
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.ArrayDeque
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

class TransactionNotificationListener : NotificationListenerService() {
    private val executor = Executors.newSingleThreadExecutor()
    private val recent = LinkedHashMap<String, Long>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val playbackQueue = ArrayDeque<File>()
    private var activePlayer: android.media.MediaPlayer? = null
    private var activeFile: File? = null
    private var isPlaying = false
    @Volatile private var destroyed = false

    override fun onListenerConnected() {
        super.onListenerConnected()
        destroyed = false
        Log.i("SmartMoneyVoice", "Notification listener connected")
        // Remove legacy stacked alerts from earlier app versions; all future alerts share one ID.
        try { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancelAll() } catch (e: Exception) { Log.w("SmartMoneyVoice", "Unable to clear old app notifications", e) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // Ignore grouped summaries and persistent service notifications; they are not transaction events.
        if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val selected = prefs.getStringSet("selected_packages", emptySet()).orEmpty()
        if (selected.isEmpty() || !selected.contains(sbn.packageName)) return
        if (!prefs.getBoolean("voice_enabled", true)) return
        val localVoice = prefs.getString("voice_provider", "local_nina") == "local_nina"
        if (!localVoice && !prefs.getBoolean("online_voice_consent", false)) return
        val endpoint = prefs.getString("voice_endpoint", "").orEmpty()
        if (!localVoice && !endpoint.startsWith("https://")) return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val body = (extras.getCharSequence("android.bigText")?.toString()?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence("android.text")?.toString().orEmpty())
        val rawText = listOf(title, body).filter { it.isNotBlank() }.joinToString(". ")
        if (rawText.isBlank()) return

        val lower = rawText.lowercase()
        val promoWords = listOf("promo", "cashback", "voucher", "diskon", "penawaran", "newsletter", "iklan")
        if (prefs.getBoolean("suppress_promotions", true) && promoWords.any { lower.contains(it) } && !listOf("berhasil", "diterima", "transfer", "pembayaran").any { lower.contains(it) }) return
        val transactionWords = listOf("transfer", "diterima", "pembayaran", "top up", "topup", "masuk", "keluar", "debit", "kredit", "transaksi", "menerima", "mengirim", "dibayar", "penerimaan", "mutasi", "payment")
        if (transactionWords.none { lower.contains(it) }) return
        val incoming = listOf("diterima", "masuk", "menerima", "kredit", "top up", "topup", "incoming").any { lower.contains(it) }
        val outgoing = listOf("dikirim", "keluar", "transfer", "debit", "pembayaran", "dibayar", "payment").any { lower.contains(it) }
        if (incoming && !prefs.getBoolean("announce_incoming", true)) return
        if (!incoming && outgoing && !prefs.getBoolean("announce_outgoing", true)) return
        if (BatterySettingsActivity.isQuietNow(prefs)) return

        val sensitivePatterns = listOf(
            Regex("\\b(otp|pin|password|kata sandi|kode verifikasi|verification code)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(?:kode|code|otp)\\s*[:=-]?\\s*\\d{4,8}\\b", RegexOption.IGNORE_CASE)
        )
        if (sensitivePatterns.any { it.containsMatchIn(rawText) }) return

        // Keep the original bank notification visible. Android does not grant this app
        // permission to silence another app safely; users can mute its channel in Settings.

        val bank = detectBankName(rawText, sbn.packageName)
        val amount = extractAmount(rawText)
        val sender = if (prefs.getBoolean("announce_sender", true)) extractSender(rawText) else null
        val bankShort = when (bank) {
            "Bank Central Asia" -> "BCA"
            "Bank Rakyat Indonesia" -> "BRI"
            "Bank Mandiri" -> "Mandiri"
            "Bank Negara Indonesia" -> "BNI"
            "Bank Syariah Indonesia" -> "BSI"
            "Bank CIMB Niaga" -> "CIMB"
            "Bank Permata" -> "Permata"
            "Bank Danamon" -> "Danamon"
            "Bank Mega" -> "Bank Mega"
            "blu by BCA Digital" -> "blu"
            else -> bank
        }
        val amountWords = if (prefs.getBoolean("announce_amount", true)) amount else null
        // Short premium announcement: chime, source, direction, optional sender and amount.
        val spoken = buildList {
            if (prefs.getBoolean("announce_bank", true)) add(bankShort + ".")
            add(if (incoming) "Dana masuk." else if (outgoing) "Dana keluar." else "Transaksi.")
            if (incoming && !sender.isNullOrBlank()) add("Dari $sender.")
            if (prefs.getBoolean("announce_details", true)) {
                extractDetails(rawText)?.let { add("Keterangan $it.") }
            }
            if (!amountWords.isNullOrBlank()) add("Rp $amountWords.")
        }.joinToString(" ").take(220)

        val key = "${sbn.packageName}:${rawText.lowercase().hashCode()}"
        val now = System.currentTimeMillis()
        synchronized(recent) {
            val previous = recent[key]
            if (previous != null && now - previous < 90_000L) return
            recent[key] = now
            recent.filterValues { now - it > 10 * 60_000L }.keys.toList().forEach { recent.remove(it) }
            while (recent.size > 200) recent.remove(recent.keys.first())
        }
        if (prefs.getBoolean("show_single_notification", true)) {
            showSingleNotification(
                if (incoming) "Dana masuk • $bank" else if (outgoing) "Dana keluar • $bank" else "Transaksi • $bank",
                listOf(amount?.let { "Nominal Rp $it" }, "Notifikasi sumber tetap tersedia").filterNotNull().joinToString(" • ").ifBlank { "Transaksi terdeteksi." }
            )
        }
        VoiceAnnouncementManager.enqueue(this, endpoint, spoken, transaction = true)
    }


    private fun showSingleNotification(title: String, message: String) {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "smart_money_single_alert_v2"
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(NotificationChannel(
                channelId, "Notifikasi Mitra Abadi", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Satu notifikasi terbaru untuk transaksi dan peringatan perangkat"
                enableVibration(false)
                setSound(null, null)
            })
        }
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channelId)
            else Notification.Builder(this)
        manager.notify(SINGLE_ALERT_NOTIFICATION_ID, builder
            .setSmallIcon(R.drawable.mitra_abadi_icon)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .setPriority(Notification.PRIORITY_HIGH)
            .build())
    }

    companion object {
        const val SINGLE_ALERT_NOTIFICATION_ID = 88901
    }

    private fun detectBankName(text: String, packageName: String): String {
        val known = listOf(
            "blu by BCA Digital" to listOf("blu"),
            "Bank Central Asia" to listOf("bca", "mybca", "klikbca"),
            "Bank Rakyat Indonesia" to listOf("bri", "brimo", "bri mobile"),
            "Bank Mandiri" to listOf("mandiri", "livin"),
            "Bank Negara Indonesia" to listOf("bni", "wondr"),
            "Bank Syariah Indonesia" to listOf("bsi", "byond"),
            "Bank Jago" to listOf("jago"),
            "Bank CIMB Niaga" to listOf("cimb", "octo"),
            "Bank Permata" to listOf("permata"),
            "Bank Danamon" to listOf("danamon", "d-bank"),
            "Bank Mega" to listOf("bank mega", "m-smile"),
            "SeaBank" to listOf("seabank", "sea bank"),
            "Bank Neo Commerce" to listOf("neobank", "neo commerce"),
            "DANA" to listOf("dana"),
            "OVO" to listOf("ovo"),
            "GoPay" to listOf("gopay", "go pay"),
            "ShopeePay" to listOf("shopeepay", "shopee pay"),
            "LinkAja" to listOf("linkaja", "link aja")
        )
        val source = (text + " " + packageName).lowercase()
        known.firstOrNull { (_, aliases) -> aliases.any { source.contains(it) } }?.let { return it.first }
        val label = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString() } catch (_: Exception) { "" }
        return label.takeIf { it.isNotBlank() } ?: "aplikasi keuangan"
    }

    private fun extractSender(text: String): String? {
        val patterns = listOf(
            Regex("(?i)(?:nama pengirim|pengirim|dari|sender|from)\\s*[:：-]?\\s*([\\p{L}][\\p{L} .'-]{1,38}?)(?=\\s+(?:berhasil|telah|pada|sebesar|senilai|dengan|untuk|melalui|ke rekening|dari rekening)\\b|[,.;\\n]|$)")
        )
        for (pattern in patterns) {
            val value = pattern.find(text)?.groupValues?.getOrNull(1)?.trim()
                ?.trimEnd('.', ',', ';', ':')
                ?.replace(Regex("\\s+"), " ")
            if (!value.isNullOrBlank() && value.length <= 40) return value
        }
        return null
    }

    private fun extractDetails(text: String): String? {
        val match = Regex("(?i)(?:keterangan|berita|catatan|deskripsi)\\s*[:：-]?\\s*([^\\n.;]{3,60})").find(text)
            ?: return null
        val value = match.groupValues.getOrNull(1)?.trim()?.replace(Regex("\\s+"), " ")
            ?.trim(',', ':', '-', ' ')
            ?: return null
        if (value.length !in 3..60) return null
        if (Regex("\\d{6,}").containsMatchIn(value)) return null
        if (Regex("(?i)\\b(otp|pin|password|kata sandi|kode|rekening|account)\\b").containsMatchIn(value)) return null
        return value
    }

    private fun extractAmount(text: String): String? {
        val match = Regex("(?i)(?:rp\\.?|idr)\\s*([0-9][0-9.,]*)|(?:nominal|sebesar|jumlah)\\s*(?:rp\\.?|idr)?\\s*([0-9][0-9.,]*)").find(text) ?: return null
        val raw = match.groups[1]?.value ?: match.groups[2]?.value ?: return null
        val normalized = raw.replace(Regex("[,.][0-9]{2}$"), "")
        val value = normalized.filter { it.isDigit() }.toLongOrNull() ?: return null
        if (value <= 0L || value > 999_999_999_999L) return null
        return numberToIndonesian(value)
    }

    private fun numberToIndonesian(value: Long): String {
        val words = listOf("nol", "satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "delapan", "sembilan", "sepuluh", "sebelas")
        fun say(n: Long): String = when {
            n < 12 -> words[n.toInt()]
            n < 20 -> say(n - 10) + " belas"
            n < 100 -> say(n / 10) + " puluh" + if (n % 10 > 0) " " + say(n % 10) else ""
            n < 200 -> "seratus" + if (n > 100) " " + say(n - 100) else ""
            n < 1000 -> say(n / 100) + " ratus" + if (n % 100 > 0) " " + say(n % 100) else ""
            n < 2000 -> "seribu" + if (n > 1000) " " + say(n - 1000) else ""
            n < 1_000_000 -> say(n / 1000) + " ribu" + if (n % 1000 > 0) " " + say(n % 1000) else ""
            n < 1_000_000_000 -> say(n / 1_000_000) + " juta" + if (n % 1_000_000 > 0) " " + say(n % 1_000_000) else ""
            else -> say(n / 1_000_000_000) + " miliar" + if (n % 1_000_000_000 > 0) " " + say(n % 1_000_000_000) else ""
        }
        return say(value)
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
                if (destroyed) file.delete() else {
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

    private fun playNextAudio() {
        if (destroyed || isPlaying || playbackQueue.isEmpty()) return
        val file = playbackQueue.removeFirst()
        val player = android.media.MediaPlayer()
        activePlayer = player
        activeFile = file
        isPlaying = true
        player.setOnPreparedListener { mp ->
            playPremiumChime {
                if (!destroyed && activePlayer === mp) mp.start()
            }
        }
        player.setOnCompletionListener { finishPlayback(it) }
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

    private fun playPremiumChime(onFinished: () -> Unit) {
        Thread {
            try {
                val sampleRate = 44100
                val duration = 0.72
                val count = (sampleRate * duration).toInt()
                val samples = ShortArray(count)
                for (i in 0 until count) {
                    val t = i.toDouble() / sampleRate
                    val envelope = (1.0 - t / duration).coerceAtLeast(0.0).let { it * it }
                    val fundamental = sin(2.0 * PI * 1046.5 * t)
                    val overtone = 0.55 * sin(2.0 * PI * 1568.0 * t)
                    val shimmer = 0.22 * sin(2.0 * PI * 2093.0 * t)
                    samples[i] = ((fundamental + overtone + shimmer) * envelope * 10500).toInt().coerceIn(-32768, 32767).toShort()
                }
                @Suppress("DEPRECATION")
                val track = AudioTrack(AudioManager.STREAM_ALARM, sampleRate, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, samples.size * 2, AudioTrack.MODE_STATIC)
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(780)
                track.stop()
                track.release()
            } catch (e: Exception) {
                Log.w("SmartMoneyVoice", "Bell chime playback unavailable", e)
            }
            mainHandler.post { onFinished() }
        }.start()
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
