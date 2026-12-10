package com.roomcare.app.core.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.google.gson.Gson
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class BiometricCredentials(
    val phone: String = "",
    val password: String = "",
    val accessToken: String = "",
    val userId: String = "",
    val organizationId: String = "",
    val fullName: String = "",
    val role: String = "",
    val permissions: String = ""
)

/**
 * Encrypts enrolled quick-login credentials in Android Keystore AES-256-GCM.
 */
object BiometricVault {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "nhp_tro_biometric_vault_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private data class Envelope(val iv: String, val cipher: String)

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encrypt(creds: BiometricCredentials): String {
        val json = Gson().toJson(creds).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(json)
        val env = Envelope(
            iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
            cipher = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        )
        return Gson().toJson(env)
    }

    fun decrypt(raw: String): BiometricCredentials? {
        if (raw.isBlank()) return null
        return runCatching {
            val env = Gson().fromJson(raw, Envelope::class.java) ?: return null
            val iv = Base64.decode(env.iv, Base64.NO_WRAP)
            val cipherBytes = Base64.decode(env.cipher, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            val plain = String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
            Gson().fromJson(plain, BiometricCredentials::class.java)
        }.getOrNull()
    }
}
