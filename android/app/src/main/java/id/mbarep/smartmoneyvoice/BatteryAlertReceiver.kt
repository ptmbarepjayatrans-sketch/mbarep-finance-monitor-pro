package id.mbarep.smartmoneyvoice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class BatteryAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val action = intent.action ?: return
        val battery = intent.getIntExtra("level", -1)
        val status = intent.getIntExtra("status", -1)
        val event = when (action) {
            Intent.ACTION_BATTERY_LOW -> if (prefs.getBoolean("battery_low", true)) Pair("Baterai lemah", "Baterai perangkat mulai lemah. Segera isi daya.") else null
            Intent.ACTION_BATTERY_OKAY -> if (prefs.getBoolean("battery_okay", true)) Pair("Baterai kembali normal", "Kondisi baterai sudah kembali normal.") else null
            Intent.ACTION_POWER_CONNECTED -> if (prefs.getBoolean("battery_charging", true)) Pair("Pengisian daya dimulai", "Charger telah terhubung. Pengisian daya dimulai.") else null
            Intent.ACTION_POWER_DISCONNECTED -> if (prefs.getBoolean("battery_unplugged", true)) Pair("Charger dilepas", "Kabel pengisi daya telah dicabut.") else null
            Intent.ACTION_BATTERY_CHANGED -> {
                if (battery >= 100 && (status == android.os.BatteryManager.BATTERY_STATUS_CHARGING || status == android.os.BatteryManager.BATTERY_STATUS_FULL)
                    && prefs.getBoolean("battery_full", true) && !prefs.getBoolean("battery_full_announced", false)) {
                    prefs.edit().putBoolean("battery_full_announced", true).apply()
                    Pair("Baterai penuh", "Baterai sudah mencapai seratus persen. Silakan cabut charger.")
                } else {
                    if (battery in 0..98) prefs.edit().putBoolean("battery_full_announced", false).apply()
                    if (battery in 0..10 && prefs.getBoolean("battery_critical", true) && !prefs.getBoolean("battery_critical_announced", false)) {
                        prefs.edit().putBoolean("battery_critical_announced", true).apply()
                        Pair("Baterai kritis", "Baterai tersisa $battery persen. Segera isi daya.")
                    } else null
                }
            }
            else -> null
        } ?: return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "battery_alerts"
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(NotificationChannel(channelId, "Peringatan baterai", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Peringatan baterai lemah, penuh, dan pengisian daya"
                enableVibration(true)
                setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI, android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).build())
            })
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, channelId) else Notification.Builder(context)
        val notification = builder.setSmallIcon(R.drawable.mitra_abadi_icon)
            .setContentTitle("Mitra Abadi • ${event.first}")
            .setContentText(event.second)
            .setStyle(Notification.BigTextStyle().bigText(event.second))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .setPriority(Notification.PRIORITY_HIGH)
            .build()
        manager.notify((action + event.first).hashCode(), notification)
    }
}