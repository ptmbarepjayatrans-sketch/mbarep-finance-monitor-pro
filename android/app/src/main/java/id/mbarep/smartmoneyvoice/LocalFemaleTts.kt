package id.mbarep.smartmoneyvoice

import android.content.Context
import android.util.Log
import com.github.csukuangfj.piper.phonemize.piperPhonemizeInitialize
import com.github.csukuangfj.piper.phonemize.piperPhonemizeText
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import org.json.JSONObject
import java.io.File

/**
 * Bundled Indonesian female neural voice. Model and configuration ship inside the APK.
 * Synthesis is performed locally; no transaction text is sent to an online TTS provider.
 */
object LocalFemaleTts {
    private const val TAG = "LocalFemaleTts"
    private const val MODEL_ASSET = "voice/arbotts_v3_nina_fp32.onnx"
    private const val CONFIG_ASSET = "voice/arbotts_v3_nina_fp32.onnx.json"
    private const val MIN_MODEL_BYTES = 50_000_000L

    @Volatile private var engine: OfflineTts? = null
    @Volatile private var initialized = false

    @Synchronized
    fun synthesize(context: Context, text: String): File {
        require(text.isNotBlank()) { "Teks suara kosong" }
        val app = context.applicationContext
        val tts = engine ?: initialize(app)
        val phonemes = piperPhonemizeText(text.take(600), "id")
            ?: throw IllegalStateException("Fonem Bahasa Indonesia gagal dibuat")
        val codepoints = try {
            Array(phonemes.numSentences) { index -> phonemes.getPhonemes(index) }
        } finally {
            phonemes.close()
        }
        require(codepoints.isNotEmpty()) { "Tidak ada kalimat yang dapat dibacakan" }

        val speedSetting = app.getSharedPreferences("settings", Context.MODE_PRIVATE).getInt("voice_speed", 24)
        val speechSpeed = (0.80f + speedSetting.coerceIn(0, 40) * 0.01f).coerceIn(0.80f, 1.20f)
        val generation = GenerationConfig(sid = 0, speed = speechSpeed, phonemeCodepoints = codepoints)
        val audio = tts.generateWithConfig("", generation)
        require(audio.samples.isNotEmpty()) { "Model tidak menghasilkan audio" }
        val output = File(app.cacheDir, "local-female-${System.currentTimeMillis()}.wav")
        check(audio.save(output.absolutePath)) { "Gagal menyimpan audio WAV" }
        return output
    }

    private fun initialize(context: Context): OfflineTts {
        // The FP32 voice model is large. Refuse initialization under severe memory
        // pressure instead of risking an OS kill while native ONNX allocates tensors.
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val memoryInfo = android.app.ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        val minimumFreeMemory = 160L * 1024L * 1024L
        check(!memoryInfo.lowMemory && memoryInfo.availMem >= minimumFreeMemory) {
            "Memori HP sedang penuh. Tutup aplikasi lain lalu coba tes suara kembali."
        }
        val dir = File(context.filesDir, "local-female-tts").apply { mkdirs() }
        val model = File(dir, "arbotts_v3_nina_fp32.onnx")
        val config = File(dir, "arbotts_v3_nina_fp32.onnx.json")
        val tokens = File(dir, "tokens.txt")

        // Copy the bundled model once into private app storage for the native ONNX runtime.
        if (!model.exists() || model.length() < MIN_MODEL_BYTES) {
            val temporary = File(dir, "model-copy.tmp")
            try {
                context.assets.open(MODEL_ASSET).use { input ->
                    temporary.outputStream().use { output -> input.copyTo(output) }
                }
                check(temporary.length() >= MIN_MODEL_BYTES) { "Salinan model suara tidak lengkap" }
                if (model.exists()) model.delete()
                check(temporary.renameTo(model)) { "Gagal memasang model suara ke penyimpanan aplikasi" }
            } finally {
                temporary.delete()
            }
        }
        if (!config.exists() || config.length() < 1000L) {
            val temporary = File(dir, "config-copy.tmp")
            try {
                context.assets.open(CONFIG_ASSET).use { input ->
                    temporary.outputStream().use { output -> input.copyTo(output) }
                }
                check(temporary.length() >= 1000L) { "Salinan konfigurasi suara tidak lengkap" }
                if (config.exists()) config.delete()
                check(temporary.renameTo(config)) { "Gagal memasang konfigurasi suara" }
            } finally {
                temporary.delete()
            }
        }
        check(model.length() >= MIN_MODEL_BYTES) { "Model suara dalam APK tidak lengkap" }
        check(config.length() >= 1000L) { "Konfigurasi suara dalam APK tidak lengkap" }
        if (!tokens.exists() || tokens.length() < 100L) createTokens(config, tokens)

        if (!initialized) {
            val result = piperPhonemizeInitialize(context)
            check(result == 0) { "Mesin fonem Bahasa Indonesia gagal dimulai ($result)" }
            initialized = true
        }

        val vits = OfflineTtsVitsModelConfig(
            model = model.absolutePath,
            tokens = tokens.absolutePath,
            noiseScale = 0.667f,
            noiseScaleW = 0.8f,
            lengthScale = 1.0f
        )
        val modelConfig = OfflineTtsModelConfig(vits = vits, numThreads = 1, debug = false, provider = "cpu")
        val configObject = OfflineTtsConfig(model = modelConfig, maxNumSentences = 1)
        return OfflineTts(config = configObject).also { engine = it }
    }

    private fun createTokens(configFile: File, tokenFile: File) {
        val root = JSONObject(configFile.readText(Charsets.UTF_8))
        val phonemes = root.getJSONObject("phoneme_id_map")
        val rows = ArrayList<Pair<Int, String>>()
        val keys = phonemes.keys()
        while (keys.hasNext()) {
            val symbol = keys.next()
            val ids = phonemes.getJSONArray(symbol)
            if (ids.length() > 0) rows.add(ids.getInt(0) to symbol)
        }
        val content = rows.sortedBy { it.first }.joinToString("\n") { (id, symbol) -> "$symbol $id" } + "\n"
        tokenFile.writeText(content, Charsets.UTF_8)
    }

    @Synchronized
    fun release() {
        try { engine?.release() } catch (e: Exception) { Log.w(TAG, "Release TTS engine failed", e) }
        engine = null
    }
}
