package id.mbarep.smartmoneyvoice

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (18 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(TextView(this).apply {
            text = "Smart Money Voice"
            textSize = 28f
            setTextColor(0xFF14233B.toInt())
            setPadding(0, 0, 0, pad / 2)
        })
        root.addView(TextView(this).apply {
            text = "Asisten suara transaksi • Bahasa Indonesia"
            textSize = 15f
            setTextColor(0xFF53627A.toInt())
        })
        val status = TextView(this).apply {
            textSize = 14f
            setPadding(0, pad, 0, pad)
            text = "Pembaca notifikasi: periksa izin di bawah."
        }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "1. Aktifkan akses notifikasi"
            setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        })
        val consent = CheckBox(this).apply {
            text = "Saya setuju teks notifikasi transaksi yang diperlukan dikirim ke penyedia AI Voice melalui internet untuk dibuat menjadi audio. Saya memahami teks tersebut diproses oleh pihak penyedia."
            isChecked = prefs.getBoolean("online_voice_consent", false)
            setPadding(0, pad, 0, pad)
        }
        root.addView(consent)
        root.addView(TextView(this).apply {
            text = "Alamat Worker AI Voice (HTTPS)"
            textSize = 14f
            setTextColor(0xFF26364D.toInt())
            setPadding(0, pad, 0, 4)
        })
        val endpoint = EditText(this).apply {
            hint = "https://nama-worker.domain.workers.dev"
            setSingleLine(true)
            setText(prefs.getString("voice_endpoint", ""))
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        root.addView(endpoint)
        root.addView(Button(this).apply {
            text = "Simpan pengaturan"
            setOnClickListener {
                val url = endpoint.text.toString().trim()
                if (consent.isChecked && !url.startsWith("https://")) {
                    Toast.makeText(this@MainActivity, "Masukkan alamat HTTPS Worker AI Voice yang valid.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                prefs.edit()
                    .putBoolean("online_voice_consent", consent.isChecked)
                    .putString("voice_endpoint", if (consent.isChecked) url else "")
                    .apply()
                Toast.makeText(this@MainActivity, "Pengaturan disimpan.", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(Button(this).apply {
            text = "Periksa status izin"
            setOnClickListener {
                val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
                val listener = enabled.contains(packageName)
                status.text = if (listener) "Akses notifikasi: AKTIF" else "Akses notifikasi: BELUM AKTIF"
                Toast.makeText(this@MainActivity, status.text, Toast.LENGTH_LONG).show()
            }
        })
        root.addView(TextView(this).apply {
            text = "Privasi: aplikasi hanya dapat membaca isi yang ditampilkan oleh notifikasi. Jangan pernah memasukkan PIN, OTP, kata sandi, atau data login. Suara AI online belum aktif sampai Worker dan kredensial penyedia dikonfigurasi. Aplikasi tidak memakai Google TTS."
            textSize = 12f
            setTextColor(0xFF667085.toInt())
            setPadding(0, pad * 2, 0, 0)
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
