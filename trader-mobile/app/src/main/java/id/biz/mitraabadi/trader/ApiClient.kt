package id.biz.mitraabadi.trader

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ApiConfig(val baseUrl: String, val token: String)

object ApiClient {
    private const val DEFAULT_URL = "https://trader-api.mitraabadi.biz.id"
    fun defaultUrl() = DEFAULT_URL
    fun pair(baseUrl: String, code: String): String {
        require(baseUrl.trim().startsWith("https://")) { "Alamat API wajib HTTPS" }
        val conn = (URL(baseUrl.trim().trimEnd('/') + "/v1/auth/pair").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 7000; readTimeout = 7000
            setRequestProperty("Accept", "application/json"); setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) MitraAbadiTrader/1.0"); setRequestProperty("Content-Type", "application/json"); doOutput = true
        }
        try {
            conn.outputStream.use { it.write(JSONObject().put("code", code).toString().toByteArray(Charsets.UTF_8)) }
            val codeHttp = conn.responseCode
            val stream = if (codeHttp in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
            if (codeHttp !in 200..299) throw IllegalStateException("Pairing ditolak ($codeHttp)")
            return JSONObject(raw).getString("token")
        } finally { conn.disconnect() }
    }
    fun request(context: Context, path: String, method: String = "GET", body: JSONObject? = null, timeoutMs: Int = 7000): JSONObject {
        val cfg = SecretStore.loadConfig(context) ?: throw IllegalStateException("Aplikasi belum dipasangkan")
        require(cfg.baseUrl.startsWith("https://")) { "Alamat API wajib HTTPS" }
        val conn = (URL(cfg.baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 7000; readTimeout = timeoutMs.coerceIn(7000, 120000)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) MitraAbadiTrader/1.0")
            setRequestProperty("Authorization", "Bearer ${cfg.token}")
            if (body != null) { doOutput = true; setRequestProperty("Content-Type", "application/json") }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
            if (code !in 200..299) {
                val detail = try { val obj = JSONObject(raw); obj.optString("detail").takeIf { it.isNotBlank() } ?: obj.optString("error").takeIf { it.isNotBlank() } ?: "API error $code" } catch (_: Exception) { "API error $code" }
                throw IllegalStateException(detail)
            }
            return JSONObject(raw)
        } finally { conn.disconnect() }
    }
}
