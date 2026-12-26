package id.mbarep.smartmoneyvoice

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private val appChecks = mutableMapOf<String, CheckBox>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (18 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            setBackgroundResource(R.drawable.mitra_abadi_background)
        }
        root.addView(ImageView(this).apply {
            setImageResource(R.drawable.mitra_abadi_icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams((104 * resources.displayMetrics.density).toInt(), (104 * resources.displayMetrics.density).toInt()).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL }
            contentDescription = "Logo Mitra Abadi Transport"
        })
        root.addView(TextView(this).apply {
            text = "SMART MONEY VOICE"
            textSize = 27f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER
            setTextColor(0xFFE8B94F.toInt())
        })
        root.addView(TextView(this).apply {
            text = "MITRA ABADI  •  PREMIUM TRANSACTION ALERT\nLonceng eksklusif, lalu pengumuman transaksi berbahasa Indonesia."
            textSize = 15f
            setTextColor(0xFFDCE6F5.toInt())
            setPadding(0, 4, 0, pad)
        })
        val status = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFFF5D88A.toInt())
            setPadding(pad, pad, pad, pad)
            setBackgroundResource(R.drawable.mitra_abadi_panel)
        }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "AKTIFKAN AKSES NOTIFIKASI"
            setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        })
        root.addView(Button(this).apply {
            text = "IZINKAN BERJALAN DI LATAR BELAKANG"
            setOnClickListener { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        })
        root.addView(TextView(this).apply {
            text = "Layanan notifikasi tetap bekerja saat aplikasi ditutup. Di OPPO, izinkan penggunaan baterai tanpa pembatasan dan aktifkan mulai otomatis jika tersedia."
            textSize = 12f
            setTextColor(0xFFB8C5D9.toInt())
            setPadding(0, 4, 0, pad)
        })
        root.addView(Button(this).apply {
            text = "IZINKAN BERJALAN DI LATAR BELAKANG"
            setOnClickListener { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        })
        root.addView(TextView(this).apply {
            text = "Layanan notifikasi tetap bekerja saat aplikasi ditutup. Di OPPO, izinkan penggunaan baterai tanpa pembatasan dan aktifkan mulai otomatis jika tersedia."
            textSize = 12f
            setTextColor(0xFFB8C5D9.toInt())
            setPadding(0, 4, 0, pad)
        })
        root.addView(TextView(this).apply {
            text = "PANTAU NOTIFIKASI TRANSAKSI"
            textSize = 18f
            setTextColor(0xFFF3F6FC.toInt())
            setPadding(0, pad, 0, 4)
        })
        root.addView(TextView(this).apply {
            text = "Pilih bank dan dompet digital. Nama bank, nominal yang terdeteksi, serta isi notifikasi akan dibacakan."
            textSize = 13f
            setTextColor(0xFFB8C5D9.toInt())
        })
        val appList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, pad / 2); setBackgroundResource(R.drawable.mitra_abadi_panel) }
        root.addView(appList)
        populateApps(appList, pad)
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val selectAll = Button(this@MainActivity).apply {
                text = "PILIH SEMUA"
                setOnClickListener { appChecks.values.forEach { it.isChecked = true } }
            }
            val clearAll = Button(this@MainActivity).apply {
                text = "HAPUS PILIHAN"
                setOnClickListener { appChecks.values.forEach { it.isChecked = false } }
            }
            addView(selectAll, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(clearAll, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        })
        root.addView(Button(this).apply {
            text = "SIMPAN APLIKASI PILIHAN"
            setOnClickListener {
                val selected = appChecks.filterValues { it.isChecked }.keys
                prefs.edit().putStringSet("selected_packages", selected.toSet()).apply()
                Toast.makeText(this@MainActivity, "${selected.size} aplikasi dipilih.", Toast.LENGTH_SHORT).show()
                updateStatus(status)
            }
        })
        root.addView(TextView(this).apply {
            text = "SUARA & PENGUMUMAN PREMIUM"
            textSize = 18f
            setTextColor(0xFFF3F6FC.toInt())
            setPadding(0, pad, 0, 4)
        })
        val consent = CheckBox(this).apply {
            text = "Saya setuju teks notifikasi transaksi yang diperlukan dikirim melalui internet ke penyedia suara AI untuk dibuat menjadi audio."
            isChecked = prefs.getBoolean("online_voice_consent", false)
            setPadding(0, pad / 2, 0, pad / 2)
        }
        root.addView(consent)
        val voiceEnabled = CheckBox(this).apply {
            text = "Pembacaan suara aktif (hapus centang untuk jeda)"
            isChecked = prefs.getBoolean("voice_enabled", true)
            setPadding(0, 0, 0, pad / 2)
        }
        root.addView(voiceEnabled)
        val endpoint = EditText(this).apply {
            hint = "Alamat HTTPS Worker AI Voice"
            setSingleLine(true)
            setText(prefs.getString("voice_endpoint", "https://smart-money-voice-neural.ptmbarepjayatrans.workers.dev"))
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        root.addView(endpoint)
        root.addView(Button(this).apply {
            text = "SIMPAN PENGATURAN SUARA"
            setOnClickListener {
                val url = endpoint.text.toString().trim()
                if (consent.isChecked && !url.startsWith("https://")) {
                    Toast.makeText(this@MainActivity, "Alamat Worker harus menggunakan HTTPS.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                prefs.edit().putBoolean("online_voice_consent", consent.isChecked)
                    .putBoolean("voice_enabled", voiceEnabled.isChecked)
                    .putString("voice_endpoint", if (consent.isChecked) url else "").apply()
                Toast.makeText(this@MainActivity, "Pengaturan suara disimpan.", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(Button(this).apply {
            text = "▶  TES SUARA PENGUMUMAN"
            setOnClickListener {
                val url = endpoint.text.toString().trim()
                if (!consent.isChecked || !url.startsWith("https://")) {
                    Toast.makeText(this@MainActivity, "Aktifkan persetujuan dan simpan alamat Worker HTTPS terlebih dahulu.", Toast.LENGTH_LONG).show()
                } else testVoice(url)
            }
        })
        root.addView(Button(this).apply {
            text = "PERIKSA STATUS SISTEM"
            setOnClickListener { updateStatus(status) }
        })
        root.addView(TextView(this).apply {
            text = "Privasi: hanya notifikasi dari aplikasi pilihan yang diproses. PIN, OTP, kata sandi, dan kode verifikasi disaring. Teks notifikasi yang diperlukan dikirim ke layanan suara online setelah persetujuan aktif. Audio hanya diproses sementara dan tidak disimpan sebagai riwayat transaksi."
            textSize = 12f
            setTextColor(0xFFB8C5D9.toInt())
            setPadding(0, pad * 2, 0, 0)
        })
        setContentView(ScrollView(this).apply { addView(root) })
        updateStatus(status)
    }

    override fun onResume() {
        super.onResume()
        val status = findStatusView()
        if (status != null) updateStatus(status)
    }

    private fun findStatusView(): TextView? {
        fun search(view: android.view.View): TextView? {
            if (view is TextView && view.text.toString().startsWith("Akses notifikasi:")) return view
            if (view is android.view.ViewGroup) {
                for (i in 0 until view.childCount) search(view.getChildAt(i))?.let { return it }
            }
            return null
        }
        return search(window.decorView)
    }

    @Suppress("DEPRECATION")
    private fun populateApps(container: LinearLayout, pad: Int) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val saved = prefs.getStringSet("selected_packages", null)
        val preferred = listOf("bca", "bri", "bni", "mandiri", "dana", "ovo", "gopay", "gojek", "shopee", "linkaja", "jago", "blu", "seabank")
        val apps = activities.mapNotNull { info ->
            val pkg = info.activityInfo.packageName
            if (pkg == packageName) null else Triple(pkg, info.loadLabel(packageManager).toString(), info)
        }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
        apps.forEach { (pkg, label, _) ->
            val defaultChecked = saved?.contains(pkg) ?: true
            val check = CheckBox(this).apply {
                text = label
                textSize = 14f
                isChecked = defaultChecked
                setPadding(0, 2, 0, 2)
            }
            appChecks[pkg] = check
            container.addView(check)
        }
        if (apps.isEmpty()) container.addView(TextView(this).apply { text = "Daftar aplikasi tidak tersedia pada perangkat ini." })
    }

    private fun updateStatus(view: TextView) {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty()
        val active = enabled.contains(packageName)
        val selected = prefs.getStringSet("selected_packages", emptySet())?.size ?: 0
        val voice = prefs.getBoolean("online_voice_consent", false) && prefs.getString("voice_endpoint", "").orEmpty().startsWith("https://")
        val enabledVoice = prefs.getBoolean("voice_enabled", true)
        view.text = "Akses notifikasi: ${if (active) "AKTIF" else "BELUM AKTIF"}\nAplikasi dipantau: $selected\nLayanan suara AI: ${if (voice) "alamat tersimpan" else "belum dikonfigurasi"}\nPembacaan: ${if (enabledVoice) "AKTIF" else "DIJEDA"}"
    }

    private fun testVoice(endpoint: String) {
        Toast.makeText(this, "Menghubungi layanan suara AI…", Toast.LENGTH_SHORT).show()
        Thread {
            var connection: HttpURLConnection? = null
            try {
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12000
                    readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "audio/mpeg")
                }
                connection = conn
                conn.outputStream.use {
                    it.write(JSONObject().put("text", "Halo, ini tes suara Mitra Abadi Transport. Notifikasi transaksi Anda akan dibacakan dengan jelas.").toString().toByteArray(Charsets.UTF_8))
                }
                if (conn.responseCode !in 200..299) {
                    val code = conn.responseCode
                    val detail = try {
                        val raw = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                        val payload = JSONObject(raw)
                        val provider = payload.optInt("provider_status", 0)
                        if (provider > 0) " Penyedia suara HTTP $provider." else " " + payload.optString("error", "")
                    } catch (_: Exception) { "" }
                    runOnUiThread { Toast.makeText(this, "Layanan suara gagal (HTTP $code).$detail", Toast.LENGTH_LONG).show() }
                    return@Thread
                }
                val contentType = conn.contentType.orEmpty().lowercase()
                if (!contentType.startsWith("audio/mpeg") && !contentType.startsWith("audio/mp3")) {
                    throw IllegalStateException("Respons bukan audio MP3")
                }
                val audio = java.io.ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > 8 * 1024 * 1024) throw IllegalStateException("Audio terlalu besar")
                        audio.write(buffer, 0, count)
                    }
                }
                if (audio.size() == 0) throw IllegalStateException("Audio tidak valid")
                val file = java.io.File(cacheDir, "voice-test.mp3")
                file.writeBytes(audio.toByteArray())
                runOnUiThread {
                    try {
                        val player = android.media.MediaPlayer()
                        player.setDataSource(file.absolutePath)
                        player.setOnPreparedListener {
                            it.start()
                            Toast.makeText(this, "Tes suara diputar.", Toast.LENGTH_SHORT).show()
                        }
                        player.setOnCompletionListener { it.release(); file.delete() }
                        player.setOnErrorListener { mp, _, _ -> mp.release(); file.delete(); true }
                        player.prepareAsync()
                    } catch (e: Exception) {
                        file.delete()
                        Toast.makeText(this, "Audio tes gagal diputar.", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Tes suara gagal: ${e.message ?: "koneksi bermasalah"}", Toast.LENGTH_LONG).show() }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }
}
