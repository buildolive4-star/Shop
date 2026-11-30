package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AdminConfig
import com.example.data.Bill
import com.example.data.Customer
import com.example.data.Shop
import com.example.data.StaffMember
import com.example.data.UserRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.SmartShopMono
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusRejected
import com.example.ui.theme.ThemeMode
import com.example.util.AppLanguage
import com.example.util.LocalAppLanguage
import com.example.util.formatInr
import com.example.util.formatShortDate
import com.example.util.tr

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomersScreen(
    customers: List<Customer>,
    bills: List<Bill>,
    onBack: () -> Unit,
    onSaveCustomer: (String?, String, String, String?) -> Unit,
    onSettleUdhaar: (Customer, Double) -> Unit,
    onViewBill: (Bill) -> Unit
) {
    BackHandler(onBack = onBack)
    val lang = LocalAppLanguage.current
    var query by remember { mutableStateOf("") }
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var settlingCustomer by remember { mutableStateOf<Customer?>(null) }
    var viewingBillsFor by remember { mutableStateOf<Customer?>(null) }

    val filtered = remember(customers, query) {
        val q = query.trim().lowercase()
        customers.filter { q.isBlank() || it.name.lowercase().contains(q) || it.mobile.contains(q) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr(lang, "Customers (${customers.size})", "ग्राहक (${customers.size})")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("add_customer_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Customer", tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text(tr(lang, "Search customer name or mobile...", "ग्राहक का नाम या मोबाइल खोजें...")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Group,
                        title = tr(lang, "No customers yet", "अभी कोई ग्राहक नहीं"),
                        description = tr(lang, "Customers are added automatically when bills are submitted, or tap + to add one.", "बिल बनाते ही ग्राहक अपने आप जुड़ जाते हैं, या + दबाकर जोड़ें।")
                    )
                }
            } else {
                items(filtered, key = { it.id }) { c ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewingBillsFor = c }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(c.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${c.mobile.ifBlank { tr(lang, "No mobile", "मोबाइल नहीं") }} • ${c.totalPurchases} ${tr(lang, "bills", "बिल")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { editingCustomer = c }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Customer")
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(tr(lang, "Total Spent", "कुल खरीदारी"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatInr(c.totalAmountSpent), style = MaterialTheme.typography.titleSmall.copy(fontFamily = SmartShopMono), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(tr(lang, "Udhaar Due", "बकाया उधार"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        formatInr(c.udhaarBalance),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = SmartShopMono),
                                        fontWeight = FontWeight.Bold,
                                        color = if (c.udhaarBalance > 0) StatusRejected else StatusApproved
                                    )
                                }
                            }
                            if (c.udhaarBalance > 0) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { settlingCustomer = c },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(tr(lang, "Receive Udhaar Payment", "उधार भुगतान दर्ज करें"))
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showAddDialog || editingCustomer != null) {
        var name by remember(editingCustomer) { mutableStateOf(editingCustomer?.name.orEmpty()) }
        var mobile by remember(editingCustomer) { mutableStateOf(editingCustomer?.mobile.orEmpty()) }
        var notes by remember(editingCustomer) { mutableStateOf(editingCustomer?.notes.orEmpty()) }
        AlertDialog(
            onDismissRequest = {
                showAddDialog = false
                editingCustomer = null
            },
            title = { Text(tr(lang, if (editingCustomer == null) "Add Customer" else "Edit Customer", "ग्राहक जानकारी")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr(lang, "Name *", "नाम *")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text(tr(lang, "Mobile Number", "मोबाइल नंबर")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(tr(lang, "Notes", "नोट्स")) }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onSaveCustomer(editingCustomer?.id, name, mobile, notes)
                        showAddDialog = false
                        editingCustomer = null
                    }
                }) { Text(tr(lang, "Save", "सेव करें")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddDialog = false
                    editingCustomer = null
                }) { Text(tr(lang, "Cancel", "रद्द करें")) }
            }
        )
    }

    settlingCustomer?.let { cust ->
        var amtStr by remember(cust.id) { mutableStateOf(cust.udhaarBalance.toString()) }
        AlertDialog(
            onDismissRequest = { settlingCustomer = null },
            title = { Text("${tr(lang, "Settle Udhaar", "उधार जमा")}: ${cust.name}") },
            text = {
                OutlinedTextField(
                    value = amtStr,
                    onValueChange = { amtStr = it },
                    label = { Text(tr(lang, "Amount Received (₹)", "प्राप्त राशि (₹)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amtStr.toDoubleOrNull() ?: 0.0
                    if (amt > 0.0) {
                        onSettleUdhaar(cust, amt)
                        settlingCustomer = null
                    }
                }) { Text(tr(lang, "Record Payment", "जमा करें")) }
            },
            dismissButton = { TextButton(onClick = { settlingCustomer = null }) { Text(tr(lang, "Cancel", "रद्द करें")) } }
        )
    }

    viewingBillsFor?.let { cust ->
        val customerBills = bills.filter { it.customerId == cust.id || it.customerName.equals(cust.name, true) }
        AlertDialog(
            onDismissRequest = { viewingBillsFor = null },
            title = { Text("${cust.name} — ${tr(lang, "Purchase History", "खरीदारी इतिहास")}") },
            text = {
                if (customerBills.isEmpty()) {
                    Text(tr(lang, "No bills found for this customer yet.", "इस ग्राहक का कोई बिल नहीं मिला।"))
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(customerBills, key = { it.id }) { b ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewingBillsFor = null
                                        onViewBill(b)
                                    }
                            ) {
                                Row(Modifier.padding(10.dp), Arrangement.SpaceBetween) {
                                    Column {
                                        Text(b.billNumber, fontWeight = FontWeight.Bold)
                                        Text(formatShortDate(b.createdAt?.toDate()), style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(formatInr(b.grandTotal), style = MaterialTheme.typography.titleSmall.copy(fontFamily = SmartShopMono), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { viewingBillsFor = null }) { Text("OK") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffManagementScreen(
    staffList: List<StaffMember>,
    isAdmin: Boolean,
    onBack: () -> Unit,
    onSaveStaff: (String?, String, String, String, String?, UserRole, List<String>, String) -> Unit,
    onDeleteStaff: (StaffMember) -> Unit
) {
    BackHandler(onBack = onBack)
    val lang = LocalAppLanguage.current
    var editingStaff by remember { mutableStateOf<StaffMember?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr(lang, "Family & Staff (${staffList.size})", "परिवार व स्टाफ (${staffList.size})")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            if (isAdmin) {
                FloatingActionButton(
                    onClick = { showAdd = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("add_staff_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Staff", tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = tr(lang, "Authorized Admins (Strictly 2)", "अधिकृत एडमिन (केवल 2)"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = AdminConfig.AUTHORIZED_ADMIN_EMAILS.joinToString("  •  "),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = SmartShopMono),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = tr(
                                    lang,
                                    "All other emails added below receive Staff access only (Create & Share Bills).",
                                    "नीचे जोड़े गए अन्य सभी ईमेल को केवल स्टाफ एक्सेस (बिल बनाना और शेयर करना) मिलेगा।"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (staffList.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Badge,
                        title = tr(lang, "No staff added", "कोई स्टाफ नहीं"),
                        description = tr(lang, "Add family members or shop staff with their Google email so they can create bills.", "परिवार या स्टाफ का नाम और ईमेल जोड़ें ताकि वे बिल बना सकें।")
                    )
                }
            } else {
                items(staffList, key = { it.id }) { st ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(st.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${st.role} • @${st.username} • ${st.status}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (!st.email.isNullOrBlank()) {
                                    Text(st.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = "${st.billsCreatedCount} ${tr(lang, "bills", "बिल")} • ${formatInr(st.totalSalesAmount)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = SmartShopMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isAdmin) {
                                IconButton(onClick = { editingStaff = st }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Staff")
                                }
                                IconButton(onClick = { onDeleteStaff(st) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Staff", tint = StatusRejected)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showAdd || editingStaff != null) {
        var name by remember(editingStaff) { mutableStateOf(editingStaff?.name.orEmpty()) }
        var mobile by remember(editingStaff) { mutableStateOf(editingStaff?.mobile.orEmpty()) }
        var username by remember(editingStaff) { mutableStateOf(editingStaff?.username.orEmpty()) }
        var email by remember(editingStaff) { mutableStateOf(editingStaff?.email.orEmpty()) }
        var role by remember(editingStaff) { mutableStateOf(UserRole.fromRaw(editingStaff?.role)) }
        var active by remember(editingStaff) { mutableStateOf((editingStaff?.status ?: "ACTIVE") == "ACTIVE") }

        AlertDialog(
            onDismissRequest = {
                showAdd = false
                editingStaff = null
            },
            title = { Text(tr(lang, if (editingStaff == null) "Add Staff / Family Member" else "Edit Staff", "स्टाफ प्रोफ़ाइल")) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr(lang, "Full Name *", "पूरा नाम *")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text(tr(lang, "Mobile Number", "मोबाइल नंबर")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text(tr(lang, "Username", "यूज़रनेम")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text(tr(lang, "Google Email (for multi-device sign-in)", "Google ईमेल (मल्टी-डिवाइस लॉगिन)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val canAssignAdminRole = AdminConfig.isAuthorizedAdmin(email)
                    val availableRoles = if (canAssignAdminRole) UserRole.entries else listOf(UserRole.STAFF)
                    if (!canAssignAdminRole && role != UserRole.STAFF) {
                        role = UserRole.STAFF
                    }
                    Text(tr(lang, "Role", "भूमिका"), style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableRoles.forEach { r ->
                            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(tr(lang, r.labelEn, r.labelHi)) })
                        }
                    }
                    if (!canAssignAdminRole) {
                        Text(
                            text = tr(
                                lang,
                                "Only daroo9009@gmail.com and buildolive4@gmail.com can have Admin/Owner access.",
                                "केवल daroo9009@gmail.com और buildolive4@gmail.com को ही एडमिन/मालिक एक्सेस मिल सकता है।"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = active, onClick = { active = true }, label = { Text("ACTIVE") })
                        FilterChip(selected = !active, onClick = { active = false }, label = { Text("INACTIVE") })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        val effectiveRole = if (AdminConfig.isAuthorizedAdmin(email)) role else UserRole.STAFF
                        val perms = when (effectiveRole) {
                            UserRole.ADMIN -> listOf("ALL_ADMIN", "CREATE_BILL", "APPROVE_BILL", "MANAGE_PRODUCTS", "VIEW_REPORTS")
                            UserRole.OWNER -> listOf("VIEW_REPORTS", "VIEW_BILLS")
                            UserRole.STAFF -> listOf("CREATE_BILL", "VIEW_BILLS", "SHARE_BILL")
                        }
                        onSaveStaff(editingStaff?.id, name, mobile, username, email, effectiveRole, perms, if (active) "ACTIVE" else "INACTIVE")
                        showAdd = false
                        editingStaff = null
                    }
                }) { Text(tr(lang, "Save Staff", "सेव करें")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAdd = false
                    editingStaff = null
                }) { Text(tr(lang, "Cancel", "रद्द करें")) }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopSettingsScreen(
    shops: List<Shop>,
    activeShop: Shop,
    isAdmin: Boolean,
    themeMode: ThemeMode,
    userEmail: String,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSelectShop: (String) -> Unit,
    onCreateBranch: (String, String, String, String, String, Double, Boolean) -> Unit,
    onUpdateShop: (String, String, String, String, String, Double) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(onBack = onBack)
    val lang = LocalAppLanguage.current
    var shopName by remember(activeShop.id) { mutableStateOf(activeShop.shopName) }
    var branchName by remember(activeShop.id) { mutableStateOf(activeShop.branchName) }
    var address by remember(activeShop.id) { mutableStateOf(activeShop.address) }
    var phone by remember(activeShop.id) { mutableStateOf(activeShop.phone) }
    var gstin by remember(activeShop.id) { mutableStateOf(activeShop.gstin) }
    var taxStr by remember(activeShop.id) { mutableStateOf(activeShop.taxPercent.toString()) }
    var showAddBranch by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr(lang, "Shop, Branches & Settings", "दुकान, ब्रांच और सेटिंग्स")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Multi-Branch Switcher
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(tr(lang, "Shops & Branches (${shops.size})", "दुकानें व ब्रांच (${shops.size})"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (isAdmin) {
                            TextButton(onClick = { showAddBranch = true }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr(lang, "New Branch", "नई ब्रांच"))
                            }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(shops, key = { it.id }) { s ->
                            FilterChip(
                                selected = s.id == activeShop.id,
                                onClick = { onSelectShop(s.id) },
                                leadingIcon = { Icon(Icons.Default.Store, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("${s.shopName} (${s.branchName})") }
                            )
                        }
                    }
                }
            }

            // Language & Theme
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr(lang, "Language & Appearance", "भाषा और थीम"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = lang == AppLanguage.HINDI, onClick = { onLanguageChange(AppLanguage.HINDI) }, label = { Text("हिंदी (Hindi)") })
                        FilterChip(selected = lang == AppLanguage.ENGLISH, onClick = { onLanguageChange(AppLanguage.ENGLISH) }, label = { Text("English") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = themeMode == ThemeMode.LIGHT, onClick = { onThemeChange(ThemeMode.LIGHT) }, label = { Text(tr(lang, "Light", "लाइट")) })
                        FilterChip(selected = themeMode == ThemeMode.DARK, onClick = { onThemeChange(ThemeMode.DARK) }, label = { Text(tr(lang, "Dark", "डार्क")) })
                        FilterChip(selected = themeMode == ThemeMode.SYSTEM, onClick = { onThemeChange(ThemeMode.SYSTEM) }, label = { Text(tr(lang, "System", "सिस्टम")) })
                    }
                }
            }

            // Active Shop Details (Admin editable)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr(lang, "Receipt & Shop Profile", "बिल रसीद और दुकान विवरण"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = shopName, onValueChange = { shopName = it }, enabled = isAdmin, label = { Text(tr(lang, "Shop Name", "दुकान का नाम")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = branchName, onValueChange = { branchName = it }, enabled = isAdmin, label = { Text(tr(lang, "Branch", "ब्रांच")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, enabled = isAdmin, label = { Text(tr(lang, "Phone", "फ़ोन")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, enabled = isAdmin, label = { Text(tr(lang, "Address", "पता")) }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = gstin, onValueChange = { gstin = it }, enabled = isAdmin, label = { Text("GSTIN") }, modifier = Modifier.weight(1.3f))
                        OutlinedTextField(value = taxStr, onValueChange = { taxStr = it }, enabled = isAdmin, label = { Text("Tax %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    }
                    if (isAdmin) {
                        Button(
                            onClick = { onUpdateShop(shopName, branchName, address, phone, gstin, taxStr.toDoubleOrNull() ?: 0.0) },
                            enabled = !isBusy && shopName.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(tr(lang, "Save Shop Details", "दुकान विवरण सेव करें"))
                        }
                    }
                }
            }

            // Account & Sign Out
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr(lang, "Signed-in Account", "लॉगिन अकाउंट"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(userEmail.ifBlank { "Google Account" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = onSignOut,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRejected),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr(lang, "Sign Out", "लॉगआउट करें"), fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showAddBranch) {
        var newName by remember { mutableStateOf(activeShop.shopName) }
        var newBranch by remember { mutableStateOf("") }
        var newAddr by remember { mutableStateOf("") }
        var newPhone by remember { mutableStateOf(activeShop.phone) }
        AlertDialog(
            onDismissRequest = { showAddBranch = false },
            title = { Text(tr(lang, "Add New Shop / Branch", "नई दुकान / ब्रांच जोड़ें")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text(tr(lang, "Shop Name *", "दुकान का नाम *")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newBranch, onValueChange = { newBranch = it }, label = { Text(tr(lang, "Branch Name *", "ब्रांच का नाम *")) }, placeholder = { Text("e.g., City Center Branch") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newAddr, onValueChange = { newAddr = it }, label = { Text(tr(lang, "Address", "पता")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newPhone, onValueChange = { newPhone = it }, label = { Text(tr(lang, "Phone", "फ़ोन")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (newName.isNotBlank()) {
                        onCreateBranch(newName, newBranch.ifBlank { "Branch ${shops.size + 1}" }, newAddr, newPhone, activeShop.gstin, activeShop.taxPercent, true)
                        showAddBranch = false
                    }
                }) { Text(tr(lang, "Create Branch", "ब्रांच बनाएं")) }
            },
            dismissButton = { TextButton(onClick = { showAddBranch = false }) { Text(tr(lang, "Cancel", "रद्द करें")) } }
        )
    }
}
