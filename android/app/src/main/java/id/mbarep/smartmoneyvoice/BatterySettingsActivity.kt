package id.mbarep.smartmoneyvoice

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*

class BatterySettingsActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (18 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            setBackgroundResource(R.drawable.mitra_abadi_background)
        }
        root.addView(TextView(this).apply {
            text = "BATTERY GUARD"
            textSize = 27f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(0xFFE8B94F.toInt())
        })
        root.addView(TextView(this).apply {
            text = "SMART POWER ALERTS  •  MITRA ABADI"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(0xFFDCE6F5.toInt())
            setPadding(0, 4, 0, pad)
        })
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundResource(R.drawable.mitra_abadi_panel)
        }
        root.addView(panel)
        val options = listOf(
            Triple("battery_low", "Baterai lemah", "Peringatan saat baterai mulai rendah"),
            Triple("battery_critical", "Baterai kritis (10% atau kurang)", "Peringatan darurat baterai"),
            Triple("battery_okay", "Baterai kembali normal", "Saat kondisi baterai pulih"),
            Triple("battery_full", "Baterai penuh (100%)", "Ingatkan untuk melepas charger"),
            Triple("battery_charging", "Charger terhubung", "Saat pengisian daya dimulai"),
            Triple("battery_unplugged", "Charger dicabut", "Saat kabel pengisi daya dilepas")
        )
        options.forEach { (key, label, subtitle) ->
            val item = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, pad / 2, 0, pad / 2) }
            val check = CheckBox(this).apply {
                text = label
                textSize = 15f
                setTextColor(Color.WHITE)
                isChecked = prefs.getBoolean(key, true)
            }
            item.addView(check)
            item.addView(TextView(this).apply { text = subtitle; textSize = 12f; setTextColor(0xFFB8C5D9.toInt()); setPadding(pad * 2, 0, 0, 0) })
            check.setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
            panel.addView(item)
        }
        root.addView(TextView(this).apply {
            text = "Notifikasi baterai menggunakan notifikasi Android dan suara notifikasi perangkat. Untuk peringatan baterai penuh, layanan pemantau notifikasi perlu tetap diizinkan Android berjalan."
            textSize = 12f
            setTextColor(0xFFB8C5D9.toInt())
            setPadding(0, pad, 0, pad)
        })
        root.addView(Button(this).apply { text = "KEMBALI"; setOnClickListener { finish() } })
        setContentView(ScrollView(this).apply { addView(root) })
    }
}