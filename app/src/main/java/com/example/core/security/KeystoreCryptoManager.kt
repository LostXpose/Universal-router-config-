package com.example.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

interface KeystoreCryptoManager {
    fun encrypt(plaintext: String): String
    fun decrypt(ciphertextPayload: String): String?
    fun isHardwareOrKeystoreBacked(): Boolean
}

class AndroidKeystoreCryptoManager(
    private val keyAlias: String = "universal_master_wifi_cred_key_v1"
) : KeystoreCryptoManager {

    private var ephemeralFallbackKey: SecretKey? = null
    private var backedByKeystore: Boolean = true

    override fun isHardwareOrKeystoreBacked(): Boolean = backedByKeystore

    private fun getOrCreateSecretKey(): SecretKey {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(keyAlias, null) as? SecretKey
            if (existing != null) {
                backedByKeystore = true
                return existing
            }
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGenerator.init(spec)
            backedByKeystore = true
            keyGenerator.generateKey()
        } catch (_: Throwable) {
            // Unit-test JVM / Robolectric fallback when AndroidKeyStore provider is unavailable.
            backedByKeystore = false
            ephemeralFallbackKey ?: KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
                .also { ephemeralFallbackKey = it }
        }
    }

    override fun encrypt(plaintext: String): String {
        val key = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encryptedBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val buffer = ByteBuffer.allocate(4 + iv.size + encryptedBytes.size)
        buffer.putInt(iv.size)
        buffer.put(iv)
        buffer.put(encryptedBytes)
        return Base64.encodeToString(buffer.array(), Base64.NO_WRAP)
    }

    override fun decrypt(ciphertextPayload: String): String? {
        return try {
            val raw = Base64.decode(ciphertextPayload, Base64.NO_WRAP)
            val buffer = ByteBuffer.wrap(raw)
            val ivSize = buffer.int
            if (ivSize !in 12..32 || buffer.remaining() <= ivSize) return null
            val iv = ByteArray(ivSize)
            buffer.get(iv)
            val cipherBytes = ByteArray(buffer.remaining())
            buffer.get(cipherBytes)

            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}

class InMemoryTestCryptoManager : KeystoreCryptoManager {
    private val key = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")

    override fun isHardwareOrKeystoreBacked(): Boolean = false

    override fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val buffer = ByteBuffer.allocate(4 + iv.size + cipherBytes.size)
        buffer.putInt(iv.size)
        buffer.put(iv)
        buffer.put(cipherBytes)
        return java.util.Base64.getEncoder().encodeToString(buffer.array())
    }

    override fun decrypt(ciphertextPayload: String): String? {
        return try {
            val raw = java.util.Base64.getDecoder().decode(ciphertextPayload)
            val buffer = ByteBuffer.wrap(raw)
            val ivSize = buffer.int
            val iv = ByteArray(ivSize)
            buffer.get(iv)
            val cipherBytes = ByteArray(buffer.remaining())
            buffer.get(cipherBytes)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }
}
