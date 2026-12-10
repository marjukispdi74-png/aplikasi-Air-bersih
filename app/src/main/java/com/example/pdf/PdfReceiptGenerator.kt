package com.example.pdf

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.model.BillingFormatter
import com.example.data.model.BusinessConfig
import com.example.data.model.WaterBill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class SavedPdfResult(
    val uri: Uri,
    val fileName: String,
    val displayLocation: String
)

object PdfReceiptGenerator {

    suspend fun saveBillReceiptPdf(
        context: Context,
        config: BusinessConfig,
        bill: WaterBill
    ): Result<SavedPdfResult> = withContext(Dispatchers.IO) {
        runCatching {
            val document = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 portrait
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            drawReceiptPage(canvas, config, bill)
            document.finishPage(page)

            val safeReceipt = bill.receiptNumber.ifBlank { bill.id }.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val fileName = "Struk_${safeReceipt}_${bill.customerNumber}.pdf"
            val saved = writePdfToStorage(context, document, fileName)
            document.close()
            saved
        }
    }

    suspend fun saveUnpaidReportPdf(
        context: Context,
        config: BusinessConfig,
        unpaidBills: List<WaterBill>,
        filterLabel: String
    ): Result<SavedPdfResult> = withContext(Dispatchers.IO) {
        runCatching {
            val document = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val rowsPerPage = 24
            val chunks = if (unpaidBills.isEmpty()) listOf(emptyList()) else unpaidBills.chunked(rowsPerPage)
            val totalAmount = unpaidBills.sumOf { it.amount }

            chunks.forEachIndexed { pageIndex, pageRows ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = document.startPage(pageInfo)
                drawUnpaidReportPage(
                    canvas = page.canvas,
                    config = config,
                    rows = pageRows,
                    pageIndex = pageIndex,
                    totalPages = chunks.size,
                    filterLabel = filterLabel,
                    totalCount = unpaidBills.size,
                    totalAmount = totalAmount
                )
                document.finishPage(page)
            }

            val safeLabel = filterLabel.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val fileName = "Tunggakan_Air_${safeLabel}.pdf"
            val saved = writePdfToStorage(context, document, fileName)
            document.close()
            saved
        }
    }

    private fun drawReceiptPage(canvas: Canvas, config: BusinessConfig, bill: WaterBill) {
        val margin = 48f
        val contentWidth = 595f - (margin * 2)

        val bgPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, 595f, 842f, bgPaint)

        // Header banner
        val headerPaint = Paint().apply { color = Color.parseColor("#006874") }
        canvas.drawRoundRect(RectF(margin, 44f, margin + contentWidth, 148f), 16f, 16f, headerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CCF4FA")
            textSize = 13f
        }
        canvas.drawText(config.businessName.uppercase(), margin + 24f, 86f, titlePaint)
        canvas.drawText("Layanan Pembayaran Air Bersih • Alamat ${config.address}", margin + 24f, 112f, subHeaderPaint)
        canvas.drawText("Tarif Flat: ${BillingFormatter.formatRupiah(config.defaultTariff)} / bulan", margin + 24f, 132f, subHeaderPaint)

        // Status badge
        val isPaid = bill.isPaid()
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isPaid) Color.parseColor("#D1FAE5") else Color.parseColor("#FEF3C7")
        }
        val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isPaid) Color.parseColor("#065F46") else Color.parseColor("#92400E")
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val badgeRect = RectF(margin + contentWidth - 150f, 172f, margin + contentWidth, 206f)
        canvas.drawRoundRect(badgeRect, 12f, 12f, badgeBg)
        canvas.drawText(
            if (isPaid) "STATUS: LUNAS" else "BELUM LUNAS",
            badgeRect.centerX(),
            badgeRect.centerY() + 5f,
            badgeText
        )

        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F1C22")
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("BUKTI PEMBAYARAN TAGIHAN AIR", margin, 195f, sectionPaint)

        val linePaint = Paint().apply {
            color = Color.parseColor("#D0DCE0")
            strokeWidth = 1.5f
        }
        canvas.drawLine(margin, 224f, margin + contentWidth, 224f, linePaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#546A72")
            textSize = 13f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F1C22")
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val rows = listOf(
            "Nomor Struk" to bill.receiptNumber.ifBlank { "-" },
            "Tanggal Pembayaran" to BillingFormatter.formatTimestamp(bill.paidAt ?: bill.updatedAt),
            "Nomor Pelanggan" to "#${bill.customerNumber}",
            "Nama Pelanggan" to bill.customerName,
            "Alamat" to bill.customerAddress,
            "Periode Tagihan" to bill.periodLabel,
            "Metode Pembayaran" to bill.paymentMethod.ifBlank { "TUNAI" }
        )

        var y = 260f
        rows.forEach { (label, value) ->
            canvas.drawText(label, margin, y, labelPaint)
            canvas.drawText(value, margin + contentWidth, y, valuePaint)
            y += 32f
        }

        if (bill.notes.isNotBlank()) {
            canvas.drawText("Catatan", margin, y, labelPaint)
            canvas.drawText(bill.notes.take(45), margin + contentWidth, y, valuePaint)
            y += 32f
        }

        canvas.drawLine(margin, y + 8f, margin + contentWidth, y + 8f, linePaint)

        // Total highlight box
        val totalBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EEF7F9")
        }
        val totalRect = RectF(margin, y + 26f, margin + contentWidth, y + 92f)
        canvas.drawRoundRect(totalRect, 12f, 12f, totalBoxPaint)

        val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#006874")
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val totalAmountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#006874")
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("TOTAL DIBAYAR (FLAT)", margin + 20f, y + 66f, totalLabelPaint)
        canvas.drawText(
            BillingFormatter.formatRupiah(bill.amount),
            margin + contentWidth - 20f,
            y + 68f,
            totalAmountPaint
        )

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7E85")
            textSize = 11.5f
        }
        canvas.drawText(
            "Dokumen ini dicetak secara otomatis oleh sistem penagihan ${config.businessName} (${config.address}).",
            margin,
            y + 136f,
            footerPaint
        )
        canvas.drawText(
            "Simpan struk PDF ini sebagai bukti pembayaran resmi yang sah.",
            margin,
            y + 156f,
            footerPaint
        )
    }

    private fun drawUnpaidReportPage(
        canvas: Canvas,
        config: BusinessConfig,
        rows: List<WaterBill>,
        pageIndex: Int,
        totalPages: Int,
        filterLabel: String,
        totalCount: Int,
        totalAmount: Long
    ) {
        val margin = 40f
        val contentWidth = 595f - (margin * 2)

        canvas.drawColor(Color.WHITE)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#006874")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#42545B")
            textSize = 12f
        }
        canvas.drawText("${config.businessName.uppercase()} • LAPORAN BELUM LUNAS", margin, 56f, titlePaint)
        canvas.drawText(
            "Alamat: ${config.address}  |  Filter: $filterLabel  |  Halaman ${pageIndex + 1}/$totalPages",
            margin,
            76f,
            subtitlePaint
        )
        canvas.drawText(
            "Total Tunggakan: $totalCount tagihan (${BillingFormatter.formatRupiah(totalAmount)})",
            margin,
            96f,
            subtitlePaint
        )

        val headerBg = Paint().apply { color = Color.parseColor("#006874") }
        canvas.drawRect(margin, 114f, margin + contentWidth, 140f, headerBg)

        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("No.", margin + 8f, 131f, thPaint)
        canvas.drawText("Nama Pelanggan", margin + 62f, 131f, thPaint)
        canvas.drawText("Periode", margin + 270f, 131f, thPaint)
        canvas.drawText("Tagihan", margin + 400f, 131f, thPaint)
        canvas.drawText("Status", margin + 475f, 131f, thPaint)

        val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F1C22")
            textSize = 11f
        }
        val altBg = Paint().apply { color = Color.parseColor("#F5FAFC") }
        val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B45309")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        var y = 160f
        rows.forEachIndexed { idx, bill ->
            if (idx % 2 == 1) {
                canvas.drawRect(margin, y - 15f, margin + contentWidth, y + 9f, altBg)
            }
            canvas.drawText("#${bill.customerNumber}", margin + 8f, y, rowPaint)
            canvas.drawText(bill.customerName.take(28), margin + 62f, y, rowPaint)
            canvas.drawText(bill.periodLabel.take(16), margin + 270f, y, rowPaint)
            canvas.drawText(BillingFormatter.formatRupiah(bill.amount), margin + 400f, y, rowPaint)
            canvas.drawText("BELUM", margin + 475f, y, statusPaint)
            y += 26f
        }
    }

    private fun writePdfToStorage(
        context: Context,
        document: PdfDocument,
        fileName: String
    ): SavedPdfResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/BiroMarjuki")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    document.writeTo(out)
                }
                contentValues.clear()
                contentValues.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
                return SavedPdfResult(
                    uri = uri,
                    fileName = fileName,
                    displayLocation = "Download/BiroMarjuki/$fileName"
                )
            }
        }

        val docsDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.cacheDir, "pdfs")
        if (!docsDir.exists()) docsDir.mkdirs()
        val outFile = File(docsDir, fileName)
        FileOutputStream(outFile).use { out ->
            document.writeTo(out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        return SavedPdfResult(
            uri = uri,
            fileName = fileName,
            displayLocation = "Dokumen/$fileName"
        )
    }

    fun buildOpenPdfIntent(uri: Uri): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildSharePdfIntent(uri: Uri, title: String): Intent {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, "Bagikan PDF")
    }
}
