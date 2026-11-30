package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.Bill
import com.example.data.BillLineItem
import com.example.data.BillStatus
import com.example.data.Customer
import com.example.data.ParsedVoiceItem
import com.example.data.Product
import com.example.data.Shop
import com.example.data.StaffMember
import com.example.data.UiState
import com.example.ui.components.BillStatusBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.SmartShopMono
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusPriceMissing
import com.example.ui.theme.StatusPriceMissingBg
import com.example.ui.theme.WhatsAppGreen
import com.example.util.LocalAppLanguage
import com.example.util.formatInr
import com.example.util.formatQty
import com.example.util.formatShortDate
import com.example.util.tr
import java.util.UUID

@Composable
fun StaffBillingScreen(
    shop: Shop,
    products: List<Product>,
    customers: List<Customer>,
    staffList: List<StaffMember>,
    activeStaffName: String,
    bills: List<Bill>,
    voiceParseState: UiState<List<ParsedVoiceItem>>,
    aiSuggestions: List<Product>,
    isBusy: Boolean,
    onSelectStaffOperator: (String) -> Unit,
    onSearchCatalog: (String) -> List<Product>,
    onParseSpokenOrder: (String) -> Unit,
    onClearVoiceParse: () -> Unit,
    onFetchSuggestions: (List<BillLineItem>) -> Unit,
    onSubmitBill: (
        existingCustomerId: String,
        customerName: String,
        customerMobile: String,
        items: List<BillLineItem>,
        staffNotes: String,
        onDone: (String) -> Unit
    ) -> Unit,
    onViewBillReceipt: (Bill) -> Unit,
    onShareBillWhatsApp: (Bill) -> Unit,
    onPrintBill: (Bill) -> Unit
) {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var customerId by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var customerMobile by remember { mutableStateOf("") }
    var staffNotes by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    val draftItems = remember { mutableStateListOf<BillLineItem>() }
    var showCustomItemDialog by remember { mutableStateOf(false) }
    var showVoiceTextDialog by remember { mutableStateOf(false) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var voiceInputText by remember { mutableStateOf("") }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (spoken.isNotBlank()) {
                voiceInputText = spoken
                onParseSpokenOrder(spoken)
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "बोलें: पांच किलो आटा, दस किलो चावल...")
            }
            try {
                speechLauncher.launch(intent)
            } catch (_: Exception) {
                showVoiceTextDialog = true
            }
        } else {
            showVoiceTextDialog = true
        }
    }

    fun launchVoiceBilling() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "बोलें: पांच किलो आटा, दस किलो चावल...")
            }
            try {
                speechLauncher.launch(intent)
            } catch (_: Exception) {
                showVoiceTextDialog = true
            }
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun addCatalogProduct(product: Product, qty: Double = 1.0) {
        val existingIdx = draftItems.indexOfFirst { it.productId == product.id && product.id.isNotBlank() }
        val resolved = product.sellingPrice > 0.0
        if (existingIdx >= 0) {
            val cur = draftItems[existingIdx]
            val newQty = cur.quantity + qty
            draftItems[existingIdx] = cur.copy(
                quantity = newQty,
                amount = if (resolved) newQty * product.sellingPrice else 0.0
            )
        } else {
            val display = if (product.nameHi.isNotBlank()) "${product.name} (${product.nameHi})" else product.name
            draftItems.add(
                BillLineItem(
                    lineId = UUID.randomUUID().toString().take(8),
                    productId = product.id,
                    productName = display,
                    unit = product.unit,
                    quantity = qty,
                    rate = product.sellingPrice,
                    purchasePrice = product.purchasePrice,
                    amount = if (resolved) qty * product.sellingPrice else 0.0,
                    priceResolved = resolved
                )
            )
        }
    }

    LaunchedEffect(draftItems.size) {
        if (draftItems.size in 1..4) {
            onFetchSuggestions(draftItems.toList())
        }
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
                text = { Text(tr(lang, "New Bill Request", "नया बिल बनाएं")) },
                modifier = Modifier.testTag("staff_tab_new_bill")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = {
                    val approvedCount = bills.count { BillStatus.fromRaw(it.status) == BillStatus.APPROVED }
                    Text(tr(lang, "Bills ($approvedCount Approved)", "मेरे बिल ($approvedCount अप्रूव्ड)"))
                },
                modifier = Modifier.testTag("staff_tab_my_bills")
            )
        }

        if (selectedTab == 0) {
            val searchResults = remember(searchQuery, products) { onSearchCatalog(searchQuery) }
            val knownSubtotal = draftItems.filter { it.priceResolved }.sumOf { it.amount }
            val pendingCount = draftItems.count { !it.priceResolved }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Active Family/Staff Operator Selector
                if (staffList.isNotEmpty()) {
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                Text(
                                    text = tr(lang, "Operator:", "स्टाफ:"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            items(staffList.filter { it.status == "ACTIVE" }, key = { it.id }) { st ->
                                val selected = st.name.equals(activeStaffName, ignoreCase = true)
                                AssistChip(
                                    onClick = { onSelectStaffOperator(st.name) },
                                    label = { Text(st.name, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                                    leadingIcon = if (selected) {
                                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null
                                )
                            }
                        }
                    }
                }

                // Customer Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tr(lang, "Customer Details", "ग्राहक की जानकारी"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(
                                    onClick = { showCustomerPicker = true },
                                    modifier = Modifier.testTag("pick_existing_customer_btn")
                                ) {
                                    Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(tr(lang, "Existing", "पुराने ग्राहक"))
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = customerName,
                                    onValueChange = {
                                        customerName = it
                                        customerId = ""
                                    },
                                    label = { Text(tr(lang, "Customer Name", "ग्राहक का नाम")) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .testTag("bill_customer_name")
                                )
                                OutlinedTextField(
                                    value = customerMobile,
                                    onValueChange = { customerMobile = it },
                                    label = { Text(tr(lang, "Mobile (Opt)", "मोबाइल")) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("bill_customer_mobile")
                                )
                            }
                        }
                    }
                }

                // AI Voice Entry + Smart Search Bar
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tr(lang, "Hindi / English AI Voice Entry", "हिंदी / अंग्रेज़ी AI वॉइस एंट्री"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = tr(
                                            lang,
                                            "\"5 kilo atta, 10 kilo rice, 2 kilo dal\"",
                                            "\"पांच किलो आटा, दस किलो चावल और दो किलो दाल जोड़ दो\""
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalButton(
                                        onClick = { showVoiceTextDialog = true },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("ai_type_order_btn")
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                    Button(
                                        onClick = { launchVoiceBilling() },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                        modifier = Modifier.testTag("voice_entry_mic_btn")
                                    ) {
                                        Icon(Icons.Default.Mic, contentDescription = "Voice Input", modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(tr(lang, "Speak", "बोलें"))
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (searchQuery.isNotBlank()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear")
                                        }
                                    }
                                },
                                placeholder = {
                                    Text(tr(lang, "Search Atta / आटा, Rice / चावल, Dal...", "खोजें: आटा, चावल, दाल, चीनी..."))
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("staff_product_search")
                            )

                            // Quick Catalog Results
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    OutlinedButton(
                                        onClick = { showCustomItemDialog = true },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("add_unknown_product_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(tr(lang, "New / Unpriced Item", "नया सामान (कीमत बाकी)"))
                                    }
                                }
                                items(searchResults.take(14), key = { it.id }) { prod ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 1.dp,
                                        modifier = Modifier
                                            .clickable { addCatalogProduct(prod) }
                                            .testTag("quick_add_${prod.id}")
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                            Text(
                                                text = if (lang == com.example.util.AppLanguage.HINDI && prod.nameHi.isNotBlank()) prod.nameHi else prod.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "${formatInr(prod.sellingPrice)} / ${prod.unit}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = SmartShopMono),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // AI Smart Product Suggestions
                if (aiSuggestions.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tr(lang, "AI Smart Suggestions", "AI स्मार्ट सुझाव"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(aiSuggestions, key = { it.id }) { sug ->
                                    AssistChip(
                                        onClick = { addCatalogProduct(sug) },
                                        label = { Text("+ ${sug.name} (${formatInr(sug.sellingPrice)})") }
                                    )
                                }
                            }
                        }
                    }
                }

                // Draft Bill Items List
                item {
                    Text(
                        text = tr(lang, "Bill Items (${draftItems.size})", "सामान की लिस्ट (${draftItems.size})"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (draftItems.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Receipt,
                            title = tr(lang, "Cart is empty", "लिस्ट खाली है"),
                            description = tr(
                                lang,
                                "Tap products above, use Hindi Voice Entry, or add an unpriced item for Admin pricing.",
                                "ऊपर से सामान चुनें, बोलकर जोड़ें, या बिना कीमत वाला सामान जोड़ें।"
                            )
                        )
                    }
                } else {
                    items(draftItems, key = { it.lineId }) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.productName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    if (item.priceResolved) {
                                        Text(
                                            text = "${formatQty(item.quantity)} ${item.unit} × ${formatInr(item.rate)} = ${formatInr(item.amount)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = SmartShopMono),
                                            color = StatusApproved,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    } else {
                                        Surface(color = StatusPriceMissingBg, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = tr(lang, "PRICE NOT SET — Sent to Admin", "कीमत तय नहीं — एडमिन के पास जाएगा"),
                                                color = StatusPriceMissing,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            val idx = draftItems.indexOfFirst { it.lineId == item.lineId }
                                            if (idx >= 0) {
                                                val newQty = (item.quantity - 1.0).coerceAtLeast(0.5)
                                                draftItems[idx] = item.copy(
                                                    quantity = newQty,
                                                    amount = if (item.priceResolved) newQty * item.rate else 0.0
                                                )
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Remove, contentDescription = "Decrease")
                                    }
                                    Text(
                                        text = formatQty(item.quantity),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = SmartShopMono),
                                        fontWeight = FontWeight.Bold
                                    )
                                    IconButton(
                                        onClick = {
                                            val idx = draftItems.indexOfFirst { it.lineId == item.lineId }
                                            if (idx >= 0) {
                                                val newQty = item.quantity + 1.0
                                                draftItems[idx] = item.copy(
                                                    quantity = newQty,
                                                    amount = if (item.priceResolved) newQty * item.rate else 0.0
                                                )
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Increase")
                                    }
                                    IconButton(onClick = { draftItems.removeAll { it.lineId == item.lineId } }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = staffNotes,
                            onValueChange = { staffNotes = it },
                            label = { Text(tr(lang, "Notes for Admin (Optional)", "एडमिन के लिए नोट (वैकल्पिक)")) },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 2
                        )
                    }
                }
            }

            // Sticky Submit Footer
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = tr(lang, "Auto-Priced Subtotal", "ऑटो कीमत योग"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatInr(knownSubtotal),
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = SmartShopMono),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (pendingCount > 0) {
                            Text(
                                text = "+ $pendingCount ${tr(lang, "pending price", "कीमत बाकी")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusPriceMissing,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Button(
                        onClick = {
                            onSubmitBill(
                                customerId,
                                customerName,
                                customerMobile,
                                draftItems.toList(),
                                staffNotes
                            ) {
                                draftItems.clear()
                                customerId = ""
                                customerName = ""
                                customerMobile = ""
                                staffNotes = ""
                                selectedTab = 1
                            }
                        },
                        enabled = !isBusy && draftItems.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("submit_bill_approval_btn")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr(lang, "Submit to Admin", "एडमिन को भेजें"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            // Staff's Submitted & Approved Bills List
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (bills.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Receipt,
                            title = tr(lang, "No bills yet", "अभी कोई बिल नहीं है"),
                            description = tr(
                                lang,
                                "Create a new bill request and submit it to Admin for instant pricing & approval.",
                                "नया बिल बनाकर एडमिन के पास अप्रूवल के लिए भेजें।"
                            )
                        )
                    }
                } else {
                    items(bills, key = { it.id }) { bill ->
                        val isApproved = BillStatus.fromRaw(bill.status) == BillStatus.APPROVED
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onViewBillReceipt(bill) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${bill.billNumber} (v${bill.version})",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = SmartShopMono),
                                        fontWeight = FontWeight.Bold
                                    )
                                    BillStatusBadge(bill.status)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "${bill.customerName} ${if (bill.customerMobile.isNotBlank()) "• ${bill.customerMobile}" else ""}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${bill.items.size} ${tr(lang, "items", "सामान")} • ${bill.staffName} • ${formatShortDate(bill.createdAt?.toDate())}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (bill.adminNotes.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Admin: ${bill.adminNotes}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = formatInr(bill.grandTotal),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = SmartShopMono),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (isApproved) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { onPrintBill(bill) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Default.Print, contentDescription = "Print", modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(tr(lang, "Print", "प्रिंट"))
                                            }
                                            Button(
                                                onClick = { onShareBillWhatsApp(bill) },
                                                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = "WhatsApp", modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("WhatsApp")
                                            }
                                        }
                                    } else {
                                        TextButton(onClick = { onViewBillReceipt(bill) }) {
                                            Text(tr(lang, "View Details", "विवरण देखें"))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Unknown / Unpriced Item Dialog
    if (showCustomItemDialog) {
        var itemName by remember { mutableStateOf(searchQuery) }
        var qtyStr by remember { mutableStateOf("1") }
        var unitStr by remember { mutableStateOf("KG") }
        var itemNote by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCustomItemDialog = false },
            title = { Text(tr(lang, "Add Unknown / Unpriced Item", "नया सामान जोड़ें (कीमत एडमिन तय करेगा)")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = itemName,
                        onValueChange = { itemName = it },
                        label = { Text(tr(lang, "Product Name (Hindi/English) *", "सामान का नाम *")) },
                        placeholder = { Text("जैसे: सरसों का तेल") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyStr,
                            onValueChange = { qtyStr = it },
                            label = { Text(tr(lang, "Quantity", "मात्रा")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = unitStr,
                            onValueChange = { unitStr = it },
                            label = { Text(tr(lang, "Unit", "इकाई")) },
                            placeholder = { Text("KG / Liter / Pkt") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = itemNote,
                        onValueChange = { itemNote = it },
                        label = { Text(tr(lang, "Brand / Quality Note", "ब्रांड / विवरण")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val qty = qtyStr.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
                        if (itemName.isNotBlank()) {
                            draftItems.add(
                                BillLineItem(
                                    lineId = UUID.randomUUID().toString().take(8),
                                    productId = "",
                                    productName = itemName.trim(),
                                    unit = unitStr.trim().ifBlank { "KG" },
                                    quantity = qty,
                                    rate = 0.0,
                                    purchasePrice = 0.0,
                                    amount = 0.0,
                                    priceResolved = false,
                                    notes = itemNote.trim()
                                )
                            )
                            showCustomItemDialog = false
                        }
                    }
                ) {
                    Text(tr(lang, "Add as Price Pending", "पेंडिंग प्राइस में जोड़ें"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomItemDialog = false }) {
                    Text(tr(lang, "Cancel", "रद्द करें"))
                }
            }
        )
    }

    // AI Text/Voice Entry Modal (Great for noisy shops & emulator testing)
    if (showVoiceTextDialog) {
        AlertDialog(
            onDismissRequest = { showVoiceTextDialog = false },
            title = { Text(tr(lang, "AI Smart Order Parser", "AI स्मार्ट ऑर्डर एंट्री")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr(
                            lang,
                            "Type or speak in Hindi/English (e.g. \"पांच किलो आटा, दस किलो चावल और दो लीटर सरसों का तेल जोड़ दो\")",
                            "हिंदी या अंग्रेज़ी में लिखें या बोलें (जैसे: \"पांच किलो आटा, दस किलो चावल और दो लीटर सरसों का तेल जोड़ दो\")"
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = voiceInputText,
                        onValueChange = { voiceInputText = it },
                        label = { Text(tr(lang, "Spoken / Typed List", "सामान की लिस्ट")) },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_voice_text_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showVoiceTextDialog = false
                        onParseSpokenOrder(voiceInputText)
                    },
                    enabled = voiceInputText.isNotBlank(),
                    modifier = Modifier.testTag("ai_parse_order_confirm_btn")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr(lang, "Parse with AI", "AI से लिस्ट बनाएं"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showVoiceTextDialog = false }) {
                    Text(tr(lang, "Cancel", "बंद करें"))
                }
            }
        )
    }

    // AI Voice Parse Loading / Confirmation / Error Dialog
    when (voiceParseState) {
        is UiState.Loading -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text(tr(lang, "AI Reading Your Order...", "AI आपकी लिस्ट समझ रहा है...")) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        Text(tr(lang, "Matching products & Hindi quantities with shop catalog.", "कैटलॉग से प्रोडक्ट और मात्रा मिला रहे हैं।"))
                    }
                },
                confirmButton = {}
            )
        }
        is UiState.Error -> {
            AlertDialog(
                onDismissRequest = onClearVoiceParse,
                title = { Text(tr(lang, "AI Parse Issue", "AI त्रुटि")) },
                text = { Text(voiceParseState.message) },
                confirmButton = {
                    Button(onClick = onClearVoiceParse) { Text("OK") }
                }
            )
        }
        is UiState.Success -> {
            val parsed = voiceParseState.data
            AlertDialog(
                onDismissRequest = onClearVoiceParse,
                title = { Text(tr(lang, "Confirm AI Detected Items", "AI द्वारा जोड़े गए सामान की पुष्टि करें")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        parsed.forEach { p ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "${p.correctedName} — ${formatQty(p.quantity)} ${p.unit}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (p.priceResolved) {
                                            "${tr(lang, "Auto Rate", "ऑटो रेट")}: ${formatInr(p.knownRate)}/${p.unit} = ${formatInr(p.knownRate * p.quantity)}"
                                        } else {
                                            tr(lang, "Price Not Set — Will go to Admin Pending Price", "कीमत तय नहीं — एडमिन के पास जाएगी")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (p.priceResolved) StatusApproved else StatusPriceMissing
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            parsed.forEach { p ->
                                val matchedProd = products.firstOrNull { it.id == p.matchedProductId }
                                if (matchedProd != null) {
                                    addCatalogProduct(matchedProd, p.quantity)
                                } else {
                                    draftItems.add(
                                        BillLineItem(
                                            lineId = UUID.randomUUID().toString().take(8),
                                            productId = "",
                                            productName = p.correctedName,
                                            unit = p.unit,
                                            quantity = p.quantity,
                                            rate = 0.0,
                                            purchasePrice = 0.0,
                                            amount = 0.0,
                                            priceResolved = false,
                                            notes = p.note
                                        )
                                    )
                                }
                            }
                            onClearVoiceParse()
                        },
                        modifier = Modifier.testTag("confirm_ai_voice_items_btn")
                    ) {
                        Text(tr(lang, "Add to Bill (${parsed.size})", "बिल में जोड़ें (${parsed.size})"))
                    }
                },
                dismissButton = {
                    TextButton(onClick = onClearVoiceParse) {
                        Text(tr(lang, "Discard", "रद्द करें"))
                    }
                }
            )
        }
        UiState.Idle -> Unit
    }

    // Existing Customer Picker
    if (showCustomerPicker) {
        var cQuery by remember { mutableStateOf("") }
        val filtered = customers.filter {
            cQuery.isBlank() || it.name.contains(cQuery, true) || it.mobile.contains(cQuery)
        }
        AlertDialog(
            onDismissRequest = { showCustomerPicker = false },
            title = { Text(tr(lang, "Select Customer", "ग्राहक चुनें")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cQuery,
                        onValueChange = { cQuery = it },
                        placeholder = { Text(tr(lang, "Search name or mobile...", "नाम या मोबाइल खोजें...")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it.id }) { cust ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        customerId = cust.id
                                        customerName = cust.name
                                        customerMobile = cust.mobile
                                        showCustomerPicker = false
                                    }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(cust.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${cust.mobile.ifBlank { "No mobile" }} • ${cust.totalPurchases} bills • Spent ${formatInr(cust.totalAmountSpent)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCustomerPicker = false }) {
                    Text(tr(lang, "Close", "बंद करें"))
                }
            }
        )
    }
}
