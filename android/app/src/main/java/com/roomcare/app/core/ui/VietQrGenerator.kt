package com.roomcare.app.core.ui

object VietQrGenerator {
    fun buildPayload(
        bankBin: String,
        accountNo: String,
        amountVnd: Long,
        purpose: String
    ): String {
        val cleanBin = bankBin.trim()
        val cleanAcc = accountNo.trim()
        if (cleanBin.isEmpty() || cleanAcc.isEmpty() || amountVnd <= 0) {
            return ""
        }

        val merchantInfo = tlv("00", "A000000727") +
            tlv("01", tlv("00", cleanBin) + tlv("01", cleanAcc)) +
            tlv("02", "QRIBFTTA")

        val cleanPurpose = purpose.trim().take(50)
        val additionalData = if (cleanPurpose.isNotEmpty()) {
            tlv("62", tlv("08", cleanPurpose))
        } else {
            ""
        }

        val withoutCrc = tlv("00", "01") +
            tlv("01", "12") +
            tlv("38", merchantInfo) +
            tlv("53", "704") +
            tlv("54", amountVnd.toString()) +
            tlv("58", "VN") +
            additionalData +
            "6304"

        val crc = crc16Ccitt(withoutCrc.toByteArray(Charsets.UTF_8))
        return withoutCrc + "%04X".format(crc)
    }

    private fun tlv(tag: String, value: String): String {
        return "%s%02d%s".format(tag, value.length, value)
    }

    private fun crc16Ccitt(data: ByteArray): Int {
        var crc = 0xFFFF
        for (b in data) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) {
                    (crc shl 1) xor 0x1021
                } else {
                    crc shl 1
                }
                crc = crc and 0xFFFF
            }
        }
        return crc
    }
}
