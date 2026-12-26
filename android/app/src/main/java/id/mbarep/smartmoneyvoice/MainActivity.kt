package id.mbarep.smartmoneyvoice

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = TextView(this).apply {
            text = "Smart Money Voice\n\nSuara wanita AI Indonesia • Natural Neural Voice"
            textSize = 22f
            setPadding(28, 36, 28, 24)
        }
        val status = TextView(this).apply {
            text = "Pantau notifikasi transaksi masuk dan keluar dari aplikasi yang Anda pilih. Isi notifikasi hanya diproses setelah persetujuan."
            textSize = 16f
            setPadding(28, 12, 28, 24)
        }
        val permission = Button(this).apply {
            text = "Aktifkan akses notifikasi"
            setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }
        val worker = Button(this).apply {
            text = "Status izin notifikasi"
            setOnClickListener {
                val enabled = android.provider.Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
                Toast.makeText(this@MainActivity, if (enabled.contains(packageName)) "Akses aktif" else "Akses belum diaktifkan", Toast.LENGTH_LONG).show()
            }
        }
        val consent = TextView(this).apply {
            text = "Privasi: teks transaksi yang diperlukan untuk dibacakan akan dikirim melalui internet ke layanan suara AI setelah Anda mengaktifkan fitur ini. Jangan aktifkan bila tidak setuju. PIN, OTP, kata sandi dan kredensial tidak boleh diproses."
            textSize = 13f
            setPadding(28, 24, 28, 24)
        }
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(20, 30, 20, 20)
            addView(title); addView(status); addView(permission); addView(worker); addView(consent)
        }
        setContentView(layout)
    }
}
