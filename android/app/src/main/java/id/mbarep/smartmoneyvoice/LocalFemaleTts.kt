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
import java.net.HttpURLConnection
import java.net.URL

/**
 * Offline Indonesian female neural voice.
 * Model weights are fetched once, stored in app-private files, then synthesized fully on-device.
 */
object LocalFemaleTts {
    private const val TAG = "LocalFemaleTts"
    private const val MODEL_URL = "https://huggingface.co/arbo-team/arbotts-nina-v3/resolve/main/arbotts_v3_nina_fp32.onnx"
    private const val CONFIG_URL = "https://huggingface.co/arbo-team/arbotts-nina-v3/resolve/main/arbotts_v3_nina_fp32.onnx.json"
    private const val MIN_MODEL_BYTES = 50_000_000L

    @Volatile private var engine: OfflineTts? = null
    private var initialized = false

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
        val generation = GenerationConfig(
            sid = 0,
            speed = speechSpeed,
            phonemeCodepoints = codepoints
        )
        val audio = tts.generateWithConfig("", generation)
        require(audio.samples.isNotEmpty()) { "Model tidak menghasilkan audio" }
        val output = File(app.cacheDir, "local-female-${System.currentTimeMillis()}.wav")
        check(audio.save(output.absolutePath)) { "Gagal menyimpan audio WAV" }
        return output
    }

    private fun initialize(context: Context): OfflineTts {
        val dir = File(context.filesDir, "local-female-tts").apply { mkdirs() }
        val model = File(dir, "arbotts_v3_nina_fp32.onnx")
        val config = File(dir, "arbotts_v3_nina_fp32.onnx.json")
        val tokens = File(dir, "tokens.txt")

        if (!model.exists() || model.length() < MIN_MODEL_BYTES) download(MODEL_URL, model, MIN_MODEL_BYTES)
        if (!config.exists() || config.length() < 1000L) download(CONFIG_URL, config, 1000L)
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
        val modelConfig = OfflineTtsModelConfig(
            vits = vits,
            numThreads = 2,
            debug = false,
            provider = "cpu"
        )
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

    private fun download(url: String, destination: File, minimumBytes: Long) {
        val temporary = File(destination.parentFile, destination.name + ".part")
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 180000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "MitraAbadi-SmartMoneyVoice/1.0")
            }
            check(connection.responseCode in 200..299) { "Unduhan model HTTP ${connection.responseCode}" }
            connection.inputStream.use { input ->
                temporary.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                }
            }
            check(temporary.length() >= minimumBytes) { "File model tidak lengkap (${temporary.length()} byte)" }
            if (destination.exists()) destination.delete()
            check(temporary.renameTo(destination)) { "Tidak dapat menyimpan file model" }
        } catch (e: Exception) {
            temporary.delete()
            throw e
        } finally {
            connection?.disconnect()
        }
    }

    @Synchronized
    fun release() {
        try { engine?.release() } catch (e: Exception) { Log.w(TAG, "Release TTS engine failed", e) }
        engine = null
    }
}
