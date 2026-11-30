package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.Bill
import com.example.data.BillStatus
import com.example.data.PaperFormat
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.data.Shop
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Date

object ReceiptAndExportUtil {

    private const val CHANNEL_ID = "smart_shop_alerts"

    fun generateBillPdf(
        context: Context,
        shop: Shop,
        bill: Bill,
        format: PaperFormat = PaperFormat.A4
    ): File {
        val billsDir = File(context.cacheDir, "bills").apply { mkdirs() }
        val safeNumber = bill.billNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(billsDir, "${safeNumber}_${format.name.lowercase()}.pdf")

        val pageWidth = when (format) {
            PaperFormat.A4 -> 595
            PaperFormat.THERMAL_80MM -> 226
            PaperFormat.THERMAL_58MM -> 164
        }
        val isThermal = format != PaperFormat.A4
        val estimatedHeight = if (isThermal) {
            (290 + bill.items.size * 24).coerceAtLeast(360)
        } else {
            (520 + bill.items.size * 26).coerceAtLeast(842)
        }

        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, estimatedHeight, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val margin = if (isThermal) 10f else 36f
        val contentWidth = pageWidth - margin * 2
        var y = if (isThermal) 16f else 34f

        val bgPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), estimatedHeight.toFloat(), bgPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D5C56")
            textSize = when (format) {
                PaperFormat.A4 -> 18f
                PaperFormat.THERMAL_80MM -> 11f
                PaperFormat.THERMAL_58MM -> 9.5f
            }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = when (format) {
                PaperFormat.A4 -> 10f
                PaperFormat.THERMAL_80MM -> 7.2f
                PaperFormat.THERMAL_58MM -> 6.3f
            }
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = when (format) {
                PaperFormat.A4 -> 10.5f
                PaperFormat.THERMAL_80MM -> 7.5f
                PaperFormat.THERMAL_58MM -> 6.5f
            }
        }
        val boldPaint = Paint(bodyPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rightPaint = Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightBoldPaint = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }

        // Draw Shop Logo on A4 / 80mm
        val logoBitmap = try {
            BitmapFactory.decodeResource(context.resources, R.drawable.img_shop_logo)
        } catch (_: Exception) {
            null
        }
        if (logoBitmap != null) {
            val logoSize = if (isThermal) 28 else 46
            val left = (pageWidth - logoSize) / 2
            canvas.drawBitmap(logoBitmap, null, Rect(left, y.toInt(), left + logoSize, y.toInt() + logoSize), null)
            y += logoSize + 8f
        }

        val cx = pageWidth / 2f
        canvas.drawText(shop.shopName.ifBlank { "Smart Shop" }, cx, y, titlePaint)
        y += if (isThermal) 12f else 16f
        if (shop.branchName.isNotBlank()) {
            canvas.drawText(shop.branchName, cx, y, subPaint)
            y += if (isThermal) 10f else 13f
        }
        if (shop.address.isNotBlank()) {
            canvas.drawText(shop.address.take(if (isThermal) 34 else 72), cx, y, subPaint)
            y += if (isThermal) 10f else 13f
        }
        val contactLine = buildString {
            if (shop.phone.isNotBlank()) append("Ph: ${shop.phone}")
            if (shop.gstin.isNotBlank()) {
                if (isNotEmpty()) append("  |  ")
                append("GSTIN: ${shop.gstin}")
            }
        }
        if (contactLine.isNotBlank()) {
            canvas.drawText(contactLine, cx, y, subPaint)
            y += if (isThermal) 10f else 14f
        }

        y += 4f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += if (isThermal) 12f else 18f

        // Bill Metadata
        canvas.drawText("Bill No: ${bill.billNumber} (v${bill.version})", margin, y, boldPaint)
        canvas.drawText(formatDateTime(bill.approvedAt?.toDate() ?: bill.createdAt?.toDate() ?: Date()), pageWidth - margin, y, rightPaint)
        y += if (isThermal) 11f else 16f

        canvas.drawText("Customer: ${bill.customerName}", margin, y, bodyPaint)
        if (bill.customerMobile.isNotBlank()) {
            canvas.drawText("Mob: ${bill.customerMobile}", pageWidth - margin, y, rightPaint)
        }
        y += if (isThermal) 11f else 16f

        canvas.drawText("Staff: ${bill.staffName}", margin, y, bodyPaint)
        canvas.drawText("Status: ${BillStatus.fromRaw(bill.status).labelEn}", pageWidth - margin, y, rightBoldPaint)
        y += if (isThermal) 8f else 12f

        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += if (isThermal) 12f else 18f

        // Table Header
        val qtyX = margin + contentWidth * 0.56f
        val rateX = margin + contentWidth * 0.76f
        val amtX = pageWidth - margin
        canvas.drawText("Item", margin, y, boldPaint)
        canvas.drawText("Qty", qtyX, y, rightBoldPaint)
        canvas.drawText("Rate", rateX, y, rightBoldPaint)
        canvas.drawText("Amt", amtX, y, rightBoldPaint)
        y += 6f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += if (isThermal) 12f else 16f

        // Line Items
        val maxNameChars = when (format) {
            PaperFormat.A4 -> 34
            PaperFormat.THERMAL_80MM -> 18
            PaperFormat.THERMAL_58MM -> 14
        }
        bill.items.forEach { item ->
            canvas.drawText(item.productName.take(maxNameChars), margin, y, bodyPaint)
            canvas.drawText("${formatQty(item.quantity)} ${item.unit}", qtyX, y, rightPaint)
            canvas.drawText(if (item.priceResolved) formatInr(item.rate) else "TBD", rateX, y, rightPaint)
            canvas.drawText(if (item.priceResolved) formatInr(item.amount) else "—", amtX, y, rightPaint)
            y += if (isThermal) 13f else 18f
        }

        y += 4f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += if (isThermal) 12f else 18f

        // Totals
        canvas.drawText("Subtotal", margin, y, bodyPaint)
        canvas.drawText(formatInr(bill.subtotal), amtX, y, rightPaint)
        y += if (isThermal) 11f else 15f

        if (bill.discount > 0) {
            canvas.drawText("Discount", margin, y, bodyPaint)
            canvas.drawText("-${formatInr(bill.discount)}", amtX, y, rightPaint)
            y += if (isThermal) 11f else 15f
        }
        if (bill.taxAmount > 0) {
            canvas.drawText("Tax (${formatQty(bill.taxPercent)}%)", margin, y, bodyPaint)
            canvas.drawText(formatInr(bill.taxAmount), amtX, y, rightPaint)
            y += if (isThermal) 11f else 15f
        }

        val totalPaint = Paint(boldPaint).apply {
            color = Color.parseColor("#0D5C56")
            textSize = boldPaint.textSize + if (isThermal) 1.5f else 3f
        }
        val totalRightPaint = Paint(totalPaint).apply { textAlign = Paint.Align.RIGHT }
        y += 2f
        canvas.drawText("GRAND TOTAL", margin, y, totalPaint)
        canvas.drawText(formatInr(bill.grandTotal), amtX, y, totalRightPaint)
        y += if (isThermal) 14f else 22f

        val payMethod = PaymentMethod.fromRaw(bill.paymentMethod).labelEn
        val payStatus = PaymentStatus.fromRaw(bill.paymentStatus).labelEn
        canvas.drawText("Payment: $payStatus ($payMethod)", margin, y, bodyPaint)
        y += if (isThermal) 11f else 16f
        if (bill.paidAmount > 0 && bill.paidAmount < bill.grandTotal) {
            canvas.drawText("Paid: ${formatInr(bill.paidAmount)} | Due: ${formatInr(bill.grandTotal - bill.paidAmount)}", margin, y, bodyPaint)
            y += if (isThermal) 11f else 16f
        }

        if (bill.adminNotes.isNotBlank()) {
            canvas.drawText("Note: ${bill.adminNotes.take(55)}", margin, y, bodyPaint)
            y += if (isThermal) 12f else 18f
        }

        y += if (isThermal) 14f else 28f
        if (!isThermal) {
            canvas.drawText("Authorized Signature", pageWidth - margin, y, rightBoldPaint)
            y += 18f
        }
        canvas.drawText("Thank you for shopping with ${shop.shopName.ifBlank { "Smart Shop" }}!", cx, y, subPaint)

        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    fun printBillPdf(context: Context, shop: Shop, bill: Bill, format: PaperFormat) {
        val pdfFile = generateBillPdf(context, shop, bill, format)
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "${shop.shopName}_${bill.billNumber}"
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("${bill.billNumber}.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (destination == null) {
                    callback?.onWriteFailed("Invalid output destination")
                    return
                }
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.localizedMessage)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    fun shareBillViaWhatsApp(
        context: Context,
        shop: Shop,
        bill: Bill,
        format: PaperFormat = PaperFormat.A4,
        customMessage: String? = null
    ) {
        val pdfFile = generateBillPdf(context, shop, bill, format)
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val message = customMessage?.takeIf { it.isNotBlank() } ?: buildString {
            append("Thank you for shopping with ${shop.shopName.ifBlank { "Smart Shop" }}!\n")
            append("Bill No: ${bill.billNumber}\n")
            append("Your bill amount is ${formatInr(bill.grandTotal)}.\n")
            append("Please find your bill attached.")
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val pm = context.packageManager
        val whatsAppPkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: Exception) {
                false
            }
        }

        if (whatsAppPkg != null) {
            shareIntent.setPackage(whatsAppPkg)
            val cleanPhone = bill.customerMobile.filter { it.isDigit() }
            if (cleanPhone.length == 10) {
                shareIntent.putExtra("jid", "91$cleanPhone@s.whatsapp.net")
            }
            context.startActivity(shareIntent)
        } else {
            context.startActivity(Intent.createChooser(shareIntent, "Share Bill PDF"))
        }
    }

    fun openWhatsAppChat(context: Context, phone: String, message: String) {
        val digits = phone.filter { it.isDigit() }
        val normalized = if (digits.length == 10) "91$digits" else digits
        val encoded = URLEncoder.encode(message, "UTF-8")
        val uri = Uri.parse("https://wa.me/$normalized?text=$encoded")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun sharePdfFile(context: Context, file: File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun exportSalesReportCsv(context: Context, shop: Shop, bills: List<Bill>): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "smart_shop_sales_report.csv")
        val csv = buildString {
            append("\uFEFF") // UTF-8 BOM for Excel Hindi/₹ compatibility
            appendLine("Bill Number,Version,Date,Customer,Mobile,Staff,Items Count,Subtotal,Discount,Tax,Grand Total,Paid Amount,Payment Method,Payment Status,Bill Status")
            bills.forEach { b ->
                val dateStr = formatDateTime(b.createdAt?.toDate()).replace(",", " ")
                val cust = b.customerName.replace(",", " ")
                val staff = b.staffName.replace(",", " ")
                appendLine(
                    "${b.billNumber},v${b.version},$dateStr,$cust,${b.customerMobile},$staff,${b.items.size},${b.subtotal},${b.discount},${b.taxAmount},${b.grandTotal},${b.paidAmount},${b.paymentMethod},${b.paymentStatus},${b.status}"
                )
            }
        }
        file.writeText(csv, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${shop.shopName} Sales Report (Excel/CSV)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export Sales Report (Excel CSV)"))
        return file
    }

    fun exportSalesReportPdf(context: Context, shop: Shop, bills: List<Bill>): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "smart_shop_sales_report.pdf")
        val pdf = PdfDocument()
        val pageHeight = (240 + bills.size * 22).coerceAtLeast(842)
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, pageHeight, 1).create())
        val canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D5C56")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 10f
        }
        val boldPaint = Paint(bodyPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        var y = 42f
        canvas.drawText("${shop.shopName} — Sales & Billing Report", 36f, y, titlePaint)
        y += 20f
        canvas.drawText("Generated: ${formatDateTime(Date())}  |  Total Bills: ${bills.size}", 36f, y, bodyPaint)
        y += 18f
        val approved = bills.filter { BillStatus.fromRaw(it.status) == BillStatus.APPROVED }
        val revenue = approved.sumOf { it.grandTotal }
        val discount = approved.sumOf { it.discount }
        canvas.drawText("Approved Revenue: ${formatInr(revenue)}  |  Total Discounts: ${formatInr(discount)}", 36f, y, boldPaint)
        y += 24f

        canvas.drawText("Bill No", 36f, y, boldPaint)
        canvas.drawText("Customer", 125f, y, boldPaint)
        canvas.drawText("Staff", 265f, y, boldPaint)
        canvas.drawText("Status", 385f, y, boldPaint)
        canvas.drawText("Total", 495f, y, boldPaint)
        y += 16f

        bills.forEach { b ->
            canvas.drawText(b.billNumber, 36f, y, bodyPaint)
            canvas.drawText(b.customerName.take(20), 125f, y, bodyPaint)
            canvas.drawText(b.staffName.take(18), 265f, y, bodyPaint)
            canvas.drawText(BillStatus.fromRaw(b.status).labelEn.take(14), 385f, y, bodyPaint)
            canvas.drawText(formatInr(b.grandTotal), 495f, y, bodyPaint)
            y += 18f
        }

        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        sharePdfFile(context, file, "Share Sales Report PDF")
        return file
    }

    fun postLocalNotification(context: Context, title: String, message: String, notificationId: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Smart Shop Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }
}
