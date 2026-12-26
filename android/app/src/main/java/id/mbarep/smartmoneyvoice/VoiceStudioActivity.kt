package id.mbarep.smartmoneyvoice

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class VoiceStudioActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private data class Voice(val id: String, val name: String, val gender: String)
    private val voices = mutableListOf<Voice>()
    private lateinit var spinner: Spinner
    private lateinit var status: TextView
    private lateinit var stability: SeekBar
    private lateinit var similarity: SeekBar
    private lateinit var style: SeekBar
    private lateinit var speed: SeekBar
    private lateinit var boost: CheckBox
    private lateinit var endpoint: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        endpoint = prefs.getString("voice_endpoint", "https://smart-money-voice-neural.ptmbarepjayatrans.workers.dev").orEmpty().trim().trimEnd('/')
        val pad = (18 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad * 2)
            setBackgroundResource(R.drawable.mitra_abadi_background)
        }
        fun heading(value: String) {
            root.addView(TextView(this).apply {
                text = value; textSize = 15f; setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(0xFFE8B94F.toInt()); setPadding(0, 18, 0, 7)
            })
        }
        root.addView(TextView(this).apply {
            text = "VOICE STUDIO"; textSize = 28f; gravity = Gravity.CENTER
            setTypeface(null, android.graphics.Typeface.BOLD); setTextColor(0xFFE8B94F.toInt())
        })
        root.addView(TextView(this).apply {
            text = "ELEVENLABS MULTILINGUAL NEURAL VOICE"; textSize = 12f
            gravity = Gravity.CENTER; setTextColor(0xFFDCE6F5.toInt())
            setPadding(0, 5, 0, pad)
        })
        status = TextView(this).apply {
            text = "Memuat katalog suara..."; textSize = 13f
            setTextColor(0xFFE8B94F.toInt()); setPadding(pad, pad, pad, pad)
            setBackgroundResource(R.drawable.mitra_abadi_panel)
        }
        root.addView(status)
        heading("PILIH SUARA")
        spinner = Spinner(this)
        root.addView(spinner)
        root.addView(TextView(this).apply {
            text = "Pilih suara dari katalog akun ElevenLabs. Suara perempuan ditampilkan lebih dahulu jika tersedia."
            textSize = 12f; setTextColor(0xFFB8C5D9.toInt())
        })
        heading("PENGATURAN KARAKTER SUARA")
        stability = addSlider(root, "Stabilitas", prefs.getInt("voice_stability", 42), 100, false)
        similarity = addSlider(root, "Kemiripan karakter", prefs.getInt("voice_similarity", 86), 100, false)
        style = addSlider(root, "Ekspresi dan intonasi", prefs.getInt("voice_style", 35), 100, false)
        speed = addSlider(root, "Kecepatan bicara", prefs.getInt("voice_speed", 24), 50, true)
        boost = CheckBox(this).apply {
            text = "Speaker Boost – kejernihan suara"
            setTextColor(0xFFDCE6F5.toInt()); isChecked = prefs.getBoolean("voice_speaker_boost", true)
        }
        root.addView(boost)
        root.addView(Button(this).apply {
            text = "SIMPAN PROFIL SUARA"
            setOnClickListener {
                saveProfile()
                Toast.makeText(this@VoiceStudioActivity, "Profil suara tersimpan.", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(Button(this).apply {
            text = "▶ DENGARKAN SUARA PILIHAN"
            setOnClickListener {
                if (!prefs.getBoolean("online_voice_consent", false)) {
                    Toast.makeText(this@VoiceStudioActivity, "Aktifkan persetujuan suara online terlebih dahulu di beranda.", Toast.LENGTH_LONG).show()
                } else if (voices.isEmpty()) Toast.makeText(this@VoiceStudioActivity, "Katalog suara belum tersedia.", Toast.LENGTH_LONG).show()
                else {
                    saveProfile()
                    VoiceAnnouncementManager.enqueue(this@VoiceStudioActivity, endpoint,
                    "Halo, selamat datang di Mitra Abadi. Transaksi masuk sebesar satu juta dua ratus lima puluh ribu rupiah telah diterima. Pembayaran berhasil. Terima kasih.")
                }
            }
        })
        root.addView(Button(this).apply {
            text = "MUAT ULANG KATALOG"
            setOnClickListener { loadVoices() }
        })
        root.addView(TextView(this).apply {
            text = "Suara neural dapat terdengar sangat alami, tetapi tidak ada sistem yang dapat menjamin kemiripan 100% dengan manusia. Kualitas bergantung pada pilihan suara, model, koneksi, dan kuota akun."
            textSize = 12f; setTextColor(0xFFB8C5D9.toInt()); setPadding(0, pad, 0, pad)
        })
        root.addView(Button(this).apply { text = "KEMBALI"; setOnClickListener { finish() } })
        setContentView(ScrollView(this).apply { addView(root) })
        loadVoices()
    }

    private fun addSlider(root: LinearLayout, label: String, initial: Int, max: Int, isSpeed: Boolean): SeekBar {
        root.addView(TextView(this).apply {
            text = label; textSize = 14f; setTextColor(0xFFDCE6F5.toInt()); setPadding(0, 10, 0, 0)
        })
        val bar = SeekBar(this).apply { this.max = max; progress = initial.coerceIn(0, max) }
        val value = TextView(this).apply {
            text = if (isSpeed) String.format(java.util.Locale.US, "%.2f x", 0.7 + progress * 0.01) else "$progress%"
            setTextColor(0xFFE8B94F.toInt())
        }
        root.addView(bar); root.addView(value)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                value.text = if (isSpeed) String.format(java.util.Locale.US, "%.2f x", 0.7 + progress * 0.01) else "$progress%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        return bar
    }

    private fun saveProfile() {
        val selected = voices.getOrNull(spinner.selectedItemPosition)
        prefs.edit().putString("voice_id", selected?.id ?: "")
            .putInt("voice_stability", stability.progress)
            .putInt("voice_similarity", similarity.progress)
            .putInt("voice_style", style.progress)
            .putInt("voice_speed", speed.progress)
            .putBoolean("voice_speaker_boost", boost.isChecked).apply()
    }

    private fun loadVoices() {
        status.text = "Menghubungkan katalog ElevenLabs..."
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("$endpoint/voices").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"; connectTimeout = 12000; readTimeout = 20000
                }
                if (connection.responseCode !in 200..299) throw IllegalStateException("HTTP " + connection.responseCode)
                val payload = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val array = payload.optJSONArray("voices") ?: throw IllegalStateException("Katalog kosong")
                val found = mutableListOf<Voice>()
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val labels = item.optJSONObject("labels")
                    found.add(Voice(item.optString("voice_id"), item.optString("name"), labels?.optString("gender", "").orEmpty()))
                }
                val sorted = found.sortedWith(compareBy<Voice> { if (it.gender.equals("female", true)) 0 else 1 }.thenBy { it.name.lowercase() })
                runOnUiThread {
                    voices.clear(); voices.addAll(sorted)
                    spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
                        voices.map { it.name + if (it.gender.isNotBlank()) " • " + it.gender else "" })
                    val saved = prefs.getString("voice_id", "")
                    val index = voices.indexOfFirst { it.id == saved }
                    if (voices.isNotEmpty()) {
                        spinner.setSelection(if (index >= 0) index else 0)
                        if (saved.isNullOrBlank()) saveProfile()
                    }
                    status.text = "Katalog siap: " + voices.size + " suara."
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Katalog gagal dimuat: " + (e.message ?: "periksa koneksi dan akun") }
            } finally { connection?.disconnect() }
        }.start()
    }
}
