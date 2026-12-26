package id.mbarep.smartmoneyvoice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

class BatteryAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val action = intent.action ?: return
        val battery = intent.getIntExtra("level", -1)
        val status = intent.getIntExtra("status", -1)
        val event = when (action) {
            Intent.ACTION_BATTERY_LOW ->
                if (prefs.getBoolean("battery_low", true)) Pair("Baterai lemah", "Baterai perangkat mulai lemah. Segera isi daya.") else null
            Intent.ACTION_BATTERY_OKAY ->
                if (prefs.getBoolean("battery_okay", true)) Pair("Baterai kembali normal", "Kondisi baterai sudah kembali normal.") else null
            Intent.ACTION_POWER_CONNECTED ->
                if (prefs.getBoolean("battery_charging", true)) Pair("Pengisian daya dimulai", "Charger telah terhubung. Pengisian daya dimulai.") else null
            Intent.ACTION_POWER_DISCONNECTED ->
                if (prefs.getBoolean("battery_unplugged", true)) Pair("Charger dilepas", "Kabel pengisi daya telah dicabut. Perangkat tidak lagi mengisi daya.") else null
            Intent.ACTION_BATTERY_CHANGED -> {
                if (battery >= 100 &&
                    (status == android.os.BatteryManager.BATTERY_STATUS_CHARGING || status == android.os.BatteryManager.BATTERY_STATUS_FULL) &&
                    prefs.getBoolean("battery_full", true) &&
                    !prefs.getBoolean("battery_full_announced", false)) {
                    prefs.edit().putBoolean("battery_full_announced", true).apply()
                    Pair("Baterai penuh", "Baterai sudah mencapai seratus persen. Silakan cabut charger.")
                } else {
                    if (battery in 0..98) prefs.edit().putBoolean("battery_full_announced", false).apply()
                    if (battery > 15) prefs.edit().putBoolean("battery_critical_announced", false).apply()
                    if (battery > 25) prefs.edit().putBoolean("battery_warning_20_announced", false).apply()
                    when {
                        battery in 0..10 && prefs.getBoolean("battery_critical", true) &&
                            !prefs.getBoolean("battery_critical_announced", false) -> {
                            prefs.edit().putBoolean("battery_critical_announced", true).apply()
                            Pair("Baterai kritis", "Baterai tersisa $battery persen. Segera isi daya.")
                        }
                        battery in 11..20 && prefs.getBoolean("battery_warning_20", true) &&
                            !prefs.getBoolean("battery_warning_20_announced", false) -> {
                            prefs.edit().putBoolean("battery_warning_20_announced", true).apply()
                            Pair("Baterai rendah", "Baterai tersisa $battery persen. Sebaiknya segera isi daya.")
                        }
                        else -> null
                    }
                }
            }
            else -> null
        } ?: return

        showSingleNotification(context, event.first, event.second)

        if (!prefs.getBoolean("online_voice_consent", false) || !prefs.getBoolean("voice_enabled", true)) return
        val endpoint = prefs.getString("voice_endpoint", "").orEmpty()
        if (!endpoint.startsWith("https://")) return

        val pending = goAsync()
        VoiceAnnouncementManager.enqueue(
            context,
            endpoint,
            "Informasi baterai. ${event.second}",
            transaction = false
        ) {
            try { pending.finish() } catch (e: Exception) {
                Log.w("SmartMoneyVoice", "Battery broadcast completion failed", e)
            }
        }
    }

    private fun showSingleNotification(context: Context, title: String, message: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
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
        val openApp = android.app.PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 23) android.app.PendingIntent.FLAG_IMMUTABLE else 0
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, channelId)
            else Notification.Builder(context)
        manager.notify(TransactionNotificationListener.SINGLE_ALERT_NOTIFICATION_ID, builder
            .setSmallIcon(R.drawable.mitra_abadi_icon)
            .setContentTitle("Mitra Abadi • $title")
            .setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .setPriority(Notification.PRIORITY_HIGH)
            .build())
    }

    fun playTest(context: Context) {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("online_voice_consent", false) || !prefs.getBoolean("voice_enabled", true)) {
            android.widget.Toast.makeText(context, "Aktifkan persetujuan dan suara AI di halaman utama terlebih dahulu.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        val endpoint = prefs.getString("voice_endpoint", "").orEmpty()
        if (!endpoint.startsWith("https://")) {
            android.widget.Toast.makeText(context, "Alamat layanan suara belum valid.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        VoiceAnnouncementManager.enqueue(
            context, endpoint,
            "Tes suara peringatan baterai. Baterai perangkat Anda dalam kondisi baik. Pengumuman baterai Mitra Abadi siap digunakan."
        )
        android.widget.Toast.makeText(context, "Tes suara masuk antrean.", android.widget.Toast.LENGTH_SHORT).show()
    }
}
