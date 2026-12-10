package com.roomcare.app.core.local

import com.google.gson.Gson
import com.roomcare.app.core.ui.BusinessException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedBackupEnvelope(
    val encrypted: Boolean = true,
    val formatVersion: Int = 1,
    val saltBase64: String,
    val ivBase64: String,
    val cipherBase64: String
)

object BackupCrypto {
    private const val ITERATIONS = 12000
    private const val KEY_LENGTH_BITS = 256
    private const val GCM_TAG_BITS = 128

    fun validateBackupPassword(password: String) {
        val clean = password.trim()
        val hasLetter = clean.any { it.isLetter() }
        val hasDigit = clean.any { it.isDigit() }
        if (clean.length < 8 || !hasLetter || !hasDigit) {
            throw BusinessException("Mật khẩu sao lưu phải có ít nhất 8 ký tự, gồm cả chữ cái và chữ số.")
        }
    }

    fun encryptJson(plainJson: String, password: String): String {
        validateBackupPassword(password)
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val key = deriveKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encryptedBytes = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        val encoder = Base64.getEncoder()
        return Gson().toJson(
            EncryptedBackupEnvelope(
                saltBase64 = encoder.encodeToString(salt),
                ivBase64 = encoder.encodeToString(iv),
                cipherBase64 = encoder.encodeToString(encryptedBytes)
            )
        )
    }

    fun isEncryptedBackup(rawContent: String): Boolean {
        return try {
            val env = Gson().fromJson(rawContent, EncryptedBackupEnvelope::class.java)
            env != null && env.encrypted && env.cipherBase64.isNotBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun decryptJson(rawContent: String, password: String): String {
        if (!isEncryptedBackup(rawContent)) {
            return rawContent
        }
        if (password.isBlank()) {
            throw BusinessException("File sao lưu đã được mã hóa. Vui lòng nhập mật khẩu giải mã.")
        }
        return try {
            val env = Gson().fromJson(rawContent, EncryptedBackupEnvelope::class.java)
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(env.saltBase64)
            val iv = decoder.decode(env.ivBase64)
            val cipherBytes = decoder.decode(env.cipherBase64)
            val key = deriveKey(password, salt)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            throw BusinessException("Mật khẩu giải mã không đúng hoặc file sao lưu bị hỏng.")
        }
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val secret = factory.generateSecret(spec).encoded
        return SecretKeySpec(secret, "AES")
    }
}
