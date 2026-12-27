package com.abiramipaperstores.inventory.reports

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.abiramipaperstores.inventory.models.PaperItem
import com.abiramipaperstores.inventory.models.StockLocation
import com.abiramipaperstores.inventory.models.StockTransaction
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportExportHelper {

    private val dateTimeFormatter = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault())
    private val dateFormatter = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())

    private fun sanitizeFilename(name: String): String {
        return name.replace(Regex("[/\\\\:*?\"<>|]+"), "_")
            .replace(Regex("\\s+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "report" }
    }

    fun generateStockCsv(context: Context, items: List<PaperItem>, filterTitle: String): File {
        val dateStr = dateFormatter.format(Date())
        val file = File(context.cacheDir, "APS_STOCK_INVENTORY_${sanitizeFilename(filterTitle)}_$dateStr.csv")
        val writer = file.bufferedWriter()

        writer.write("ABIRAMI PAPER STORES - Detailed Inventory Report ($filterTitle)\n")
        writer.write("Generated Date & Time: ${dateTimeFormatter.format(Date())}\n")
        writer.write("Total Records Count: ${items.size}\n\n")
        writer.write("Item ID,Item Code,Paper Name,Category,Brand,GSM,Size,Unit Symbol,Shop Stock,Godown Stock,Total Stock,Min Reorder Stock,Stock Status,Active Status,Created Date & Time,Updated Date & Time\n")

        for (item in items) {
            val status = item.stockStatus.displayName
            val createdStr = dateTimeFormatter.format(Date(item.createdAt))
            val updatedStr = dateTimeFormatter.format(Date(item.updatedAt))

            writer.write(
                "\"${item.id}\",\"${escapeCsv(item.code)}\",\"${escapeCsv(item.name)}\",\"${escapeCsv(item.categoryName)}\",\"${escapeCsv(item.brandName)}\",${item.gsm},\"${escapeCsv(item.size)}\",\"${escapeCsv(item.unitSymbol)}\",${item.shopStock},${item.godownStock},${item.totalStock},${item.minimumStock},\"$status\",\"${if (item.isActive) "ACTIVE" else "DEACTIVATED"}\",\"$createdStr\",\"$updatedStr\"\n",
            )
        }

        writer.close()
        return file
    }

    fun generateTransactionCsv(context: Context, txns: List<StockTransaction>, reportTitle: String, dateRangeStr: String): File {
        val dateStr = dateFormatter.format(Date())
        val file = File(context.cacheDir, "APS_STOCK_LEDGER_${sanitizeFilename(reportTitle)}_$dateStr.csv")
        val writer = file.bufferedWriter()

        writer.write("ABIRAMI PAPER STORES - Detailed Stock Ledger ($reportTitle)\n")
        writer.write("Date Range Filter: $dateRangeStr\n")
        writer.write("Generated Date & Time: ${dateTimeFormatter.format(Date())}\n")
        writer.write("Total Transaction Records: ${txns.size}\n\n")
        writer.write("Date & Time,Transaction ID,Txn Code,Client Request ID,Reference ID,Item Code,Item Name,Txn Type,Sale Type,Location,Source Location,Destination Location,Quantity,Shop Stock Before,Shop Stock After,Godown Stock Before,Godown Stock After,Status,Reversal Status,Reversal Ref ID,Remarks / Reason / Notes\n")

        for (t in txns) {
            val dateAndStr = dateTimeFormatter.format(Date(t.timestamp))
            val locStr = t.location?.name ?: "-"
            val srcLocStr = t.sourceLocation?.name ?: "-"
            val destLocStr = t.destinationLocation?.name ?: "-"
            val saleTypeStr = t.saleType?.displayName ?: "-"
            val statusStr = if (t.isReversed) "REVERSED" else "COMPLETED"
            val revTxnIdStr = t.reversedTransactionId?.toString() ?: "-"

            writer.write(
                "\"$dateAndStr\",\"${t.id}\",\"${escapeCsv(t.transactionCode)}\",\"${escapeCsv(t.clientRequestId)}\",\"${escapeCsv(t.referenceId.orEmpty())}\",\"${escapeCsv(t.itemCode)}\",\"${escapeCsv(t.itemName)}\",\"${t.transactionType.displayName}\",\"$saleTypeStr\",\"$locStr\",\"$srcLocStr\",\"$destLocStr\",${t.quantity},${t.shopStockBefore},${t.shopStockAfter},${t.godownStockBefore},${t.godownStockAfter},\"$statusStr\",\"${if (t.isReversed) "YES" else "NO"}\",\"$revTxnIdStr\",\"${escapeCsv(t.remarks)}\"\n"
            )
        }

        writer.close()
        return file
    }

    fun generateStockPdf(context: Context, items: List<PaperItem>, filterTitle: String): File {
        val document = PdfDocument()
        val pageWidth = 842 // A4 Landscape
        val pageHeight = 595
        val itemsPerPage = 18

        val totalPages = ((items.size + itemsPerPage - 1) / itemsPerPage)
        val actualPages = if (totalPages == 0) 1 else totalPages

        val titlePaint = Paint().apply { color = Color.rgb(15, 23, 42); textSize = 16f; isFakeBoldText = true }
        val subTitlePaint = Paint().apply { color = Color.rgb(30, 58, 138); textSize = 11f; isFakeBoldText = true }
        val headerBgPaint = Paint().apply { color = Color.rgb(241, 245, 249) }
        val headerTextPaint = Paint().apply { color = Color.rgb(15, 23, 42); textSize = 9f; isFakeBoldText = true }
        val textPaint = Paint().apply { color = Color.rgb(30, 41, 59); textSize = 8.5f }
        val linePaint = Paint().apply { color = Color.rgb(226, 232, 240); strokeWidth = 1f }

        for (p in 0 until actualPages) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, p + 1).create()
            val page = document.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            var y = 35f

            // Document Header Banner
            canvas.drawText("ABIRAMI PAPER STORES", 30f, y, titlePaint)
            canvas.drawText("Detailed Stock Inventory Report ($filterTitle)", 300f, y, subTitlePaint)
            y += 18f

            val genTimeStr = dateTimeFormatter.format(Date())
            canvas.drawText("Generated: $genTimeStr | Total Records: ${items.size}", 30f, y, textPaint)
            y += 15f
            canvas.drawLine(30f, y, 812f, y, linePaint)
            y += 12f

            // Table Column Headers Header
            canvas.drawRect(30f, y, 812f, y + 22f, headerBgPaint)
            val headerY = y + 15f
            canvas.drawText("Code", 35f, headerY, headerTextPaint)
            canvas.drawText("Paper Item Name", 110f, headerY, headerTextPaint)
            canvas.drawText("Category", 290f, headerY, headerTextPaint)
            canvas.drawText("Brand", 390f, headerY, headerTextPaint)
            canvas.drawText("GSM / Size", 480f, headerY, headerTextPaint)
            canvas.drawText("Shop", 580f, headerY, headerTextPaint)
            canvas.drawText("Godown", 640f, headerY, headerTextPaint)
            canvas.drawText("Total", 700f, headerY, headerTextPaint)
            canvas.drawText("Status", 755f, headerY, headerTextPaint)
            y += 26f

            // Draw Item Rows
            val pageItems = items.asSequence().drop(p * itemsPerPage).take(itemsPerPage).toList()
            for (item in pageItems) {
                canvas.drawText(item.code.take(14), 35f, y + 12f, textPaint)
                canvas.drawText(item.name.take(30), 110f, y + 12f, textPaint)
                canvas.drawText(item.categoryName.take(16), 290f, y + 12f, textPaint)
                canvas.drawText(item.brandName.ifBlank { "Generic" }.take(14), 390f, y + 12f, textPaint)
                canvas.drawText("${item.gsm}G | ${item.size.take(12)}", 480f, y + 12f, textPaint)
                canvas.drawText("${item.shopStock} ${item.unitSymbol}", 580f, y + 12f, textPaint)
                canvas.drawText("${item.godownStock} ${item.unitSymbol}", 640f, y + 12f, textPaint)
                canvas.drawText("${item.totalStock} ${item.unitSymbol}", 700f, y + 12f, textPaint)
                canvas.drawText(item.stockStatus.displayName, 755f, y + 12f, textPaint)

                y += 22f
                canvas.drawLine(30f, y, 812f, y, linePaint)
            }

            // Summary Totals Row on Last Page
            if (p == actualPages - 1) {
                y += 10f
                canvas.drawRect(30f, y, 812f, y + 20f, headerBgPaint)
                val totalShop = items.sumOf { it.shopStock }
                val totalGodown = items.sumOf { it.godownStock }
                val grandTotal = totalShop + totalGodown

                canvas.drawText("GRAND TOTALS:", 35f, y + 14f, headerTextPaint)
                canvas.drawText("Shop: $totalShop units", 580f, y + 14f, headerTextPaint)
                canvas.drawText("Godown: $totalGodown units", 640f, y + 14f, headerTextPaint)
                canvas.drawText("Total: $grandTotal units", 700f, y + 14f, headerTextPaint)
            }

            // Page Footer
            val footerStr = "ABIRAMI PAPER STORES • Page ${p + 1} of $actualPages"
            canvas.drawText(footerStr, 360f, 575f, textPaint)

            document.finishPage(page)
        }

        val dateStr = dateFormatter.format(Date())
        val file = File(context.cacheDir, "APS_STOCK_INVENTORY_${sanitizeFilename(filterTitle)}_$dateStr.pdf")
        val os = FileOutputStream(file)
        document.writeTo(os)
        document.close()
        os.close()

        return file
    }

    fun generateTransactionPdf(
        context: Context,
        txns: List<StockTransaction>,
        reportTitle: String,
        dateRangeStr: String
    ): File {
        val document = PdfDocument()
        val pageWidth = 842 // A4 Landscape
        val pageHeight = 595
        val txnsPerPage = 12 // Allows room for two-line remarks/locations

        val totalPages = (txns.size + txnsPerPage - 1) / txnsPerPage
        val actualPages = if (totalPages == 0) 1 else totalPages

        val titlePaint = Paint().apply { color = Color.rgb(15, 23, 42); textSize = 16f; isFakeBoldText = true }
        val subTitlePaint = Paint().apply { color = Color.rgb(30, 58, 138); textSize = 11f; isFakeBoldText = true }
        val headerBgPaint = Paint().apply { color = Color.rgb(241, 245, 249) }
        val headerTextPaint = Paint().apply { color = Color.rgb(15, 23, 42); textSize = 8.5f; isFakeBoldText = true }
        val textPaint = Paint().apply { color = Color.rgb(30, 41, 59); textSize = 8f }
        val remarkTextPaint = Paint().apply { color = Color.rgb(71, 85, 105); textSize = 7.5f }
        val linePaint = Paint().apply { color = Color.rgb(226, 232, 240); strokeWidth = 1f }

        for (p in 0 until actualPages) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, p + 1).create()
            val page = document.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            var y = 35f

            // Document Header Banner
            canvas.drawText("ABIRAMI PAPER STORES", 30f, y, titlePaint)
            canvas.drawText("Detailed Stock Ledger Report ($reportTitle)", 300f, y, subTitlePaint)
            y += 18f

            val genTimeStr = dateTimeFormatter.format(Date())
            canvas.drawText("Date Range: $dateRangeStr | Generated: $genTimeStr | Total Transactions: ${txns.size}", 30f, y, textPaint)
            y += 15f
            canvas.drawLine(30f, y, 812f, y, linePaint)
            y += 12f

            // Table Column Headers (Date & Time is FIRST column at x = 35f)
            canvas.drawRect(30f, y, 812f, y + 22f, headerBgPaint)
            val headerY = y + 15f
            canvas.drawText("Date & Time", 35f, headerY, headerTextPaint)
            canvas.drawText("Txn Code / Ref", 145f, headerY, headerTextPaint)
            canvas.drawText("Paper Item (Code / Name)", 245f, headerY, headerTextPaint)
            canvas.drawText("Type / Sale Type", 410f, headerY, headerTextPaint)
            canvas.drawText("Location", 515f, headerY, headerTextPaint)
            canvas.drawText("Qty", 585f, headerY, headerTextPaint)
            canvas.drawText("Stock Before➔After", 625f, headerY, headerTextPaint)
            canvas.drawText("Status / Remarks / Reason", 715f, headerY, headerTextPaint)
            y += 26f

            // Draw Transaction Rows
            val pageTxns = txns.drop(p * txnsPerPage).take(txnsPerPage)
            for (t in pageTxns) {
                val dateStr = dateTimeFormatter.format(Date(t.timestamp))
                val locStr = t.location?.name ?: "${t.sourceLocation?.name ?: ""}➔${t.destinationLocation?.name ?: ""}"
                val stockBefore = if (t.location == StockLocation.SHOP) t.shopStockBefore else t.godownStockBefore
                val stockAfter = if (t.location == StockLocation.SHOP) t.shopStockAfter else t.godownStockAfter
                val statusStr = if (t.isReversed) "REVERSED" else "COMPLETED"

                canvas.drawText(dateStr, 35f, y + 10f, textPaint)
                canvas.drawText(t.transactionCode.take(14), 145f, y + 10f, textPaint)
                canvas.drawText("${t.itemCode} - ${t.itemName}".take(22), 245f, y + 10f, textPaint)
                canvas.drawText("${t.transactionType.displayName}".take(15), 410f, y + 10f, textPaint)
                canvas.drawText(locStr.take(10), 515f, y + 10f, textPaint)
                canvas.drawText(t.quantity.toString(), 585f, y + 10f, textPaint)
                canvas.drawText("$stockBefore➔$stockAfter", 625f, y + 10f, textPaint)
                canvas.drawText("[$statusStr]", 715f, y + 10f, textPaint)

                // Sub-row for Remarks / Reason / Reference starting at x = 35f with ample non-overlapping width
                val remarkText = "Remark: ${t.remarks.ifBlank { "N/A" }}" + if (!t.referenceId.isNullOrBlank()) " | Ref: ${t.referenceId}" else ""
                canvas.drawText(remarkText.take(110), 35f, y + 22f, remarkTextPaint)

                y += 32f
                canvas.drawLine(30f, y, 812f, y, linePaint)
            }

            // Summary Totals Row on Last Page
            if (p == actualPages - 1) {
                y += 8f
                canvas.drawRect(30f, y, 812f, y + 20f, headerBgPaint)
                val totalQty = txns.filter { !it.isReversed }.sumOf { it.quantity }

                canvas.drawText("TOTAL TRANSACTION QUANTITY MOVED:", 35f, y + 14f, headerTextPaint)
                canvas.drawText("Sum Quantity: $totalQty units", 550f, y + 14f, headerTextPaint)
            }

            // Page Footer
            val footerStr = "ABIRAMI PAPER STORES • Page ${p + 1} of $actualPages"
            canvas.drawText(footerStr, 360f, 575f, textPaint)

            document.finishPage(page)
        }

        val dateStr = dateFormatter.format(Date())
        val file = File(context.cacheDir, "APS_STOCK_LEDGER_${sanitizeFilename(reportTitle)}_$dateStr.pdf")
        val os = FileOutputStream(file)
        document.writeTo(os)
        document.close()
        os.close()

        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String) {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(intent, "Share Report")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (ex: Exception) {
            // Log or show error toast if needed
        }
    }

    private fun escapeCsv(value: String): String {
        return value.replace("\"", "\"\"").replace("\n", " ").trim()
    }
}
