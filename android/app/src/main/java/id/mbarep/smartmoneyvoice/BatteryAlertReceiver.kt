package id.mbarep.smartmoneyvoice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.media.AudioManager
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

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
            Intent.ACTION_POWER_DISCONNECTED -> if (prefs.getBoolean("battery_unplugged", true)) Pair("Charger dilepas", "Kabel pengisi daya telah dicabut. Perangkat tidak lagi mengisi daya.") else null
            Intent.ACTION_BATTERY_CHANGED -> {
                if (battery >= 100 && (status == android.os.BatteryManager.BATTERY_STATUS_CHARGING || status == android.os.BatteryManager.BATTERY_STATUS_FULL)
                    && prefs.getBoolean("battery_full", true) && !prefs.getBoolean("battery_full_announced", false)) {
                    prefs.edit().putBoolean("battery_full_announced", true).apply()
                    Pair("Baterai penuh", "Baterai sudah mencapai seratus persen. Silakan cabut charger.")
                } else {
                    if (battery in 0..98) prefs.edit().putBoolean("battery_full_announced", false).apply()
                    if (battery > 15) prefs.edit().putBoolean("battery_critical_announced", false).apply()
                    if (battery > 25) prefs.edit().putBoolean("battery_warning_20_announced", false).apply()
                    when {
                        battery in 0..10 && prefs.getBoolean("battery_critical", true) && !prefs.getBoolean("battery_critical_announced", false) -> {
                            prefs.edit().putBoolean("battery_critical_announced", true).apply()
                            Pair("Baterai kritis", "Baterai tersisa $battery persen. Segera isi daya.")
                        }
                        battery in 11..20 && prefs.getBoolean("battery_warning_20", true) && !prefs.getBoolean("battery_warning_20_announced", false) -> {
                            prefs.edit().putBoolean("battery_warning_20_announced", true).apply()
                            Pair("Baterai rendah", "Baterai tersisa $battery persen. Sebaiknya segera isi daya.")
                        }
                        else -> null
                    }
                }
            }
            else -> null
        } ?: return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "smart_money_single_alert"
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(NotificationChannel(channelId, "Notifikasi Mitra Abadi", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Peringatan baterai lemah, penuh, dan pengisian daya"
                enableVibration(true)
                setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                    android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).build())
            })
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, channelId) else Notification.Builder(context)
        manager.notify(TransactionNotificationListener.SINGLE_ALERT_NOTIFICATION_ID, builder.setSmallIcon(R.drawable.mitra_abadi_icon)
            .setContentTitle("Mitra Abadi • ${event.first}")
            .setContentText(event.second)
            .setStyle(Notification.BigTextStyle().bigText(event.second))
            .setContentIntent(android.app.PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), android.app.PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) android.app.PendingIntent.FLAG_IMMUTABLE else 0))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .setPriority(Notification.PRIORITY_HIGH)
            .build())

        if (!prefs.getBoolean("online_voice_consent", false) || !prefs.getBoolean("voice_enabled", true)) return
        val endpoint = prefs.getString("voice_endpoint", "").orEmpty()
        if (!endpoint.startsWith("https://")) return
        val pending = goAsync()
        executor.execute {
            try {
                val audio = requestAudio(endpoint, "Informasi baterai. ${event.second}")
                if (audio.isNotEmpty()) {
                    val file = File(context.cacheDir, "battery-alert-${System.currentTimeMillis()}.mp3")
                    file.writeBytes(audio)
                    playBellAndVoice(file)
                }
            } catch (e: Exception) {
                Log.w("SmartMoneyVoice", "Battery voice announcement failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    fun playTest(context: Context) {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("online_voice_consent", false) || !prefs.getBoolean("voice_enabled", true)) {
            android.widget.Toast.makeText(context, "Aktifkan persetujuan dan suara AI di halaman utama terlebih dahulu.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        val endpoint = prefs.getString("voice_endpoint", "").orEmpty()
        if (!endpoint.startsWith("https://")) return
        executor.execute {
            try {
                val audio = requestAudio(endpoint, "Tes suara peringatan baterai. Baterai perangkat Anda dalam kondisi baik. Pengumuman baterai Mitra Abadi siap digunakan.")
                if (audio.isNotEmpty()) {
                    val file = File(context.cacheDir, "battery-test-${System.currentTimeMillis()}.mp3")
                    file.writeBytes(audio)
                    playBellAndVoice(file)
                }
            } catch (e: Exception) {
                Log.w("SmartMoneyVoice", "Battery voice test failed", e)
            }
        }
    }

    private fun requestAudio(endpoint: String, text: String): ByteArray {
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 12000
            connection.readTimeout = 30000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "audio/mpeg")
            connection.outputStream.use { it.write(JSONObject().put("text", text).toString().toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode !in 200..299) throw IllegalStateException("Voice service HTTP ${connection.responseCode}")
            val type = connection.contentType.orEmpty().lowercase()
            if (!type.startsWith("audio/mpeg") && !type.startsWith("audio/mp3")) throw IllegalStateException("Response is not MP3")
            val out = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > 8 * 1024 * 1024) throw IllegalStateException("Audio exceeds size limit")
                    out.write(buffer, 0, n)
                }
            }
            return out.toByteArray()
        } finally {
            connection.disconnect()
        }
    }

    private fun playBellAndVoice(file: File) {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 260)
            Thread.sleep(300)
            tone.release()
            val player = MediaPlayer()
            player.setAudioStreamType(AudioManager.STREAM_NOTIFICATION)
            player.setDataSource(file.absolutePath)
            player.setOnCompletionListener { it.release(); file.delete() }
            player.setOnErrorListener { mp, _, _ -> mp.release(); file.delete(); true }
            player.prepare()
            player.start()
        } catch (e: Exception) {
            file.delete()
            Log.w("SmartMoneyVoice", "Unable to play battery announcement", e)
        }
    }

    companion object {
        private val executor = Executors.newSingleThreadExecutor()
    }
}