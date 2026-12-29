package id.biz.mitraabadi.trader

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject

/**
 * Periodic safety heartbeat. The VPS/EA remains responsible for 24/7 trading;
 * this worker only reports important state changes while Android permits background work.
 */
class TradingHealthWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    override fun doWork(): Result {
        if (SecretStore.loadConfig(applicationContext) == null) return Result.success()
        return try {
            val status = ApiClient.request(applicationContext, "/v1/status")
            val connected = status.optBoolean("connected") && !status.optBoolean("stale")
            val locked = status.optBoolean("dailyLossLocked")
            val state = when {
                !connected -> "OFFLINE"
                locked -> "DAILY_LOCK"
                else -> "ONLINE"
            }
            val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val previous = prefs.getString(LAST_STATE, null)
            if (previous != state) {
                when (state) {
                    "OFFLINE" -> notifyUser(
                        "Koneksi MT5 terputus",
                        "Bridge melaporkan koneksi MT5 offline atau data kedaluwarsa. Periksa VPS dan terminal."
                    )
                    "DAILY_LOCK" -> notifyUser(
                        "Proteksi rugi harian aktif",
                        "EA melaporkan daily-loss lock. Entry baru harus tetap ditahan."
                    )
                    "ONLINE" -> if (previous != null) notifyUser(
                        "Koneksi MT5 pulih",
                        "Bridge kembali melaporkan koneksi live. Periksa status EA sebelum melanjutkan."
                    )
                }
                prefs.edit().putString(LAST_STATE, state).apply()
            }
            Result.success()
        } catch (_: Exception) {
            // WorkManager applies bounded backoff; never invent an online status.
            Result.retry()
        }
    }

    private fun notifyUser(title: String, message: String) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Mitra Abadi Trader", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            applicationContext.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(applicationContext, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(applicationContext)
        }.setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(android.app.Notification.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notification permission can be revoked while the worker is running.
        }
    }

    companion object {
        const val UNIQUE_NAME = "mitra-abadi-trader-health-monitor"
        private const val CHANNEL_ID = "mab_trader_health"
        private const val NOTIFICATION_ID = 88129
        private const val PREFS = "mab_health_monitor"
        private const val LAST_STATE = "last_state"
    }
}
