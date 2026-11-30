package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.Bill
import com.example.data.BillStatus
import com.example.data.BillVersion
import com.example.data.HistoryDateFilter
import com.example.data.PaperFormat
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.data.Shop
import com.example.ui.components.BillStatusBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PaymentStatusBadge
import com.example.ui.theme.SmartShopMono
import com.example.ui.theme.WhatsAppGreen
import com.example.util.LocalAppLanguage
import com.example.util.ReceiptAndExportUtil
import com.example.util.formatDateTime
import com.example.util.formatInr
import com.example.util.formatQty
import com.example.util.formatShortDate
import com.example.util.tr
import kotlinx.coroutines.flow.Flow
import java.util.Calendar

@Composable
fun BillingHistoryScreen(
    bills: List<Bill>,
    onSelectBill: (Bill) -> Unit
) {
    val lang = LocalAppLanguage.current
    var dateFilter by remember { mutableStateOf(HistoryDateFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredBills = remember(bills, dateFilter, searchQuery) {
        val now = Calendar.getInstance()
        val q = searchQuery.trim().lowercase()
        bills.filter { b ->
            val matchText = q.isBlank() ||
                b.billNumber.lowercase().contains(q) ||
                b.customerName.lowercase().contains(q) ||
                b.customerMobile.contains(q) ||
                b.staffName.lowercase().contains(q)
            if (!matchText) return@filter false

            val billDate = b.createdAt?.toDate() ?: return@filter dateFilter == HistoryDateFilter.ALL
            val cal = Calendar.getInstance().apply { time = billDate }
            val diffDays = ((now.timeInMillis - cal.timeInMillis) / (1000L * 60 * 60 * 24)).toInt()
            when (dateFilter) {
                HistoryDateFilter.ALL -> true
                HistoryDateFilter.TODAY ->
                    cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                        cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
                HistoryDateFilter.YESTERDAY -> diffDays == 1
                HistoryDateFilter.LAST_7_DAYS -> diffDays in 0..7
                HistoryDateFilter.LAST_30_DAYS -> diffDays in 0..30
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text(tr(lang, "Search Bill ID, Customer, or Staff...", "बिल नंबर, ग्राहक या स्टाफ खोजें...")) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_input")
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(HistoryDateFilter.entries) { f ->
                    FilterChip(
                        selected = dateFilter == f,
                        onClick = { dateFilter = f },
                        label = { Text(tr(lang, f.labelEn, f.labelHi)) }
                    )
                }
            }
        }

        if (filteredBills.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.ReceiptLong,
                    title = tr(lang, "No matching bills", "कोई बिल नहीं मिला"),
                    description = tr(lang, "Try another date filter or search term.", "कृपया दूसरा फ़िल्टर या नाम चुनें।")
                )
            }
        } else {
            items(filteredBills, key = { it.id }) { bill ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectBill(bill) }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${bill.billNumber} • v${bill.version}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = SmartShopMono),
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PaymentStatusBadge(bill.paymentStatus)
                                BillStatusBadge(bill.status)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bill.customerName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${bill.staffName} • ${bill.items.size} items • ${formatShortDate(bill.createdAt?.toDate())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatInr(bill.grandTotal),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = SmartShopMono),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
fun ProfessionalReceiptDialog(
    shop: Shop,
    bill: Bill,
    isAdmin: Boolean,
    versionsFlow: Flow<List<BillVersion>>,
    onDismiss: () -> Unit,
    onUpdatePayment: (PaymentMethod, PaymentStatus, Double) -> Unit,
    onRequestReviseBill: (() -> Unit)? = null,
    onFeedback: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val versions by versionsFlow.collectAsState(initial = emptyList())

    var paperFormat by remember { mutableStateOf(PaperFormat.A4) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showVersionsDialog by remember { mutableStateOf(false) }
    var showWhatsAppDialog by remember { mutableStateOf(false) }

    val isApproved = BillStatus.fromRaw(bill.status) == BillStatus.APPROVED

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 16.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr(lang, "Invoice & Print Preview", "बिल प्रीव्यू और प्रिंट"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row {
                        if (versions.isNotEmpty()) {
                            IconButton(onClick = { showVersionsDialog = true }) {
                                Icon(Icons.Default.History, contentDescription = "Version History")
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                }

                // Paper size selector (A4, 80mm Thermal, 58mm Thermal)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 6.dp)
                ) {
                    items(PaperFormat.entries) { fmt ->
                        FilterChip(
                            selected = paperFormat == fmt,
                            onClick = { paperFormat = fmt },
                            label = { Text(tr(lang, fmt.labelEn, fmt.labelHi)) }
                        )
                    }
                }

                // Receipt Paper Sheet
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_shop_logo),
                            contentDescription = "Shop Logo",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = shop.shopName.ifBlank { "Smart Shop" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0D5C56),
                            textAlign = TextAlign.Center
                        )
                        if (shop.branchName.isNotBlank()) {
                            Text(shop.branchName, style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569))
                        }
                        if (shop.address.isNotBlank()) {
                            Text(shop.address, style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569), textAlign = TextAlign.Center)
                        }
                        if (shop.phone.isNotBlank() || shop.gstin.isNotBlank()) {
                            Text(
                                text = listOfNotNull(
                                    shop.phone.takeIf { it.isNotBlank() }?.let { "Ph: $it" },
                                    shop.gstin.takeIf { it.isNotBlank() }?.let { "GSTIN: $it" }
                                ).joinToString("  |  "),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF334155)
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = Color(0xFFCBD5E1))

                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Text("${bill.billNumber} (v${bill.version})", style = MaterialTheme.typography.labelLarge.copy(fontFamily = SmartShopMono), fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                            BillStatusBadge(bill.status)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Text("${tr(lang, "Customer", "ग्राहक")}: ${bill.customerName}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF0F172A))
                            Text(formatDateTime((bill.approvedAt ?: bill.createdAt)?.toDate()), style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569))
                        }
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Text("${tr(lang, "Staff", "स्टाफ")}: ${bill.staffName}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
                            if (bill.customerMobile.isNotBlank()) {
                                Text("Mob: ${bill.customerMobile}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569))
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = Color(0xFFCBD5E1))

                        // Table Header
                        Row(Modifier.fillMaxWidth()) {
                            Text("Item", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.weight(2f))
                            Text("Qty", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                            Text("Rate", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                            Text("Amt", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.weight(1.1f), textAlign = TextAlign.End)
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = Color(0xFFE2E8F0))

                        bill.items.forEach { item ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Text(item.productName, style = MaterialTheme.typography.bodySmall, color = Color(0xFF0F172A), modifier = Modifier.weight(2f))
                                Text("${formatQty(item.quantity)} ${item.unit}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155), modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                                Text(if (item.priceResolved) formatInr(item.rate) else "TBD", style = MaterialTheme.typography.bodySmall.copy(fontFamily = SmartShopMono), color = Color(0xFF334155), modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                                Text(if (item.priceResolved) formatInr(item.amount) else "—", style = MaterialTheme.typography.bodySmall.copy(fontFamily = SmartShopMono), fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A), modifier = Modifier.weight(1.1f), textAlign = TextAlign.End)
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color(0xFFCBD5E1))

                        ReceiptSummaryRow("Subtotal", formatInr(bill.subtotal))
                        if (bill.discount > 0) ReceiptSummaryRow("Discount", "-${formatInr(bill.discount)}")
                        if (bill.taxAmount > 0) ReceiptSummaryRow("Tax (${formatQty(bill.taxPercent)}%)", formatInr(bill.taxAmount))
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Text("GRAND TOTAL", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0D5C56))
                            Text(formatInr(bill.grandTotal), style = MaterialTheme.typography.titleLarge.copy(fontFamily = SmartShopMono), fontWeight = FontWeight.ExtraBold, color = Color(0xFF0D5C56))
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text(
                                text = "Payment: ${PaymentMethod.fromRaw(bill.paymentMethod).labelEn}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF334155)
                            )
                            PaymentStatusBadge(bill.paymentStatus)
                        }
                        if (bill.paidAmount > 0 && bill.paidAmount < bill.grandTotal) {
                            ReceiptSummaryRow("Paid / Due", "${formatInr(bill.paidAmount)} / ${formatInr(bill.grandTotal - bill.paidAmount)}")
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth(), Arrangement.End) {
                            Text("Authorized Signature", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Action Buttons Row 1: Payment + Revise (Admin)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showPaymentDialog = true },
                        modifier = Modifier.weight(1f).testTag("receipt_payment_btn")
                    ) {
                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr(lang, "Payment", "पेमेंट"))
                    }
                    if (isAdmin && onRequestReviseBill != null) {
                        OutlinedButton(
                            onClick = onRequestReviseBill,
                            modifier = Modifier.weight(1f).testTag("receipt_revise_btn")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr(lang, "Revise (v${bill.version + 1})", "संशोधन (v${bill.version + 1})"))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Action Buttons Row 2: Print, Download PDF, WhatsApp Share (enabled once approved)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            ReceiptAndExportUtil.printBillPdf(context, shop, bill, paperFormat)
                        },
                        enabled = isApproved,
                        modifier = Modifier.weight(1f).testTag("receipt_print_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr(lang, "Print", "प्रिंट"))
                    }
                    OutlinedButton(
                        onClick = {
                            val file = ReceiptAndExportUtil.generateBillPdf(context, shop, bill, paperFormat)
                            ReceiptAndExportUtil.sharePdfFile(context, file, "Save / Share ${bill.billNumber} PDF")
                            onFeedback("PDF generated: ${file.name}")
                        },
                        enabled = isApproved,
                        modifier = Modifier.weight(1f).testTag("receipt_pdf_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PDF")
                    }
                    Button(
                        onClick = { showWhatsAppDialog = true },
                        enabled = isApproved,
                        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                        modifier = Modifier.weight(1.2f).testTag("receipt_whatsapp_btn")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("WhatsApp")
                    }
                }
            }
        }
    }

    if (showWhatsAppDialog) {
        var customMsg by remember {
            mutableStateOf(
                "Thank you for shopping with ${shop.shopName}!\nYour bill (${bill.billNumber}) amount is ${formatInr(bill.grandTotal)}.\nPlease find your bill attached."
            )
        }
        AlertDialog(
            onDismissRequest = { showWhatsAppDialog = false },
            title = { Text(tr(lang, "Share Bill on WhatsApp", "WhatsApp पर बिल शेयर करें")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (bill.customerMobile.isNotBlank()) {
                        Text("${tr(lang, "Customer Mobile", "ग्राहक नंबर")}: ${bill.customerMobile}", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedTextField(
                        value = customMsg,
                        onValueChange = { customMsg = it },
                        label = { Text(tr(lang, "Message", "संदेश")) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWhatsAppDialog = false
                        ReceiptAndExportUtil.shareBillViaWhatsApp(context, shop, bill, paperFormat, customMsg)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
                ) {
                    Text(tr(lang, "Send PDF on WhatsApp", "PDF भेजें"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showWhatsAppDialog = false }) { Text(tr(lang, "Cancel", "बंद करें")) }
            }
        )
    }

    if (showPaymentDialog) {
        var method by remember { mutableStateOf(PaymentMethod.fromRaw(bill.paymentMethod)) }
        var status by remember { mutableStateOf(PaymentStatus.fromRaw(bill.paymentStatus)) }
        var paidStr by remember { mutableStateOf(if (bill.paidAmount > 0) bill.paidAmount.toString() else bill.grandTotal.toString()) }

        AlertDialog(
            onDismissRequest = { showPaymentDialog = false },
            title = { Text(tr(lang, "Update Payment", "भुगतान अपडेट करें")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(PaymentMethod.entries) { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(tr(lang, m.labelEn, m.labelHi)) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentStatus.entries.forEach { s ->
                            FilterChip(selected = status == s, onClick = { status = s }, label = { Text(tr(lang, s.labelEn, s.labelHi)) })
                        }
                    }
                    if (status == PaymentStatus.PARTIAL) {
                        OutlinedTextField(
                            value = paidStr,
                            onValueChange = { paidStr = it },
                            label = { Text(tr(lang, "Amount Received (₹)", "प्राप्त राशि (₹)")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdatePayment(method, status, paidStr.toDoubleOrNull() ?: 0.0)
                    showPaymentDialog = false
                }) {
                    Text(tr(lang, "Save Payment", "सेव करें"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPaymentDialog = false }) { Text(tr(lang, "Cancel", "रद्द करें")) }
            }
        )
    }

    if (showVersionsDialog) {
        AlertDialog(
            onDismissRequest = { showVersionsDialog = false },
            title = { Text(tr(lang, "Bill Version History", "बिल संशोधन इतिहास")) },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(versions, key = { it.id }) { v ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                    Text("Version v${v.version}", fontWeight = FontWeight.Bold)
                                    Text(formatInr(v.grandTotal), style = MaterialTheme.typography.titleSmall.copy(fontFamily = SmartShopMono), fontWeight = FontWeight.Bold)
                                }
                                Text(v.changeSummary, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${v.editedByName} • ${formatShortDate(v.createdAt?.toDate())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVersionsDialog = false }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun ReceiptSummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = SmartShopMono), color = Color(0xFF0F172A))
    }
}
