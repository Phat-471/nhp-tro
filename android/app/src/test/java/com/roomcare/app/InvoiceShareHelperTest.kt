package com.roomcare.app

import com.roomcare.app.core.local.db.InvoiceEntity
import com.roomcare.app.core.network.OrgSettingsDto
import com.roomcare.app.core.ui.InvoiceShareHelper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InvoiceShareHelperTest {
    @Test
    fun buildReminderMessage_includesBreakdownAndBankWhenUnpaid() {
        val invoice = InvoiceEntity(
            id = "inv-1",
            organizationId = "org-1",
            roomId = "room-1",
            roomCode = "101",
            tenantName = "Nguyen Van A",
            billingPeriod = "2026-12",
            rentAmount = 3_000_000L,
            electricityUsage = 50,
            electricityAmount = 175_000L,
            waterUsage = 5,
            waterAmount = 100_000L,
            otherServiceAmount = 50_000L,
            serviceBreakdown = "Wifi: 50.000đ",
            totalAmount = 3_325_000L,
            paidAmount = 325_000L,
            status = "partial",
            qrPayload = "payload"
        )
        val settings = OrgSettingsDto(
            organizationId = "org-1",
            name = "Tro NHP",
            billingDay = 5,
            electricityUnitPrice = 3500,
            waterBillingMode = "meter",
            waterUnitPrice = 20000,
            bankBin = "970407",
            bankAccountNo = "9974194305",
            bankAccountName = "NONG HOANG PHAT"
        )

        val msg = InvoiceShareHelper.buildReminderMessage(invoice, settings)
        assertTrue(msg.contains("[Tro NHP] Thông báo tiền phòng 101 - Kỳ 2026-12"))
        assertTrue(msg.contains("Khách thuê: Nguyen Van A"))
        assertTrue(msg.contains("9974194305"))
        assertTrue(msg.contains("Nội dung CK: NHP 101 2026-12"))
    }

    @Test
    fun buildReminderMessage_omitsTransferInstructionWhenPaid() {
        val invoice = InvoiceEntity(
            id = "inv-2",
            organizationId = "org-1",
            roomId = "room-2",
            roomCode = "102",
            billingPeriod = "2026-12",
            totalAmount = 2_000_000L,
            paidAmount = 2_000_000L,
            status = "paid",
            qrPayload = ""
        )
        val settings = OrgSettingsDto(
            organizationId = "org-1",
            name = "Tro NHP",
            billingDay = 5,
            electricityUnitPrice = 3500,
            waterBillingMode = "meter",
            waterUnitPrice = 20000,
            bankBin = "970407",
            bankAccountNo = "9974194305",
            bankAccountName = "NONG HOANG PHAT"
        )

        val msg = InvoiceShareHelper.buildReminderMessage(invoice, settings)
        assertFalse(msg.contains("Nội dung CK:"))
    }
}
