package id.mbarep.smartmoneyvoice

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import java.util.Calendar

class BatterySettingsActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private val gold = 0xFFE8B94F.toInt()
    private val muted = 0xFFB8C5D9.toInt()
    private val white = Color.WHITE
    private lateinit var panel: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (18 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad * 2)
            setBackgroundResource(R.drawable.mitra_abadi_background)
        }
        root.addView(TextView(this).apply {
            text = "PENGATURAN PREMIUM"
            textSize = 25f; setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER; setTextColor(gold)
        })
        root.addView(TextView(this).apply {
            text = "SMART MONEY VOICE  •  MITRA ABADI"
            textSize = 12f; gravity = Gravity.CENTER; setTextColor(muted)
            setPadding(0, 6, 0, pad)
        })
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundResource(R.drawable.mitra_abadi_panel)
        }
        root.addView(panel)
        section("PENGUMUMAN TRANSAKSI")
        toggle("announce_incoming", "Transaksi masuk", "Bacakan notifikasi uang masuk")
        toggle("announce_outgoing", "Transaksi keluar", "Bacakan transfer, debit, dan pembayaran")
        toggle("announce_amount", "Sebutkan nominal uang", "Ucapkan nominal dalam kata-kata bahasa Indonesia")
        toggle("announce_sender", "Sebutkan nama pengirim", "Hanya jika nama pengirim terdeteksi jelas")
        toggle("announce_details", "Bacakan detail transaksi", "Ringkas keterangan yang tersedia pada notifikasi")
        toggle("announce_bank", "Sebutkan nama bank / dompet digital", "Identifikasi dari isi notifikasi dan nama aplikasi")
        toggle("announce_chime", "Bunyi cring premium", "Nada penanda sebelum suara perempuan berbicara")
        section("PENGATURAN WAKTU")
        toggle("quiet_hours_enabled", "Mode senyap terjadwal", "Jeda suara transaksi pada rentang waktu tertentu")
        val timeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val start = EditText(this).apply {
            hint = "22:00"; setSingleLine(true); setText(prefs.getString("quiet_start", "22:00"))
            setTextColor(white); setHintTextColor(muted); inputType = android.text.InputType.TYPE_CLASS_DATETIME or android.text.InputType.TYPE_DATETIME_VARIATION_TIME
        }
        val end = EditText(this).apply {
            hint = "07:00"; setSingleLine(true); setText(prefs.getString("quiet_end", "07:00"))
            setTextColor(white); setHintTextColor(muted); inputType = android.text.InputType.TYPE_CLASS_DATETIME or android.text.InputType.TYPE_DATETIME_VARIATION_TIME
        }
        timeRow.addView(start, LinearLayout.LayoutParams(0, -2, 1f))
        timeRow.addView(TextView(this).apply { text = "  sampai  "; setTextColor(muted) })
        timeRow.addView(end, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(timeRow)
        panel.addView(Button(this).apply {
            text = "SIMPAN JAM SENYAP"
            setOnClickListener {
                if (!validTime(start.text.toString()) || !validTime(end.text.toString())) {
                    Toast.makeText(this@BatterySettingsActivity, "Gunakan format 24 jam HH:mm, contoh 22:00.", Toast.LENGTH_LONG).show()
                } else {
                    prefs.edit().putString("quiet_start", start.text.toString()).putString("quiet_end", end.text.toString()).apply()
                    Toast.makeText(this@BatterySettingsActivity, "Jadwal senyap tersimpan.", Toast.LENGTH_SHORT).show()
                }
            }
        })
        section("BATTERY GUARD")
        val options = listOf(
            Triple("battery_low", "Baterai lemah", "Peringatan saat baterai mulai rendah"),
            Triple("battery_warning_20", "Baterai 20% atau kurang", "Peringatan awal sebelum baterai kritis"),
            Triple("battery_critical", "Baterai 10% atau kurang", "Peringatan darurat baterai"),
            Triple("battery_okay", "Baterai kembali normal", "Saat kondisi baterai pulih"),
            Triple("battery_full", "Baterai penuh (100%)", "Pengingat untuk melepas charger"),
            Triple("battery_charging", "Charger terhubung", "Saat pengisian daya dimulai"),
            Triple("battery_unplugged", "Charger dicabut", "Saat kabel pengisi daya dilepas")
        )
        options.forEach { (key, label, subtitle) -> toggle(key, label, subtitle) }
        section("KONTROL & PRIVASI")
        toggle("suppress_promotions", "Abaikan notifikasi promosi", "Utamakan notifikasi transaksi; abaikan promo dan pesan pemasaran")
        toggle("show_single_notification", "Tampilkan satu notifikasi ringkas", "Gunakan satu kartu notifikasi Mitra Abadi untuk peringatan terbaru")
        root.addView(Button(this).apply {
            text = "▶  TES SUARA PREMIUM"
            setOnClickListener { BatteryAlertReceiver().playTest(this@BatterySettingsActivity) }
        })
        root.addView(TextView(this).apply {
            text = "Catatan privasi: PIN, OTP, kata sandi, dan kode verifikasi tetap disaring. Pengumuman AI membutuhkan internet dan persetujuan suara online. Aplikasi tidak menyimpan riwayat transaksi di server. Mode senyap hanya menghentikan pembacaan transaksi; peringatan keselamatan baterai tetap dapat diumumkan."
            textSize = 12f; setTextColor(muted); setPadding(0, pad, 0, pad)
        })
        root.addView(Button(this).apply { text = "KEMBALI KE BERANDA"; setOnClickListener { finish() } })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun section(title: String) {
        panel.addView(TextView(this).apply {
            text = title; textSize = 14f; setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(gold); setPadding(0, 18, 0, 8)
        })
    }

    private fun toggle(key: String, title: String, subtitle: String) {
        val item = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 7, 0, 7) }
        val check = CheckBox(this).apply {
            text = title; textSize = 14f; setTextColor(white)
            isChecked = prefs.getBoolean(key, defaultFor(key))
        }
        item.addView(check)
        item.addView(TextView(this).apply {
            text = subtitle; textSize = 11f; setTextColor(muted); setPadding(42, 0, 0, 0)
        })
        check.setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
        panel.addView(item)
    }

    private fun defaultFor(key: String): Boolean = when (key) {
        "quiet_hours_enabled" -> false
        "suppress_promotions", "show_single_notification" -> true
        else -> true
    }

    private fun validTime(value: String): Boolean =
        Regex("^(?:[01]\\d|2[0-3]):[0-5]\\d$").matches(value)

    companion object {
        fun isQuietNow(prefs: android.content.SharedPreferences): Boolean {
            if (!prefs.getBoolean("quiet_hours_enabled", false)) return false
            val start = prefs.getString("quiet_start", "22:00") ?: "22:00"
            val end = prefs.getString("quiet_end", "07:00") ?: "07:00"
            fun minutes(s: String): Int {
                val p = s.split(":")
                return p[0].toInt() * 60 + p[1].toInt()
            }
            val now = Calendar.getInstance()
            val current = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
            val a = minutes(start); val b = minutes(end)
            return if (a == b) false else if (a < b) current in a until b else current >= a || current < b
        }
    }
}
