package com.rafiullah.rafinet.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class KeystoreStorage {

    private var fallbackKey: SecretKey? = null

    private val keyStore: KeyStore? = try {
        KeyStore.getInstance(ANDROID_KEYSTORE).apply {
            load(null)
        }
    } catch (_: Exception) {
        null
    }

    init {
        getOrCreateSecretKey()
    }

    @Synchronized
    private fun getOrCreateSecretKey(): SecretKey {
        if (keyStore == null) {
            // JVM / Robolectric fallback key
            return fallbackKey ?: synchronized(this) {
                fallbackKey ?: run {
                    val keyGen = KeyGenerator.getInstance("AES")
                    keyGen.init(256)
                    val generated = keyGen.generateKey()
                    fallbackKey = generated
                    generated
                }
            }
        }

        try {
            val aliasToUse = if (keyStore.containsAlias(KEY_ALIAS)) {
                KEY_ALIAS
            } else if (keyStore.containsAlias(LEGACY_KEY_ALIAS)) {
                LEGACY_KEY_ALIAS
            } else {
                KEY_ALIAS
            }

            if (!keyStore.containsAlias(aliasToUse)) {
                val keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    ANDROID_KEYSTORE
                )
                val keyGenSpec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()

                keyGenerator.init(keyGenSpec)
                keyGenerator.generateKey()
            }

            val finalAlias = if (keyStore.containsAlias(KEY_ALIAS)) KEY_ALIAS else LEGACY_KEY_ALIAS
            val entry = keyStore.getEntry(finalAlias, null)
            if (entry is KeyStore.SecretKeyEntry) {
                return entry.secretKey
            } else {
                // Key corrupted or invalid, recreate it
                keyStore.deleteEntry(finalAlias)
                return getOrCreateSecretKey()
            }
        } catch (e: Exception) {
            // Last resort fallback
            val keyGen = KeyGenerator.getInstance("AES")
            keyGen.init(256)
            return keyGen.generateKey()
        }
    }

    fun encrypt(plainText: String?): String? {
        if (plainText.isNullOrEmpty()) return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

            val encodedIv = android.util.Base64.encodeToString(iv, android.util.Base64.NO_WRAP)
            val encodedCipher = android.util.Base64.encodeToString(cipherText, android.util.Base64.NO_WRAP)
            "$encodedIv:$encodedCipher"
        } catch (_: Exception) {
            null
        }
    }

    fun decrypt(encryptedPayload: String?): String? {
        if (encryptedPayload.isNullOrEmpty()) return null
        return try {
            val parts = encryptedPayload.split(":")
            if (parts.size != 2) return null
            val iv = android.util.Base64.decode(parts[0], android.util.Base64.NO_WRAP)
            val cipherText = android.util.Base64.decode(parts[1], android.util.Base64.NO_WRAP)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)

            val decryptedBytes = cipher.doFinal(cipherText)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "RafiNet_MasterKey"
        private const val LEGACY_KEY_ALIAS = "SecureTunnel_MasterKey"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}
