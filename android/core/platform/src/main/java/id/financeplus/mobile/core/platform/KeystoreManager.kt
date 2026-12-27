package id.financeplus.mobile.core.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object KeystoreManager {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "FinancePlusMobileMasterKeyV1"
    private const val PREF_NAME = "financeplus_keystore_prefs"
    private const val PREF_WRAPPED_KEY = "wrapped_master_key_v1"
    private const val PREF_WRAPPED_IV = "wrapped_master_iv_v1"
    private const val PREF_WRAPPED_BYOK = "wrapped_cloud_byok_v1"
    private const val PREF_WRAPPED_BYOK_IV = "wrapped_cloud_byok_iv_v1"
    private const val PREF_WRAPPED_SAF_PASS = "wrapped_saf_pass_b64"
    private const val PREF_WRAPPED_SAF_PASS_IV = "wrapped_saf_pass_iv_b64"

    @Synchronized
    fun getOrCreateMasterKeyHex(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val wrappedB64 = prefs.getString(PREF_WRAPPED_KEY, null)
        val ivB64 = prefs.getString(PREF_WRAPPED_IV, null)
        val kek = getOrCreateKeyStoreKey()

        val rawMasterKey = if (wrappedB64 != null && ivB64 != null) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val wrapped = Base64.decode(wrappedB64, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(128, iv))
            cipher.doFinal(wrapped)
        } else {
            val fresh = ByteArray(32)
            SecureRandom().nextBytes(fresh)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, kek)
            val wrapped = cipher.doFinal(fresh)
            prefs.edit()
                .putString(PREF_WRAPPED_KEY, Base64.encodeToString(wrapped, Base64.NO_WRAP))
                .putString(PREF_WRAPPED_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .apply()
            fresh
        }
        return rawMasterKey.joinToString("") { "%02x".format(it) }
    }

    @Synchronized
    fun saveOptionalCloudApiKey(context: Context, apiKey: String) {
        val trimmed = apiKey.trim()
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (trimmed.isEmpty()) {
            clearOptionalCloudApiKey(context)
            return
        }
        val kek = getOrCreateKeyStoreKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, kek)
        val wrapped = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(PREF_WRAPPED_BYOK, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .putString(PREF_WRAPPED_BYOK_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
    }

    @Synchronized
    fun getOptionalCloudApiKey(context: Context): String? {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val wrappedB64 = prefs.getString(PREF_WRAPPED_BYOK, null) ?: return null
        val ivB64 = prefs.getString(PREF_WRAPPED_BYOK_IV, null) ?: return null
        return runCatching {
            val kek = getOrCreateKeyStoreKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP)))
            String(cipher.doFinal(Base64.decode(wrappedB64, Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrNull()
    }

    @Synchronized
    fun hasOptionalCloudApiKey(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.contains(PREF_WRAPPED_BYOK) && prefs.contains(PREF_WRAPPED_BYOK_IV)
    }

    @Synchronized
    fun clearOptionalCloudApiKey(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(PREF_WRAPPED_BYOK).remove(PREF_WRAPPED_BYOK_IV).apply()
    }

    @Synchronized
    fun saveSafPassphrase(context: Context, passphrase: String) {
        if (passphrase.isBlank()) {
            clearSafPassphrase(context)
            return
        }
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val kek = getOrCreateKeyStoreKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, kek)
        val wrapped = cipher.doFinal(passphrase.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(PREF_WRAPPED_SAF_PASS, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .putString(PREF_WRAPPED_SAF_PASS_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
    }

    @Synchronized
    fun getSafPassphrase(context: Context): String? {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val wrappedB64 = prefs.getString(PREF_WRAPPED_SAF_PASS, null) ?: return null
        val ivB64 = prefs.getString(PREF_WRAPPED_SAF_PASS_IV, null) ?: return null
        return runCatching {
            val kek = getOrCreateKeyStoreKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP)))
            String(cipher.doFinal(Base64.decode(wrappedB64, Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrNull()
    }

    @Synchronized
    fun hasSafPassphrase(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.contains(PREF_WRAPPED_SAF_PASS) && prefs.contains(PREF_WRAPPED_SAF_PASS_IV)
    }

    @Synchronized
    fun clearSafPassphrase(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(PREF_WRAPPED_SAF_PASS).remove(PREF_WRAPPED_SAF_PASS_IV).apply()
    }

    private fun getOrCreateKeyStoreKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}
