package com.roomcare.app.core.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.roomcare.app.core.local.db.InvoiceEntity
import com.roomcare.app.core.network.OrgSettingsDto
import java.io.File
import java.io.FileOutputStream

object InvoiceShareHelper {

    fun shareInvoiceImage(
        context: Context,
        invoice: InvoiceEntity,
        settings: OrgSettingsDto?
    ) {
        val remaining = (invoice.totalAmount - invoice.paidAmount).coerceAtLeast(0)
        val bitmap = renderInvoiceSlipBitmap(invoice, settings, remaining)

        val dir = File(context.cacheDir, "shared_invoices").apply { mkdirs() }
        val file = File(dir, "hoadon_${invoice.roomCode}_${invoice.billingPeriod}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "Hóa đơn phòng ${invoice.roomCode} kỳ ${invoice.billingPeriod}. Cần thanh toán: ${formatVnd(remaining)}"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Gửi hóa đơn qua Zalo / Ứng dụng khác"))
    }

    fun buildReminderMessage(
        invoice: InvoiceEntity,
        settings: OrgSettingsDto?
    ): String {
        val remaining = (invoice.totalAmount - invoice.paidAmount).coerceAtLeast(0L)
        val orgTitle = settings?.name?.ifBlank { "NHP Trọ" } ?: "NHP Trọ"
        val bankLine = settings?.takeIf { it.bankAccountNo.isNotBlank() }?.let { s ->
            val bankName = VietnamBanks.findByBin(s.bankBin)?.shortName ?: s.bankBin
            val ownerName = s.bankAccountName.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            "Chuyển khoản: $bankName - STK ${s.bankAccountNo}$ownerName"
        }
        return buildString {
            appendLine("[$orgTitle] Thông báo tiền phòng ${invoice.roomCode} - Kỳ ${invoice.billingPeriod}")
            if (invoice.tenantName.isNotBlank()) {
                appendLine("Khách thuê: ${invoice.tenantName}")
            }
            appendLine("• Tiền phòng: ${formatVnd(invoice.rentAmount)}")
            appendLine("• Tiền điện (${invoice.electricityUsage} kWh): ${formatVnd(invoice.electricityAmount)}")
            appendLine("• Tiền nước (${invoice.waterUsage}): ${formatVnd(invoice.waterAmount)}")
            if (invoice.serviceBreakdown.isNotBlank()) {
                invoice.serviceBreakdown.lines().filter { it.isNotBlank() }.forEach { line ->
                    appendLine("• $line")
                }
            } else if (invoice.otherServiceAmount > 0) {
                appendLine("• Dịch vụ & phụ phí: ${formatVnd(invoice.otherServiceAmount)}")
            }
            appendLine("Tổng hóa đơn: ${formatVnd(invoice.totalAmount)}")
            if (invoice.paidAmount > 0) {
                appendLine("Đã thanh toán: ${formatVnd(invoice.paidAmount)}")
            }
            appendLine("Cần thanh toán: ${formatVnd(remaining)}")
            if (!bankLine.isNullOrBlank() && remaining > 0) {
                appendLine(bankLine)
                append("Nội dung CK: NHP ${invoice.roomCode} ${invoice.billingPeriod}")
            }
        }.trim()
    }

    fun shareReminderText(
        context: Context,
        invoice: InvoiceEntity,
        settings: OrgSettingsDto?
    ) {
        val text = buildReminderMessage(invoice, settings)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Gửi tin nhắn nhắc tiền phòng"))
    }

    private fun renderInvoiceSlipBitmap(
        invoice: InvoiceEntity,
        settings: OrgSettingsDto?,
        remaining: Long
    ): Bitmap {
        val width = 900
        val hasQr = invoice.qrPayload.isNotBlank() && remaining > 0
        val extraServiceLines = if (invoice.serviceBreakdown.isNotBlank()) {
            invoice.serviceBreakdown.lines().size
        } else 0
        val height = 780 + extraServiceLines * 42 + if (hasQr) 440 else 80

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#06204D") }
        canvas.drawRect(0f, 0f, width.toFloat(), 160f, headerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCEBFB")
            textSize = 28f
        }
        canvas.drawText(settings?.name?.ifBlank { "NHP Trọ" } ?: "NHP Trọ", 48f, 75f, titlePaint)
        canvas.drawText("PHIẾU BÁO TIỀN PHÒNG · KỲ ${invoice.billingPeriod}", 48f, 125f, subHeaderPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 30f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 30f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 2f
        }

        var y = 225f
        canvas.drawText("Phòng: ${invoice.roomCode}", 48f, y, Paint(labelPaint).apply {
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color.parseColor("#06204D")
        })
        if (invoice.tenantName.isNotBlank()) {
            canvas.drawText("Khách: ${invoice.tenantName}", width - 48f, y, Paint(valuePaint).apply {
                typeface = Typeface.DEFAULT
                color = Color.parseColor("#475569")
            })
        }
        y += 30f
        canvas.drawLine(48f, y, width - 48f, y, linePaint)
        y += 55f

        fun drawRow(label: String, amount: String) {
            canvas.drawText(label, 48f, y, labelPaint)
            canvas.drawText(amount, width - 48f, y, valuePaint)
            y += 50f
        }

        drawRow("Tiền phòng", formatVnd(invoice.rentAmount))
        drawRow("Tiền điện (${invoice.electricityUsage} kWh)", formatVnd(invoice.electricityAmount))
        drawRow("Tiền nước (${invoice.waterUsage})", formatVnd(invoice.waterAmount))

        if (invoice.serviceBreakdown.isNotBlank()) {
            invoice.serviceBreakdown.lines().forEach { line ->
                val parts = line.split(":")
                if (parts.size == 2) {
                    drawRow(parts[0].trim(), parts[1].trim())
                } else {
                    drawRow(line, "")
                }
            }
        } else if (invoice.otherServiceAmount > 0) {
            drawRow("Dịch vụ & phụ phí", formatVnd(invoice.otherServiceAmount))
        }

        y += 10f
        canvas.drawLine(48f, y, width - 48f, y, linePaint)
        y += 58f

        drawRow("Tổng hóa đơn", formatVnd(invoice.totalAmount))
        if (invoice.paidAmount > 0) {
            drawRow("Đã thanh toán", formatVnd(invoice.paidAmount))
        }

        val boxRect = RectF(48f, y, width - 48f, y + 96f)
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E6F1FF") }
        canvas.drawRoundRect(boxRect, 16f, 16f, boxPaint)

        canvas.drawText("CẦN THANH TOÁN", 76f, y + 60f, Paint(labelPaint).apply {
            color = Color.parseColor("#06204D")
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        canvas.drawText(formatVnd(remaining), width - 76f, y + 62f, Paint(valuePaint).apply {
            textSize = 38f
            color = Color.parseColor("#0052CC")
        })
        y += 130f

        if (hasQr) {
            val qrBmp = createQrBitmap(invoice.qrPayload, 300)
            if (qrBmp != null) {
                val qrLeft = (width - 300f) / 2f
                canvas.drawBitmap(qrBmp, qrLeft, y, null)
                qrBmp.recycle()
                y += 330f
            }
            val bankName = VietnamBanks.findByBin(settings?.bankBin.orEmpty())?.shortName ?: settings?.bankBin.orEmpty()
            val bankText = "$bankName · STK: ${settings?.bankAccountNo.orEmpty()}"
            val centerPaint = Paint(labelPaint).apply {
                textAlign = Paint.Align.CENTER
                textSize = 26f
            }
            canvas.drawText(bankText, width / 2f, y, centerPaint)
            if (!settings?.bankAccountName.isNullOrBlank()) {
                canvas.drawText(settings!!.bankAccountName, width / 2f, y + 36f, centerPaint)
            }
        }

        return bitmap
    }

    private fun createQrBitmap(payload: String, size: Int): Bitmap? {
        return try {
            val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, size, size)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
                }
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }
}
