package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.PriceChange
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AiBillAuditResult
import com.example.data.Bill
import com.example.data.BillLineItem
import com.example.data.BillStatus
import com.example.data.Category
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.data.PendingPriceRequest
import com.example.data.Product
import com.example.data.UiState
import com.example.ui.components.BillStatusBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.SmartShopMono
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPriceMissing
import com.example.ui.theme.StatusRejected
import com.example.util.LocalAppLanguage
import com.example.util.formatInr
import com.example.util.formatQty
import com.example.util.formatShortDate
import com.example.util.tr
import java.util.UUID

@Composable
fun ApprovalAndPricingScreen(
    initialTab: Int = 0,
    bills: List<Bill>,
    pendingPrices: List<PendingPriceRequest>,
    products: List<Product>,
    categories: List<Category>,
    isBusy: Boolean,
    onResolvePendingPrice: (
        request: PendingPriceRequest,
        rate: Double,
        createNew: Boolean,
        linkedProduct: Product?,
        purchasePrice: Double,
        categoryId: String,
        categoryName: String,
        onDone: () -> Unit
    ) -> Unit,
    onApproveBill: (
        bill: Bill,
        editedItems: List<BillLineItem>,
        discount: Double,
        taxPercent: Double,
        adminNotes: String,
        paymentMethod: PaymentMethod,
        paymentStatus: PaymentStatus,
        paidAmount: Double,
        onDone: () -> Unit
    ) -> Unit,
    onRejectOrReturnBill: (Bill, BillStatus, String, () -> Unit) -> Unit,
    aiBillAuditState: UiState<AiBillAuditResult> = UiState.Idle,
    onAuditBill: (Bill, List<BillLineItem>, Double, Double) -> Unit = { _, _, _, _ -> },
    onClearBillAudit: () -> Unit = {}
) {
    val lang = LocalAppLanguage.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var reviewingBill by remember { mutableStateOf<Bill?>(null) }
    var pricingRequest by remember { mutableStateOf<PendingPriceRequest?>(null) }

    val pendingBills = remember(bills) {
        bills.filter {
            val s = BillStatus.fromRaw(it.status)
            s == BillStatus.PENDING_APPROVAL || s == BillStatus.PENDING_PRICE || s == BillStatus.CORRECTION_NEEDED
        }
    }
    val openPriceRequests = remember(pendingPrices) {
        pendingPrices.filter { it.status == "PENDING" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(tr(lang, "Pending Bills (${pendingBills.size})", "पेंडिंग बिल (${pendingBills.size})")) },
                modifier = Modifier.testTag("admin_tab_pending_bills")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(tr(lang, "Pending Prices (${openPriceRequests.size})", "कीमत बाकी (${openPriceRequests.size})")) },
                modifier = Modifier.testTag("admin_tab_pending_prices")
            )
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (pendingBills.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.CheckCircle,
                            title = tr(lang, "No pending bills!", "कोई पेंडिंग बिल नहीं"),
                            description = tr(
                                lang,
                                "All staff bill requests have been reviewed. New requests appear here instantly.",
                                "सभी बिल अप्रूव हो चुके हैं। स्टाफ के नए बिल तुरंत यहाँ दिखेंगे।"
                            )
                        )
                    }
                } else {
                    items(pendingBills, key = { it.id }) { bill ->
                        val unpricedCount = bill.items.count { !it.priceResolved }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { reviewingBill = bill }
                                .testTag("pending_bill_card_${bill.billNumber}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = bill.billNumber,
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = SmartShopMono),
                                        fontWeight = FontWeight.Bold
                                    )
                                    BillStatusBadge(bill.status)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "${tr(lang, "Customer", "ग्राहक")}: ${bill.customerName}  •  ${tr(lang, "Staff", "स्टाफ")}: ${bill.staffName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = formatShortDate(bill.createdAt?.toDate()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                bill.items.take(4).forEach { line ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "• ${line.productName} (${formatQty(line.quantity)} ${line.unit})",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = if (line.priceResolved) formatInr(line.amount) else tr(lang, "PRICE NOT SET", "कीमत बाकी"),
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = SmartShopMono),
                                            color = if (line.priceResolved) MaterialTheme.colorScheme.onSurface else StatusPriceMissing,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (bill.items.size > 4) {
                                    Text(
                                        text = "+ ${bill.items.size - 4} more items...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "${tr(lang, "Current Total", "वर्तमान योग")}: ${formatInr(bill.grandTotal)}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = SmartShopMono),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (unpricedCount > 0) {
                                            Text(
                                                text = "$unpricedCount ${tr(lang, "item(s) need pricing", "सामान की कीमत भरनी है")}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StatusPriceMissing
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = { reviewingBill = bill },
                                        modifier = Modifier.testTag("review_approve_btn_${bill.billNumber}")
                                    ) {
                                        Text(tr(lang, "Review & Approve", "जांचें व अप्रूव करें"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (openPriceRequests.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.PriceChange,
                            title = tr(lang, "No Pending Price Requests", "कोई कीमत अनुरोध बाकी नहीं"),
                            description = tr(
                                lang,
                                "When staff adds an unknown item without a saved rate, it appears here for you to price.",
                                "जब स्टाफ बिना कीमत वाला कोई सामान जोड़ेगा, तो वह कीमत तय करने के लिए यहाँ आएगा।"
                            )
                        )
                    }
                } else {
                    items(openPriceRequests, key = { it.id }) { req ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = req.productName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${tr(lang, "Qty", "मात्रा")}: ${formatQty(req.quantity)} ${req.unit}  •  ${req.billNumber}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${tr(lang, "Requested by", "स्टाफ")}: ${req.staffName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { pricingRequest = req },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusPriceMissing),
                                    modifier = Modifier.testTag("set_price_btn_${req.id}")
                                ) {
                                    Text(tr(lang, "Set Price", "कीमत भरें"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Pending Price Resolution Dialog
    pricingRequest?.let { req ->
        var rateStr by remember(req.id) { mutableStateOf("") }
        var costStr by remember(req.id) { mutableStateOf("") }
        var createNewCatalog by remember(req.id) { mutableStateOf(true) }
        var linkedProduct by remember(req.id) { mutableStateOf<Product?>(null) }
        var selectedCat by remember(req.id) { mutableStateOf(categories.firstOrNull()) }

        AlertDialog(
            onDismissRequest = { pricingRequest = null },
            title = { Text(tr(lang, "Set Price: ${req.productName}", "कीमत तय करें: ${req.productName}")) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${req.billNumber} • ${formatQty(req.quantity)} ${req.unit} • ${req.staffName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = rateStr,
                        onValueChange = { rateStr = it },
                        label = { Text(tr(lang, "Selling Rate per ${req.unit} (₹) *", "बिक्री कीमत प्रति ${req.unit} (₹) *")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pending_price_rate_input")
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = createNewCatalog && linkedProduct == null,
                            onCheckedChange = {
                                createNewCatalog = it
                                if (it) linkedProduct = null
                            }
                        )
                        Text(
                            text = tr(lang, "Save as new product in catalog for future auto-pricing", "भविष्य के ऑटो-प्राइस के लिए नया प्रोडक्ट बनाएं"),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    if (createNewCatalog && linkedProduct == null) {
                        OutlinedTextField(
                            value = costStr,
                            onValueChange = { costStr = it },
                            label = { Text(tr(lang, "Purchase Price (Optional, for profit)", "खरीद मूल्य (लाभ रिपोर्ट के लिए)")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (categories.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(categories, key = { it.id }) { cat ->
                                    FilterChip(
                                        selected = selectedCat?.id == cat.id,
                                        onClick = { selectedCat = cat },
                                        label = { Text(if (lang == com.example.util.AppLanguage.HINDI && cat.nameHi.isNotBlank()) cat.nameHi else cat.nameEn) }
                                    )
                                }
                            }
                        }
                    }

                    if (products.isNotEmpty()) {
                        Text(
                            text = tr(lang, "Or link to existing product:", "या मौजूदा प्रोडक्ट से जोड़ें:"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(products.take(12), key = { it.id }) { p ->
                                FilterChip(
                                    selected = linkedProduct?.id == p.id,
                                    onClick = {
                                        linkedProduct = if (linkedProduct?.id == p.id) null else p
                                        if (linkedProduct != null) {
                                            rateStr = p.sellingPrice.toString()
                                            createNewCatalog = false
                                        }
                                    },
                                    label = { Text("${p.name} (₹${p.sellingPrice.toLong()})") }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val r = rateStr.toDoubleOrNull() ?: 0.0
                        if (r > 0.0) {
                            onResolvePendingPrice(
                                req,
                                r,
                                createNewCatalog && linkedProduct == null,
                                linkedProduct,
                                costStr.toDoubleOrNull() ?: 0.0,
                                selectedCat?.id.orEmpty(),
                                selectedCat?.nameEn.orEmpty()
                            ) {
                                pricingRequest = null
                            }
                        }
                    },
                    enabled = !isBusy && (rateStr.toDoubleOrNull() ?: 0.0) > 0.0,
                    modifier = Modifier.testTag("confirm_resolve_price_btn")
                ) {
                    Text(tr(lang, "Approve Price", "कीमत अप्रूव करें"))
                }
            },
            dismissButton = {
                TextButton(onClick = { pricingRequest = null }) {
                    Text(tr(lang, "Cancel", "रद्द करें"))
                }
            }
        )
    }

    // Full Admin Bill Review & Approval Dialog
    reviewingBill?.let { bill ->
        AdminBillApprovalDialog(
            bill = bill,
            catalog = products,
            isBusy = isBusy,
            aiBillAuditState = aiBillAuditState,
            onAuditBill = { items, discount, taxPct ->
                onAuditBill(bill, items, discount, taxPct)
            },
            onDismiss = {
                onClearBillAudit()
                reviewingBill = null
            },
            onApprove = { items, discount, taxPct, notes, method, payStatus, paid ->
                onClearBillAudit()
                onApproveBill(bill, items, discount, taxPct, notes, method, payStatus, paid) {
                    reviewingBill = null
                }
            },
            onRejectOrReturn = { status, reason ->
                onClearBillAudit()
                onRejectOrReturnBill(bill, status, reason) {
                    reviewingBill = null
                }
            }
        )
    }
}

@Composable
fun AdminBillApprovalDialog(
    bill: Bill,
    catalog: List<Product>,
    isBusy: Boolean,
    aiBillAuditState: UiState<AiBillAuditResult> = UiState.Idle,
    onAuditBill: (items: List<BillLineItem>, discount: Double, taxPercent: Double) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit,
    onApprove: (
        items: List<BillLineItem>,
        discount: Double,
        taxPercent: Double,
        adminNotes: String,
        paymentMethod: PaymentMethod,
        paymentStatus: PaymentStatus,
        paidAmount: Double
    ) -> Unit,
    onRejectOrReturn: (BillStatus, String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val editableItems = remember(bill.id) { mutableStateListOf(*bill.items.toTypedArray()) }
    var discountStr by remember(bill.id) { mutableStateOf(if (bill.discount > 0) bill.discount.toString() else "0") }
    var taxStr by remember(bill.id) { mutableStateOf(bill.taxPercent.toString()) }
    var adminNotes by remember(bill.id) { mutableStateOf(bill.adminNotes) }
    var payMethod by remember(bill.id) { mutableStateOf(PaymentMethod.fromRaw(bill.paymentMethod)) }
    var payStatus by remember(bill.id) { mutableStateOf(PaymentStatus.fromRaw(bill.paymentStatus)) }
    var paidStr by remember(bill.id) { mutableStateOf(if (bill.paidAmount > 0) bill.paidAmount.toString() else "") }
    var showAddProductPicker by remember { mutableStateOf(false) }

    val subtotal = editableItems.sumOf { if (it.priceResolved) it.quantity * it.rate else 0.0 }
    val discount = (discountStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, subtotal)
    val taxPct = (taxStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 50.0)
    val taxAmount = (subtotal - discount) * taxPct / 100.0
    val grandTotal = (subtotal - discount + taxAmount).coerceAtLeast(0.0)
    val allPriced = editableItems.isNotEmpty() && editableItems.all { it.priceResolved && it.rate > 0.0 }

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
                    Column {
                        Text(
                            text = "${bill.billNumber} (v${bill.version})",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = SmartShopMono),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${bill.customerName} • ${tr(lang, "by", "द्वारा")} ${bill.staffName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr(lang, "Edit Rates & Items", "सामान और कीमतें जांचें"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = { showAddProductPicker = true }) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr(lang, "Add Item", "सामान जोड़ें"))
                        }
                    }

                    editableItems.forEachIndexed { idx, line ->
                        var rateInput by remember(line.lineId, line.rate) {
                            mutableStateOf(if (line.rate > 0) line.rate.toString() else "")
                        }
                        Surface(
                            color = if (line.priceResolved && line.rate > 0) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            } else {
                                Color(0xFFFFF3E0)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${line.productName} (${formatQty(line.quantity)} ${line.unit})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (editableItems.size > 1) editableItems.removeAt(idx)
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", tint = StatusRejected, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = rateInput,
                                        onValueChange = { v ->
                                            rateInput = v
                                            val newRate = v.toDoubleOrNull() ?: 0.0
                                            editableItems[idx] = line.copy(
                                                rate = newRate,
                                                amount = line.quantity * newRate,
                                                priceResolved = newRate > 0.0
                                            )
                                        },
                                        label = { Text("Rate ₹/${line.unit}") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "= ${formatInr(if (line.priceResolved) line.quantity * line.rate else 0.0)}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = SmartShopMono),
                                        fontWeight = FontWeight.Bold,
                                        color = if (line.priceResolved && line.rate > 0) StatusApproved else StatusPriceMissing
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = discountStr,
                            onValueChange = { discountStr = it },
                            label = { Text(tr(lang, "Discount (₹)", "छूट (₹)")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = taxStr,
                            onValueChange = { taxStr = it },
                            label = { Text(tr(lang, "Tax (%)", "टैक्स (%)")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(tr(lang, "Payment Method", "भुगतान माध्यम"), style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(PaymentMethod.entries) { m ->
                            FilterChip(
                                selected = payMethod == m,
                                onClick = { payMethod = m },
                                label = { Text(tr(lang, m.labelEn, m.labelHi)) }
                            )
                        }
                    }

                    Text(tr(lang, "Payment Status", "भुगतान स्थिति"), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentStatus.entries.forEach { st ->
                            FilterChip(
                                selected = payStatus == st,
                                onClick = { payStatus = st },
                                label = { Text(tr(lang, st.labelEn, st.labelHi)) }
                            )
                        }
                    }

                    if (payStatus == PaymentStatus.PARTIAL) {
                        OutlinedTextField(
                            value = paidStr,
                            onValueChange = { paidStr = it },
                            label = { Text(tr(lang, "Paid Amount (₹)", "जमा राशि (₹)")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = adminNotes,
                        onValueChange = { adminNotes = it },
                        label = { Text(tr(lang, "Admin Notes / Reason", "एडमिन नोट्स")) },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 2
                    )

                    // Grand Total Summary Card
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                Text(tr(lang, "Subtotal", "उप-योग"), style = MaterialTheme.typography.bodySmall)
                                Text(formatInr(subtotal), style = MaterialTheme.typography.bodySmall.copy(fontFamily = SmartShopMono))
                            }
                            if (discount > 0) {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                    Text(tr(lang, "Discount", "छूट"), style = MaterialTheme.typography.bodySmall)
                                    Text("-${formatInr(discount)}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = SmartShopMono))
                                }
                            }
                            if (taxAmount > 0) {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                    Text("${tr(lang, "Tax", "टैक्स")} (${formatQty(taxPct)}%)", style = MaterialTheme.typography.bodySmall)
                                    Text(formatInr(taxAmount), style = MaterialTheme.typography.bodySmall.copy(fontFamily = SmartShopMono))
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                Text(tr(lang, "Final Amount", "कुल देय राशि"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = formatInr(grandTotal),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = SmartShopMono),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // AI Zero-Mistake Bill Checker
                    OutlinedButton(
                        onClick = { onAuditBill(editableItems.toList(), discount, taxPct) },
                        enabled = !isBusy && aiBillAuditState !is UiState.Loading && editableItems.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_bill_audit_btn")
                    ) {
                        if (aiBillAuditState is UiState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr(lang, "AI Checking for Mistakes...", "AI गलती जाँच रहा है..."))
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tr(lang, "AI Bill Check (Zero Mistakes)", "AI से बिल जाँचें (गलती पकड़ें)"),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    when (aiBillAuditState) {
                        is UiState.Success -> {
                            val audit = aiBillAuditState.data
                            val isCritical = audit.riskLevel.equals("CRITICAL", ignoreCase = true) ||
                                audit.riskLevel.equals("HIGH", ignoreCase = true)
                            val bgColor = when {
                                !audit.hasIssues -> Color(0xFFE8F5E9)
                                isCritical -> Color(0xFFFFEBEE)
                                else -> Color(0xFFFFF8E1)
                            }
                            val accentColor = when {
                                !audit.hasIssues -> StatusApproved
                                isCritical -> StatusRejected
                                else -> StatusPending
                            }
                            Surface(
                                color = bgColor,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_bill_audit_result")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (audit.hasIssues) Icons.Default.Warning else Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (audit.hasIssues) {
                                                tr(lang, "AI Alert (${audit.riskLevel})", "AI चेतावनी (${audit.riskLevel})")
                                            } else {
                                                tr(lang, "AI Verified: No Mistakes Found", "AI जाँच सफल: कोई गलती नहीं")
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = accentColor
                                        )
                                    }
                                    if (audit.summary.isNotBlank()) {
                                        Text(
                                            text = audit.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF1F2937)
                                        )
                                    }
                                    audit.warnings.forEach { warn ->
                                        Text(
                                            text = "• $warn",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF374151)
                                        )
                                    }
                                }
                            }
                        }
                        is UiState.Error -> {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiBillAuditState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        else -> Unit
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onRejectOrReturn(BillStatus.CORRECTION_NEEDED, adminNotes.ifBlank { "Please verify quantities" }) },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Reply, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr(lang, "Correction", "सुधार भेजें"), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onRejectOrReturn(BillStatus.REJECTED, adminNotes.ifBlank { "Rejected by Admin" }) },
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRejected),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr(lang, "Reject", "रिजेक्ट"), maxLines = 1)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        onApprove(
                            editableItems.toList(),
                            discount,
                            taxPct,
                            adminNotes,
                            payMethod,
                            payStatus,
                            paidStr.toDoubleOrNull() ?: 0.0
                        )
                    },
                    enabled = !isBusy && allPriced,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusApproved),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("approve_and_send_bill_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (allPriced) {
                            tr(lang, "Approve & Send Bill", "बिल अप्रूव करें और स्टाफ को भेजें")
                        } else {
                            tr(lang, "Enter All Pending Prices First", "पहले सभी कीमतें भरें")
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showAddProductPicker) {
        AlertDialog(
            onDismissRequest = { showAddProductPicker = false },
            title = { Text(tr(lang, "Add Product to Bill", "बिल में सामान जोड़ें")) },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(catalog, key = { it.id }) { prod ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editableItems.add(
                                        BillLineItem(
                                            lineId = UUID.randomUUID().toString().take(8),
                                            productId = prod.id,
                                            productName = prod.name,
                                            unit = prod.unit,
                                            quantity = 1.0,
                                            rate = prod.sellingPrice,
                                            purchasePrice = prod.purchasePrice,
                                            amount = prod.sellingPrice,
                                            priceResolved = prod.sellingPrice > 0.0
                                        )
                                    )
                                    showAddProductPicker = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(prod.name, fontWeight = FontWeight.SemiBold)
                                Text(formatInr(prod.sellingPrice), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddProductPicker = false }) { Text(tr(lang, "Close", "बंद करें")) }
            }
        )
    }
}
