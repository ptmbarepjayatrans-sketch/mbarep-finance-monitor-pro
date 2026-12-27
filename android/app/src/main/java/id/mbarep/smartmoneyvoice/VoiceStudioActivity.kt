package id.mbarep.smartmoneyvoice

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.Gravity
import android.widget.*

class VoiceStudioActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private lateinit var status: TextView
    private lateinit var speed: SeekBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep the saved profile unchanged when this screen is opened.
        val pad = (18 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad * 2)
            setBackgroundResource(R.drawable.mitra_abadi_background)
        }
        root.addView(TextView(this).apply {
            text = "VOICE STUDIO"; textSize = 28f; gravity = Gravity.CENTER
            setTypeface(null, android.graphics.Typeface.BOLD); setTextColor(0xFFE8B94F.toInt())
        })
        root.addView(TextView(this).apply {
            text = "NINA • SUARA PEREMPUAN INDONESIA • OFFLINE"
            textSize = 12f; gravity = Gravity.CENTER; setTextColor(0xFFDCE6F5.toInt())
            setPadding(0, 8, 0, pad)
        })
        status = TextView(this).apply {
            text = "Model Nina sudah tertanam di APK. Tidak perlu mengunduh model tambahan."
            textSize = 13f; setTextColor(0xFFE8B94F.toInt()); setPadding(pad, pad, pad, pad)
            setBackgroundResource(R.drawable.mitra_abadi_panel)
        }
        root.addView(status)
        root.addView(TextView(this).apply {
            text = "SUARA AKTIF"; textSize = 15f; setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(0xFFE8B94F.toInt()); setPadding(0, 18, 0, 7)
        })
        root.addView(TextView(this).apply {
            text = "Nina v3 — model neural Bahasa Indonesia yang tertanam di APK. Pemrosesan sepenuhnya di perangkat, gratis dan dapat offline. Ini suara sintetis AI, bukan rekaman manusia asli."
            textSize = 12f; setTextColor(0xFFB8C5D9.toInt())
        })
        root.addView(TextView(this).apply {
            text = "Kecepatan bicara"; textSize = 14f; setTextColor(0xFFDCE6F5.toInt())
            setPadding(0, 18, 0, 4)
        })
        speed = SeekBar(this).apply {
            max = 40
            progress = prefs.getInt("voice_speed", 24).coerceIn(0, 40)
        }
        root.addView(speed)
        root.addView(TextView(this).apply {
            text = "Lebih lambat  ←  →  Lebih cepat"
            textSize = 11f; setTextColor(0xFFB8C5D9.toInt())
        })
        root.addView(Button(this).apply {
            text = "SIMPAN PROFIL SUARA"
            setOnClickListener {
                prefs.edit().putInt("voice_speed", speed.progress).putString("voice_provider", "local_nina").commit()
                Toast.makeText(this@VoiceStudioActivity, "Profil suara lokal tersimpan.", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(Button(this).apply {
            text = "▶ DENGARKAN SUARA PEREMPUAN"
            setOnClickListener {
                prefs.edit().putInt("voice_speed", speed.progress).putString("voice_provider", "local_nina").commit()
                status.text = "Tes masuk antrean. Menyiapkan mesin suara lokal; layar ini boleh ditinggalkan."
                VoiceAnnouncementManager.enqueue(
                    this@VoiceStudioActivity, "",
                    "Halo, selamat datang. Dana masuk dari Andi sebesar satu juta dua ratus lima puluh ribu rupiah.",
                    onFinished = {
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed) {
                                status.text = "Pemrosesan tes selesai. Jika suara tidak terdengar, mesin TTS atau memori perangkat perlu diperiksa."
                            }
                        }
                    }
                )
            }
        })
        root.addView(Button(this).apply {
            text = "ATUR VOLUME ALARM"
            setOnClickListener {
                try { startActivity(android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)) }
                catch (_: Exception) { Toast.makeText(this@VoiceStudioActivity, "Buka pengaturan Suara lalu atur volume Alarm.", Toast.LENGTH_LONG).show() }
            }
        })
        root.addView(Button(this).apply {
            text = "KEMBALI"; setOnClickListener { finish() }
        })
setContentView(ScrollView(this).apply { addView(root) })
        for (index in 0 until root.childCount) {
            val child = root.getChildAt(index)
            child.alpha = 0f
            child.translationY = 18f * resources.displayMetrics.density
            child.animate().alpha(1f).translationY(0f)
                .setStartDelay((index * 55L).coerceAtMost(550L))
                .setDuration(480L).setInterpolator(DecelerateInterpolator(1.6f)).start()
            if (child is Button) child.setOnTouchListener { view, event ->
                when (event.action) {
                    android.view.MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90L).start()
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                        view.animate().scaleX(1f).scaleY(1f).setDuration(150L).start()
                }
                false
            }
        }
    }
}
