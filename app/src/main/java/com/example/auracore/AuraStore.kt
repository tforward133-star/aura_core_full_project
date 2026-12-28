package com.example.auracore

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypted key-value store for AuraOS.
 *
 * Values are encrypted with AES-256-GCM. The key lives in the Android Keystore
 * and never leaves it. Each new value is bound to its key name with GCM
 * associated data, so a value cannot be moved to another key. Writes are
 * committed to disk before they report success. Old two-part values are still
 * readable.
 */
class AuraStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    @Volatile
    private var cachedKey: SecretKey? = null

    private fun masterKey(): SecretKey {
        cachedKey?.let { return it }

        synchronized(lock) {
            cachedKey?.let { return it }

            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
            keyStore.load(null)

            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            val key = existing ?: generateKey()
            cachedKey = key
            return key
        }
    }

    private fun generateKey(): SecretKey {
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .setUserAuthenticationRequired(false)
                .build()
        )
        return generator.generateKey()
    }

    fun put(key: String, value: String): Boolean {
        if (key.isBlank()) return false

        return synchronized(lock) {
            try {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, masterKey())
                cipher.updateAAD(key.toByteArray(Charsets.UTF_8))

                val iv = cipher.iv
                val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
                val blob = FORMAT_VERSION + ":" +
                    Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                    Base64.encodeToString(encrypted, Base64.NO_WRAP)

                prefs.edit().putString(key, blob).commit()
            } catch (_: Exception) {
                cachedKey = null
                false
            }
        }
    }

    fun get(key: String, fallback: String = ""): String = getOrNull(key) ?: fallback

    fun getOrNull(key: String): String? {
        return synchronized(lock) {
            val blob = prefs.getString(key, null) ?: return null

            try {
                val parts = blob.split(":")
                val versioned = parts.size == 3 && parts[0] == FORMAT_VERSION

                val ivPart: String
                val dataPart: String

                when {
                    versioned -> {
                        ivPart = parts[1]
                        dataPart = parts[2]
                    }

                    parts.size == 2 -> {
                        ivPart = parts[0]
                        dataPart = parts[1]
                    }

                    else -> return null
                }

                val iv = Base64.decode(ivPart, Base64.NO_WRAP)
                val encrypted = Base64.decode(dataPart, Base64.NO_WRAP)

                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    masterKey(),
                    GCMParameterSpec(TAG_BITS, iv)
                )
                if (versioned) {
                    cipher.updateAAD(key.toByteArray(Charsets.UTF_8))
                }

                String(cipher.doFinal(encrypted), Charsets.UTF_8)
            } catch (_: Exception) {
                cachedKey = null
                null
            }
        }
    }

    fun remove(key: String): Boolean {
        return synchronized(lock) {
            prefs.edit().remove(key).commit()
        }
    }

    fun count(): Int {
        return try {
            prefs.all.keys.count { prefs.getString(it, null) != null }
        } catch (_: Exception) {
            0
        }
    }

    companion object {
        private const val PREFS_NAME = "aura_secure_store"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "aura_master_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT_VERSION = "v1"
        private const val TAG_BITS = 128
    }
}
