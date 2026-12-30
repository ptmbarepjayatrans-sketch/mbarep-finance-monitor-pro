package id.mbarep.smartmoneyvoice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Free on-device AI/TTS adapter. Prefers an installed Indonesian voice that
 * works without network access; no paid API or remote transaction-text upload.
 */
object LocalFemaleTts {
    private const val TAG = "LocalFemaleTts"
    @Volatile private var engine: TextToSpeech? = null
    @Volatile private var initialized = false
    @Volatile private var initError: String? = null
    private val counter = AtomicInteger(0)

    @Synchronized
    private fun getEngine(context: Context): TextToSpeech {
        engine?.let { if (initialized) return it }
        val ready = CountDownLatch(1)
        initError = null
        val instance = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                try {
                    val tts = engine
                    if (tts == null) {
                        initError = "Mesin suara Android tidak tersedia"
                    } else {
                        val language = tts.setLanguage(Locale("id", "ID"))
                        if (language == TextToSpeech.LANG_MISSING_DATA ||
                            language == TextToSpeech.LANG_NOT_SUPPORTED) {
                            initError = "Data suara Bahasa Indonesia belum tersedia. Pasang melalui Pengaturan > Text-to-speech."
                        } else {
                            // Prefer an Indonesian voice that does not require network access.
                            // Voice names are only hints; Android has no universal gender flag.
                            val voices = tts.voices
                                ?.filter { it.locale.language == "id" }
                                .orEmpty()
                            val offline = voices.filterNot { it.isNetworkConnectionRequired }
                            val candidates = if (offline.isNotEmpty()) offline else voices
                            val preferred = candidates
                                .sortedWith(
                                    compareByDescending<android.speech.tts.Voice> {
                                        val name = it.name.lowercase(Locale.ROOT)
                                        name.contains("female") || name.contains("woman")
                                    }.thenByDescending { it.quality }
                                )
                                .firstOrNull()
                            if (preferred != null) tts.voice = preferred
                            initialized = true
                        }
                    }
                } catch (e: Exception) {
                    initError = e.message ?: "Gagal menyiapkan suara Bahasa Indonesia"
                }
            } else {
                initError = "Mesin Text-to-speech Android gagal dimulai"
            }
            ready.countDown()
        }
        engine = instance
        check(ready.await(15, TimeUnit.SECONDS)) { "Inisialisasi mesin suara melewati batas waktu" }
        check(initialized) { initError ?: "Suara Bahasa Indonesia tidak tersedia" }
        return instance
    }

    @Synchronized
    fun synthesize(context: Context, text: String): File {
        require(text.isNotBlank()) { "Teks suara kosong" }
        val tts = getEngine(context)
        val speed = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getInt("voice_speed", 24).coerceIn(0, 40)
        tts.setSpeechRate((0.82f + speed * 0.009f).coerceIn(0.82f, 1.18f))
        tts.setAudioAttributes(AudioAttributes.Builder()
            .setLegacyStreamType(AudioManager.STREAM_ALARM).build())

        val id = "mbarep-${counter.incrementAndGet()}"
        val output = File(context.cacheDir, "$id.wav")
        val done = CountDownLatch(1)
        val error = AtomicReference<String?>(null)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                if (utteranceId == id) done.countDown()
            }
            @Deprecated("Deprecated in Android")
            override fun onError(utteranceId: String?) {
                if (utteranceId == id) {
                    error.set("Mesin suara gagal membuat audio")
                    done.countDown()
                }
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId == id) {
                    error.set("Mesin suara gagal membuat audio ($errorCode)")
                    done.countDown()
                }
            }
        })
        val result = tts.synthesizeToFile(text.take(450), Bundle(), output, id)
        check(result == TextToSpeech.SUCCESS) { "Mesin suara menolak permintaan audio" }
        check(done.await(35, TimeUnit.SECONDS)) { "Pembuatan suara melewati batas waktu" }
        check(error.get() == null && output.exists() && output.length() > 44L) {
            error.get() ?: "Audio suara tidak berhasil dibuat"
        }
        return output
    }

    @Synchronized
    fun release() {
        try {
            engine?.stop()
            engine?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "TTS shutdown failed", e)
        }
        engine = null
        initialized = false
        initError = null
    }
}
