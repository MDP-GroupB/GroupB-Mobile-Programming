package com.groupb.scpd.data.pass

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Device-local storage for per-event pass seeds. Interface so ViewModels can be unit-tested on the JVM. */
interface PassSeedStore {
    fun saveSeed(uid: String, eventId: String, seed: String)
    fun getSeed(uid: String, eventId: String): String?
    fun hasSeed(uid: String, eventId: String): Boolean
    fun removeSeed(uid: String, eventId: String)
}

/**
 * Keeps one secret seed per (user, event) encrypted with Android Keystore on the phone.
 * Seeds never leave the device and are excluded from backups.
 */
class SeedStore(context: Context) : PassSeedStore {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun saveSeed(uid: String, eventId: String, seed: String) {
        val encrypted = encryptWithKeystore(seed)
        prefs.edit()
            .putString(keyFor(uid, eventId), encrypted)
            .apply()
    }

    override fun getSeed(uid: String, eventId: String): String? {
        val encoded = prefs.getString(keyFor(uid, eventId), null) ?: return null
        return decryptWithKeystore(encoded)?.takeIf { it.isNotBlank() }
    }

    override fun hasSeed(uid: String, eventId: String): Boolean {
        return getSeed(uid, eventId) != null
    }

    override fun removeSeed(uid: String, eventId: String) {
        prefs.edit()
            .remove(keyFor(uid, eventId))
            .apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptWithKeystore(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptWithKeystore(encoded: String): String? {
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) return null
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateSecretKey(),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            )
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun keyFor(uid: String, eventId: String): String = "seed_${uid}_$eventId"

    companion object {
        private const val PREFS_NAME = "scpd_pass_seeds_encrypted"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "scpd_pass_seed_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}