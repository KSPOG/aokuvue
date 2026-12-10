package app.aokuvue.android

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.KeyStore

class AccountToken(context: Context) {
    private val prefs = context.getSharedPreferences("anilist_account", Context.MODE_PRIVATE)
    private val alias = "aokuvue_anilist_token"
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun key(): SecretKey {
        val existing = store().getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun save(token: String, userId: Int) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encoded = Base64.encodeToString(cipher.doFinal(token.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        check(prefs.edit().putString("ciphertext", encoded).putString("iv", iv)
            .putInt("userId", userId).putBoolean("autoSync", false).putBoolean("autoImport", false).remove("lastImport").commit()) { "Could not save account" }
    }
    fun read(): String? = runCatching {
        val encrypted = prefs.getString("ciphertext", null) ?: return null
        val iv = prefs.getString("iv", null) ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        String(cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrNull()
    fun userId() = prefs.getInt("userId", 0)
    fun autoSync() = prefs.getBoolean("autoSync", false)
    fun setAutoSync(value: Boolean) { prefs.edit().putBoolean("autoSync", value).apply() }
    fun autoImport() = prefs.getBoolean("autoImport", false)
    fun setAutoImport(value: Boolean) { prefs.edit().putBoolean("autoImport", value).apply() }
    fun lastImport() = prefs.getLong("lastImport", 0L)
    fun markImport(time: Long) { prefs.edit().putLong("lastImport", time).apply() }
    fun clear() {
        prefs.edit().clear().commit()
        runCatching { store().deleteEntry(alias) }
    }
}
