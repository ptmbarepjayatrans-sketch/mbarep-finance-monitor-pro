package id.biz.mitraabadi.trader

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SecretStore {
    private const val PREF = "mab_secure"
    private const val KEY_ALIAS = "mab_trader_config_key"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }
    fun saveConfig(context: Context, baseUrl: String, token: String) {
        require(baseUrl.startsWith("https://")) { "API wajib HTTPS" }
        require(token.length >= 24) { "Token sesi tidak valid" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(JSONObject().put("url", baseUrl.trimEnd('/')).put("token", token).toString().toByteArray())
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString("config", Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)).apply()
    }
    fun loadConfig(context: Context): ApiConfig? {
        return try {
            val raw = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("config", null) ?: return null
            val packed = Base64.decode(raw, Base64.NO_WRAP)
            val iv = packed.copyOfRange(0, 12)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            val obj = JSONObject(String(cipher.doFinal(packed.copyOfRange(12, packed.size))))
            ApiConfig(obj.getString("url"), obj.getString("token"))
        } catch (_: Exception) { null }
    }
}
