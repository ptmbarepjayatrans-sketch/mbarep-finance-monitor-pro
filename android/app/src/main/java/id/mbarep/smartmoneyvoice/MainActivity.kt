package id.mbarep.smartmoneyvoice

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.View
import android.view.animation.DecelerateInterpolator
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
            setOnClickListener {
                try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                catch (e: Exception) { Toast.makeText(this@MainActivity, "Pengaturan akses notifikasi tidak dapat dibuka di perangkat ini.", Toast.LENGTH_LONG).show() }
            }
        })
        root.addView(Button(this).apply {
            text = "IZINKAN BERJALAN DI LATAR BELAKANG"
            setOnClickListener {
                try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                catch (e: Exception) { Toast.makeText(this@MainActivity, "Buka Pengaturan Android > Baterai > Optimasi baterai untuk mengizinkan aplikasi berjalan.", Toast.LENGTH_LONG).show() }
            }
        })
        root.addView(Button(this).apply {
            text = "HENTIKAN SUARA & ANTREAN"
            setOnClickListener {
                VoiceAnnouncementManager.stopAll()
                Toast.makeText(this@MainActivity, "Suara dihentikan dan antrean dikosongkan.", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(Button(this).apply {
            text = "✦  PENGATURAN TRANSAKSI"
            setOnClickListener {
                try { startActivity(Intent(this@MainActivity, BatterySettingsActivity::class.java)) }
                catch (e: Exception) { Toast.makeText(this@MainActivity, "Pengaturan transaksi gagal dibuka: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        })
        root.addView(Button(this).apply {
            text = "🎙  VOICE STUDIO – ATUR SUARA"
            setOnClickListener {
                try { startActivity(Intent(this@MainActivity, VoiceStudioActivity::class.java)) }
                catch (e: Exception) { Toast.makeText(this@MainActivity, "Voice Studio gagal dibuka: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        })
        root.addView(TextView(this).apply {
            text = "Layanan notifikasi berjalan melalui sistem Android, termasuk saat layar terkunci atau aplikasi ditutup dari layar terbaru. Di OPPO, aktifkan Mulai Otomatis dan izinkan baterai tanpa pembatasan agar lebih andal."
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
                prefs.edit().putStringSet("selected_packages", selected.toSet()).commit()
                Toast.makeText(this@MainActivity, "${selected.size} aplikasi dipilih.", Toast.LENGTH_SHORT).show()
                updateStatus(status)
            }
        })
        root.addView(TextView(this).apply {
            text = "AGAR TIDAK ADA SUARA BERTABRAKAN"
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(0xFFE8B94F.toInt())
            setPadding(0, pad, 0, 4)
        })
        root.addView(TextView(this).apply {
            text = "Atur suara notifikasi bank/e-wallet pilihan menjadi Senyap atau nonaktifkan Suara di pengaturan Android. Notifikasi visual tetap dapat muncul. Android tidak mengizinkan aplikasi ini mematikan suara aplikasi lain secara otomatis."
            textSize = 12f
            setTextColor(0xFFB8C5D9.toInt())
            setPadding(0, 0, 0, pad / 2)
        })
        root.addView(Button(this).apply {
            text = "ATUR SUARA NOTIFIKASI BANK / E-WALLET"
            setOnClickListener { openSelectedAppNotificationSettings() }
        })
        root.addView(TextView(this).apply {
            text = "SUARA PEREMPUAN LOKAL • GRATIS"
            textSize = 18f
            setTextColor(0xFFF3F6FC.toInt())
            setPadding(0, pad, 0, 4)
        })
        root.addView(TextView(this).apply {
            text = "Mesin suara Nina Bahasa Indonesia sudah tertanam di APK. Pengumuman diproses langsung di HP, gratis, dan dapat berjalan offline tanpa unduhan model tambahan atau mengirim isi transaksi ke server."
            textSize = 13f
            setTextColor(0xFFB8C5D9.toInt())
            setPadding(0, 4, 0, pad)
        })
        val voiceEnabled = CheckBox(this).apply {
            text = "Pembacaan suara aktif (hapus centang untuk jeda)"
            isChecked = prefs.getBoolean("voice_enabled", true)
            setPadding(0, 0, 0, pad / 2)
        }
        root.addView(voiceEnabled)
        root.addView(Button(this).apply {
            text = "SIMPAN PENGATURAN SUARA LOKAL"
            setOnClickListener {
                prefs.edit()
                    .putString("voice_provider", "local_nina")
                    .putBoolean("voice_enabled", voiceEnabled.isChecked)
                    .putBoolean("online_voice_consent", false)
                    .commit()
                Toast.makeText(this@MainActivity, "Mode suara lokal gratis disimpan.", Toast.LENGTH_SHORT).show()
                updateStatus(status)
            }
        })
        root.addView(Button(this).apply {
            text = "▶  TES SUARA PEREMPUAN LOKAL"
            setOnClickListener {
                if (!voiceEnabled.isChecked) {
                    Toast.makeText(this@MainActivity, "Aktifkan pembacaan suara terlebih dahulu.", Toast.LENGTH_SHORT).show()
                } else {
                    prefs.edit().putString("voice_provider", "local_nina").commit()
                    VoiceAnnouncementManager.enqueue(
                        this@MainActivity, "",
                        "Halo, ini suara perempuan lokal Mitra Abadi. Dana masuk sebesar satu juta dua ratus lima puluh ribu rupiah."
                    )
                    Toast.makeText(this@MainActivity, "Tes suara diproses langsung di perangkat menggunakan model yang sudah tertanam di APK.", Toast.LENGTH_LONG).show()
                }
            }
        })
        root.addView(Button(this).apply {
            text = "PERIKSA STATUS SISTEM"
            setOnClickListener { updateStatus(status) }
        })
        root.addView(TextView(this).apply {
            text = "Privasi: notifikasi aplikasi pilihan diproses di perangkat. PIN, OTP, kata sandi, dan kode verifikasi disaring. Suara dibuat lokal dari model di dalam APK; teks transaksi tidak dikirim ke layanan TTS online dan audio sementara dihapus setelah diputar."
            textSize = 12f
            setTextColor(0xFFB8C5D9.toInt())
            setPadding(0, pad * 2, 0, 0)
        })
        setContentView(ScrollView(this).apply { addView(root) })
        animatePremiumInterface(root)
        updateStatus(status)
        requestNotificationPermissionIfNeeded()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 889)
        }
    }

    private fun animatePremiumInterface(root: LinearLayout) {
        // Elegant staggered entrance for every dashboard section.
        for (index in 0 until root.childCount) {
            val child = root.getChildAt(index)
            child.alpha = 0f
            child.translationY = 22f * resources.displayMetrics.density
            child.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay((index * 34L).coerceAtMost(680L))
                .setDuration(520L)
                .setInterpolator(DecelerateInterpolator(1.7f))
                .start()
            if (child is Button) {
                child.setOnTouchListener { view, event ->
                    when (event.action) {
                        android.view.MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.975f).scaleY(0.975f).setDuration(90L).start()
                        android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                            view.animate().scaleX(1f).scaleY(1f).setDuration(150L).start()
                    }
                    false
                }
            }
        }
        val logo = root.getChildAt(0)
        logo.pivotX = logo.width / 2f
        logo.pivotY = logo.height / 2f
        ObjectAnimator.ofFloat(logo, View.ALPHA, 0.82f, 1f).apply {
            duration = 2200L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            startDelay = 900L
            start()
        }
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
        val financialKeywords = listOf(
            "bank", "bca", "bri", "bni", "mandiri", "dana", "ovo", "gopay", "go pay",
            "gojek", "shopee", "linkaja", "link aja", "jago", "blu", "seabank", "sea bank",
            "neobank", "neo commerce", "byond", "bsi", "octo", "wondr", "livin", "brimo",
            "mybca", "klikbca", "qris", "wallet", "dompet", "payment", "finansial", "finance"
        )
        val apps = activities.mapNotNull { info ->
            val pkg = info.activityInfo.packageName
            val label = info.loadLabel(packageManager).toString()
            val identity = "$label $pkg".lowercase()
            if (pkg == packageName || financialKeywords.none { identity.contains(it) }) null
            else Triple(pkg, label, info)
        }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
        apps.forEach { (pkg, label, _) ->
            val defaultChecked = saved?.contains(pkg) ?: false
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


    private fun openSelectedAppNotificationSettings() {
        val selected = appChecks.filterValues { it.isChecked }.keys.toList()
        if (selected.isEmpty()) {
            Toast.makeText(this, "Pilih aplikasi bank/e-wallet terlebih dahulu.", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = selected.map { pkg ->
            try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) { pkg }
        }.toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle("Pilih aplikasi yang ingin disenyapkan")
            .setItems(labels) { _, which ->
                val pkg = selected[which]
                val settingsIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
                    .putExtra("app_package", pkg)
                try {
                    startActivity(settingsIntent)
                } catch (_: Exception) {
                    try {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:$pkg")))
                    } catch (_: Exception) {
                        Toast.makeText(this, "Pengaturan aplikasi tidak dapat dibuka.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("TUTUP", null)
            .show()
    }

    private fun updateStatus(view: TextView) {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty()
        val active = enabled.contains(packageName)
        val selected = prefs.getStringSet("selected_packages", emptySet())?.size ?: 0
        val voice = prefs.getString("voice_provider", "local_nina") == "local_nina"
        val enabledVoice = prefs.getBoolean("voice_enabled", true)
        val listenerConnected = prefs.getBoolean("listener_connected", false)
        val notificationPermission = android.os.Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        view.text = "Akses notifikasi: ${if (active) "AKTIF" else "BELUM AKTIF"}\nIzin notifikasi aplikasi: ${if (notificationPermission) "AKTIF" else "BELUM AKTIF"}\nLayanan pemantau: ${if (listenerConnected) "TERHUBUNG" else "BELUM TERHUBUNG"}\nAplikasi dipantau: $selected\nLayanan suara: ${if (voice) "Nina lokal gratis" else "belum dikonfigurasi"}\nPembacaan: ${if (enabledVoice) "AKTIF" else "DIJEDA"}"
    }

    private fun testVoice(endpoint: String) {
        VoiceAnnouncementManager.enqueue(
            this,
            endpoint,
            "Halo, ini tes suara Mitra Abadi Transport. Bunyi penanda akan terdengar, kemudian suara perempuan membacakan pengumuman transaksi."
        )
        Toast.makeText(this, "Tes suara masuk antrean bersama notifikasi lainnya.", Toast.LENGTH_SHORT).show()
    }


    private fun checkVoiceConnection(endpoint: String) {
        Toast.makeText(this, "Memeriksa layanan suara AI…", Toast.LENGTH_SHORT).show()
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10000
                    readTimeout = 20000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "audio/mpeg")
                }
                connection.outputStream.use {
                    it.write(JSONObject().put("text", "Tes koneksi suara Mitra Abadi.").toString().toByteArray(Charsets.UTF_8))
                }
                val code = connection.responseCode
                val type = connection.contentType.orEmpty().lowercase()
                val ok = code in 200..299 && (type.startsWith("audio/mpeg") || type.startsWith("audio/mp3"))
                runOnUiThread {
                    Toast.makeText(
                        this,
                        if (ok) "Layanan suara AI TERHUBUNG dan mengirim MP3." else "Layanan suara belum siap (HTTP $code, $type).",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Koneksi suara gagal: ${e.message ?: "jaringan bermasalah"}", Toast.LENGTH_LONG).show()
                }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

}
