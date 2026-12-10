package com.roomcare.app

import com.roomcare.app.core.ui.VietQrGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VietQrGeneratorTest {
    @Test
    fun buildPayload_containsAmountAndPrefix() {
        val payload = VietQrGenerator.buildPayload("970436", "0123456789", 3480000, "P101 2026-12")
        assertTrue(payload.startsWith("000201010212"))
        assertTrue(payload.contains("54073480000"))
    }

    @Test
    fun buildPayload_emptyWhenMissingBankInfo() {
        assertEquals("", VietQrGenerator.buildPayload("", "0123", 100000, "test"))
    }
}
