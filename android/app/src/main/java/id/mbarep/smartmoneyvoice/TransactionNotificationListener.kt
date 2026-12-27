package id.mbarep.smartmoneyvoice

import android.service.notification.NotificationListenerService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Bundle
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
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.sin

class TransactionNotificationListener : NotificationListenerService() {
    @Volatile private var executor: ThreadPoolExecutor? = null

    @Synchronized
    private fun ensureExecutor(): ThreadPoolExecutor {
        val current = executor
        if (current != null && !current.isShutdown && !current.isTerminated) return current
        return ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(64),
            ThreadPoolExecutor.DiscardOldestPolicy()
        ).also { executor = it }
    }
    private val recent = LinkedHashMap<String, Long>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        ensureExecutor()
        getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("listener_connected", true).apply()
        Log.i("SmartMoneyVoice", "Notification listener connected")
        // Remove legacy stacked alerts from earlier app versions; all future alerts share one ID.
        try { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancelAll() } catch (e: Exception) { Log.w("SmartMoneyVoice", "Unable to clear old app notifications", e) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // NotificationListener callbacks run on the main thread on Android N and newer.
        // Copy only the text we need, then parse and synthesize off the system callback thread.
        if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().take(180)
        // Banks and wallets use different templates: bigText, text, textLines and subText.
        // Merge distinct visible fields so multiline transaction details are not silently lost.
        val bodyParts = buildList {
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.let(::add)
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.let(::add)
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.let(::add)
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { line ->
                line?.toString()?.takeIf { it.isNotBlank() }?.let(::add)
            }
            // MessagingStyle notifications (used by some wallet/bank chat-style alerts).
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.forEach { item ->
                val message = item as? Bundle
                message?.getCharSequence("text")?.toString()
                    ?.takeIf { it.isNotBlank() }?.let(::add)
            }
        }.distinct()
        val body = bodyParts.joinToString(". ").take(1200)
        val sourcePackage = sbn.packageName
        val notificationKey = sbn.key
        try {
            ensureExecutor().execute { processNotification(sourcePackage, notificationKey, title, body) }
        } catch (e: java.util.concurrent.RejectedExecutionException) {
            Log.w("SmartMoneyVoice", "Notification ignored because listener is shutting down", e)
        }
    }

    private fun processNotification(sourcePackage: String, notificationKey: String, title: String, body: String) {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val selected = prefs.getStringSet("selected_packages", emptySet()).orEmpty()
        if (selected.isEmpty() || !selected.contains(sourcePackage)) return
        if (!prefs.getBoolean("voice_enabled", true)) return
        val localVoice = prefs.getString("voice_provider", "local_nina") == "local_nina"
        if (!localVoice && !prefs.getBoolean("online_voice_consent", false)) return
        val endpoint = prefs.getString("voice_endpoint", "").orEmpty()
        if (!localVoice && !endpoint.startsWith("https://")) return

        val rawText = listOf(title, body).filter { it.isNotBlank() }.joinToString(". ")
        if (rawText.isBlank()) return

        val lower = rawText.lowercase()
        val promoWords = listOf("promo", "cashback", "voucher", "diskon", "penawaran", "newsletter", "iklan")
        if (prefs.getBoolean("suppress_promotions", true) && promoWords.any { lower.contains(it) } && !listOf("berhasil", "diterima", "transfer", "pembayaran").any { lower.contains(it) }) return
        if (!TransactionTextParser.isTransaction(rawText)) return
        val direction = TransactionTextParser.direction(rawText)
        val incoming = direction == TransactionTextParser.Direction.INCOMING
        val outgoing = direction == TransactionTextParser.Direction.OUTGOING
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

        val bank = detectBankName(rawText, sourcePackage)
        val amount = TransactionTextParser.extractAmount(rawText)
        val sender = if (prefs.getBoolean("announce_sender", true)) TransactionTextParser.extractSender(rawText) else null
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
            if (incoming && !sender.isNullOrBlank()) add("Dana masuk dari $sender.")
            else add(if (incoming) "Dana masuk." else if (outgoing) "Dana keluar." else "Transaksi.")
            if (prefs.getBoolean("announce_details", true)) {
                TransactionTextParser.extractDetails(rawText)?.let { add("Keterangan $it.") }
            }
            if (!amountWords.isNullOrBlank()) add("Sebesar $amountWords rupiah.")
        }.joinToString(" ").take(220)

        val normalized = rawText.lowercase().replace(Regex("\\s+"), " ").trim()
        val key = "${sourcePackage}:${notificationKey}:${normalized.hashCode()}"
        val now = System.currentTimeMillis()
        synchronized(recent) {
            val previous = recent[key]
            if (previous != null && now - previous < 20_000L) return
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
                description = "Satu notifikasi ringkas untuk pengumuman transaksi"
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
        val packageSource = packageName.lowercase()
        // Prefer the originating app package. Never infer DANA merely because a bank says "dana masuk".
        known.firstOrNull { (_, aliases) ->
            aliases.any { alias ->
                Regex("(^|[^a-z0-9])" + Regex.escape(alias.lowercase()) + "([^a-z0-9]|$)").containsMatchIn(packageSource)
            }
        }?.let { return it.first }

        val message = text.lowercase()
        val explicitBrandPatterns = mapOf(
            "DANA" to listOf(Regex("\\bvia\\s+dana\\b"), Regex("\\bdana\\s+(?:app|wallet|dompet)\\b")),
            "OVO" to listOf(Regex("\\bvia\\s+ovo\\b"), Regex("\\bovo\\s+(?:cash|wallet)\\b")),
            "GoPay" to listOf(Regex("\\bvia\\s+gopay\\b"), Regex("\\bgopay\\s+(?:wallet|saldo)\\b"))
        )
        explicitBrandPatterns.forEach { (brand, patterns) ->
            if (patterns.any { it.containsMatchIn(message) }) return brand
        }
        known.firstOrNull { (brand, aliases) ->
            brand !in setOf("DANA", "OVO", "GoPay") && aliases.any { alias ->
                Regex("(^|[^a-z0-9])" + Regex.escape(alias.lowercase()) + "([^a-z0-9]|$)").containsMatchIn(message)
            }
        }?.let { return it.first }
        val label = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString() } catch (_: Exception) { "" }
        return label.takeIf { it.isNotBlank() } ?: "aplikasi keuangan"
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("listener_connected", false).apply()
        Log.w("SmartMoneyVoice", "Notification listener disconnected; requesting system rebind")
        try {
            requestRebind(android.content.ComponentName(this, TransactionNotificationListener::class.java))
        } catch (e: Exception) {
            Log.w("SmartMoneyVoice", "Notification listener rebind request failed", e)
        }
    }

    override fun onDestroy() {
        getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("listener_connected", false).apply()
        synchronized(this) {
            executor?.shutdownNow()
            executor = null
        }
        super.onDestroy()
    }
}
