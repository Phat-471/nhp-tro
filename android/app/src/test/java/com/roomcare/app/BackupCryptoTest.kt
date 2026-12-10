package com.roomcare.app

import com.google.gson.Gson
import com.roomcare.app.core.local.BackupCrypto
import com.roomcare.app.core.local.EncryptedBackupEnvelope
import com.roomcare.app.core.ui.BusinessException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupCryptoTest {

    private fun expectFailure(block: () -> Unit) {
        try {
            block()
            fail("Expected BusinessException")
        } catch (_: BusinessException) {
            // Expected
        }
    }

    @Test
    fun strongPasswordValidation_rejectsWeakPasswords() {
        expectFailure { BackupCrypto.validateBackupPassword("") }
        expectFailure { BackupCrypto.validateBackupPassword("abc123") }
        expectFailure { BackupCrypto.validateBackupPassword("12345678") }
        expectFailure { BackupCrypto.validateBackupPassword("abcdefgh") }

        BackupCrypto.validateBackupPassword("NhpTro2026")
    }

    @Test
    fun encryptDecrypt_roundTripAndTamperRejection() {
        val sampleJson = """{"version":2,"organization":{"id":"o1","name":"Khu An Bình"}}"""
        val encrypted = BackupCrypto.encryptJson(sampleJson, "NhpTro2026")

        assertTrue(BackupCrypto.isEncryptedBackup(encrypted))
        assertFalse(BackupCrypto.isEncryptedBackup(sampleJson))
        assertNotEquals(sampleJson, encrypted)

        val decrypted = BackupCrypto.decryptJson(encrypted, "NhpTro2026")
        assertEquals(sampleJson, decrypted)

        expectFailure { BackupCrypto.decryptJson(encrypted, "WrongPass1") }
        expectFailure { BackupCrypto.decryptJson(encrypted, "") }

        val env = Gson().fromJson(encrypted, EncryptedBackupEnvelope::class.java)
        val tampered = Gson().toJson(env.copy(cipherBase64 = "AAAA" + env.cipherBase64.drop(4)))
        expectFailure { BackupCrypto.decryptJson(tampered, "NhpTro2026") }
    }
}
