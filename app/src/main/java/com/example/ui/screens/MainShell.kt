package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Bill
import com.example.data.PaperFormat
import com.example.data.UiState
import com.example.data.UserRole
import com.example.ui.components.NotificationsDialog
import com.example.util.AppLanguage
import com.example.util.LocalAppLanguage
import com.example.util.ReceiptAndExportUtil
import com.example.util.tr
import com.example.viewmodel.SmartShopViewModel

private enum class SubScreen { NONE, CUSTOMERS, STAFF, SETTINGS, AI_ASSISTANT }

private data class NavTab(
    val id: String,
    val labelEn: String,
    val labelHi: String,
    val icon: ImageVector,
    val badgeCount: Int = 0
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShopShell(
    viewModel: SmartShopViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current

    val shopsState by viewModel.shopsState.collectAsStateWithLifecycle()
    val activeShop by viewModel.activeShop.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isCurrentUserAdmin.collectAsStateWithLifecycle()
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val activeStaffName by viewModel.activeStaffOperatorName.collectAsStateWithLifecycle()

    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val staffList by viewModel.staffList.collectAsStateWithLifecycle()
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val pendingPrices by viewModel.pendingPrices.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val activityLogs by viewModel.activityLogs.collectAsStateWithLifecycle()
    val metrics by viewModel.metrics.collectAsStateWithLifecycle()

    val voiceParseState by viewModel.voiceParseState.collectAsStateWithLifecycle()
    val aiSuggestions by viewModel.aiSuggestions.collectAsStateWithLifecycle()
    val aiReportState by viewModel.aiReportState.collectAsStateWithLifecycle()
    val aiBillAuditState by viewModel.aiBillAuditState.collectAsStateWithLifecycle()
    val aiChatMessages by viewModel.aiChatMessages.collectAsStateWithLifecycle()
    val aiStreamingReply by viewModel.aiStreamingReply.collectAsStateWithLifecycle()
    val aiChatLoading by viewModel.aiChatLoading.collectAsStateWithLifecycle()
    val aiChatError by viewModel.aiChatError.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Request POST_NOTIFICATIONS runtime permission on API 33+ for instant approval alerts
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Fire local notification when a brand-new UNREAD notification arrives
    var lastNotifiedId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notifications.firstOrNull()?.id) {
        val newest = notifications.firstOrNull() ?: return@LaunchedEffect
        if (lastNotifiedId != null && newest.id != lastNotifiedId && newest.readStatus == "UNREAD") {
            ReceiptAndExportUtil.postLocalNotification(
                context = context,
                title = newest.title,
                message = newest.message,
                notificationId = newest.id.hashCode()
            )
        }
        lastNotifiedId = newest.id
    }

    when (val state = shopsState) {
        is UiState.Loading, UiState.Idle -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }
        is UiState.Error -> {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr(lang, "Connection Error", "कनेक्शन त्रुटि"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(state.message, style = MaterialTheme.typography.bodyMedium)
                }
            }
            return
        }
        is UiState.Success -> {
            if (state.data.isEmpty() || activeShop == null) {
                if (isAdmin) {
                    OnboardingShopScreen(
                        isBusy = isBusy,
                        userName = viewModel.currentUserName.ifBlank { "Shop Admin" },
                        onCreateShop = { name, branch, addr, phone, gstin, tax, starter ->
                            viewModel.createShop(name, branch, addr, phone, gstin, tax, starter)
                        }
                    )
                } else {
                    StaffAccessPendingScreen(
                        userEmail = viewModel.currentUserEmail,
                        userName = viewModel.currentUserName,
                        isBusy = isBusy,
                        onRefresh = viewModel::refreshShopAccess,
                        onSignOut = onSignOut
                    )
                }
                return
            }
        }
    }

    val shop = activeShop!!
    val allShops = (shopsState as? UiState.Success)?.data.orEmpty()
    val effectiveRole = if (isAdmin) activeRole else UserRole.STAFF

    var activeSubScreen by remember { mutableStateOf(SubScreen.NONE) }
    var approvalInitialTab by remember { mutableIntStateOf(0) }
    var showNotifications by remember { mutableStateOf(false) }
    var showRoleMenu by remember { mutableStateOf(false) }
    var previewingBill by remember { mutableStateOf<Bill?>(null) }
    var revisingBill by remember { mutableStateOf<Bill?>(null) }

    val unreadCount = notifications.count { it.readStatus == "UNREAD" }
    val pendingBadge = metrics.pendingApprovalCount + metrics.pendingPriceCount

    val navTabs = remember(effectiveRole, pendingBadge) {
        when (effectiveRole) {
            UserRole.ADMIN -> listOf(
                NavTab("dashboard", "Home", "डैशबोर्ड", Icons.Default.Dashboard),
                NavTab("approvals", "Approve", "अप्रूवल", Icons.Default.PendingActions, pendingBadge),
                NavTab("billing", "New Bill", "बिलिंग", Icons.Default.PointOfSale),
                NavTab("catalog", "Products", "प्रोडक्ट्स", Icons.Default.Inventory2),
                NavTab("reports", "Reports", "रिपोर्ट्स", Icons.Default.BarChart)
            )
            UserRole.STAFF -> listOf(
                NavTab("billing", "New Bill", "नया बिल", Icons.Default.PointOfSale),
                NavTab("history", "History", "इतिहास", Icons.Default.History),
                NavTab("catalog", "Rates", "रेट लिस्ट", Icons.Default.Inventory2)
            )
            UserRole.OWNER -> listOf(
                NavTab("reports", "Overview", "ओवरव्यू", Icons.Default.BarChart),
                NavTab("dashboard", "Live Shop", "लाइव शॉप", Icons.Default.Dashboard, pendingBadge),
                NavTab("history", "Bills", "सभी बिल", Icons.Default.History)
            )
        }
    }

    var currentTabId by remember(effectiveRole) { mutableStateOf(navTabs.first().id) }
    if (navTabs.none { it.id == currentTabId }) {
        currentTabId = navTabs.first().id
    }

    // Secondary Management Sub-Screens with BackHandler
    when (activeSubScreen) {
        SubScreen.CUSTOMERS -> {
            CustomersScreen(
                customers = customers,
                bills = bills,
                onBack = { activeSubScreen = SubScreen.NONE },
                onSaveCustomer = viewModel::saveCustomer,
                onSettleUdhaar = viewModel::settleCustomerUdhaar,
                onViewBill = { previewingBill = it }
            )
        }
        SubScreen.STAFF -> {
            StaffManagementScreen(
                staffList = staffList,
                isAdmin = isAdmin,
                onBack = { activeSubScreen = SubScreen.NONE },
                onSaveStaff = viewModel::saveStaffMember,
                onDeleteStaff = viewModel::deleteStaffMember
            )
        }
        SubScreen.SETTINGS -> {
            ShopSettingsScreen(
                shops = allShops,
                activeShop = shop,
                isAdmin = isAdmin,
                themeMode = themeMode,
                userEmail = viewModel.currentUserEmail,
                isBusy = isBusy,
                onBack = { activeSubScreen = SubScreen.NONE },
                onSelectShop = viewModel::selectShop,
                onCreateBranch = { name, branch, addr, phone, gstin, tax, starter ->
                    viewModel.createShop(name, branch, addr, phone, gstin, tax, starter)
                },
                onUpdateShop = viewModel::updateShopSettings,
                onLanguageChange = viewModel::setLanguage,
                onThemeChange = viewModel::setThemeMode,
                onSignOut = onSignOut
            )
        }
        SubScreen.AI_ASSISTANT -> {
            AiAssistantScreen(
                shop = shop,
                messages = aiChatMessages,
                streamingReply = aiStreamingReply,
                isLoading = aiChatLoading,
                errorMessage = aiChatError,
                onAsk = viewModel::askAiAssistant,
                onClear = viewModel::clearAiChat,
                onBack = { activeSubScreen = SubScreen.NONE }
            )
        }
        SubScreen.NONE -> {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 680.dp

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            title = {
                                Column {
                                    Text(
                                        text = shop.shopName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = shop.branchName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            },
                            actions = {
                                // Role Switcher Pill (Admin / Staff / Owner)
                                Box {
                                    Surface(
                                        onClick = { if (isAdmin) showRoleMenu = true },
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("role_switcher_pill")
                                    ) {
                                        Text(
                                            text = tr(lang, effectiveRole.labelEn, effectiveRole.labelHi),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showRoleMenu,
                                        onDismissRequest = { showRoleMenu = false }
                                    ) {
                                        UserRole.entries.forEach { role ->
                                            DropdownMenuItem(
                                                text = { Text("${tr(lang, role.labelEn, role.labelHi)} Panel") },
                                                onClick = {
                                                    showRoleMenu = false
                                                    viewModel.setActiveRole(role)
                                                }
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                // Quick Bilingual Switch
                                Surface(
                                    onClick = {
                                        viewModel.setLanguage(
                                            if (lang == AppLanguage.HINDI) AppLanguage.ENGLISH else AppLanguage.HINDI
                                        )
                                    },
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("quick_lang_toggle")
                                ) {
                                    Text(
                                        text = if (lang == AppLanguage.HINDI) "EN" else "हिं",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { activeSubScreen = SubScreen.AI_ASSISTANT },
                                    modifier = Modifier.testTag("top_ai_assistant_btn")
                                ) {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        contentDescription = "Smart Shop AI Assistant",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }

                                IconButton(
                                    onClick = { showNotifications = true },
                                    modifier = Modifier.testTag("notifications_bell_btn")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unreadCount > 0) {
                                                Badge { Text(unreadCount.coerceAtMost(99).toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                                    }
                                }

                                IconButton(
                                    onClick = { activeSubScreen = SubScreen.SETTINGS },
                                    modifier = Modifier.testTag("top_settings_btn")
                                ) {
                                    Icon(Icons.Default.Settings, contentDescription = "Settings")
                                }
                            }
                        )
                    },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar {
                                navTabs.forEach { tab ->
                                    NavigationBarItem(
                                        selected = currentTabId == tab.id,
                                        onClick = { currentTabId = tab.id },
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (tab.badgeCount > 0) {
                                                        Badge { Text(tab.badgeCount.toString()) }
                                                    }
                                                }
                                            ) {
                                                Icon(tab.icon, contentDescription = tab.labelEn)
                                            }
                                        },
                                        label = { Text(tr(lang, tab.labelEn, tab.labelHi), maxLines = 1) },
                                        modifier = Modifier.testTag("nav_tab_${tab.id}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail {
                                navTabs.forEach { tab ->
                                    NavigationRailItem(
                                        selected = currentTabId == tab.id,
                                        onClick = { currentTabId = tab.id },
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (tab.badgeCount > 0) {
                                                        Badge { Text(tab.badgeCount.toString()) }
                                                    }
                                                }
                                            ) {
                                                Icon(tab.icon, contentDescription = tab.labelEn)
                                            }
                                        },
                                        label = { Text(tr(lang, tab.labelEn, tab.labelHi)) }
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (currentTabId) {
                                "dashboard" -> AdminDashboardScreen(
                                    shop = shop,
                                    metrics = metrics,
                                    lowStockProducts = products.filter { it.stockQuantity <= it.minStockAlert },
                                    recentLogs = activityLogs,
                                    onNavigateApprovals = {
                                        approvalInitialTab = 0
                                        currentTabId = "approvals"
                                    },
                                    onNavigatePendingPrices = {
                                        approvalInitialTab = 1
                                        currentTabId = "approvals"
                                    },
                                    onNavigateCatalog = { currentTabId = "catalog" },
                                    onNavigateHistory = { currentTabId = "history" },
                                    onNavigateReports = { currentTabId = "reports" },
                                    onOpenCustomers = { activeSubScreen = SubScreen.CUSTOMERS },
                                    onOpenStaff = { activeSubScreen = SubScreen.STAFF },
                                    onOpenSettings = { activeSubScreen = SubScreen.SETTINGS }
                                )

                                "approvals" -> ApprovalAndPricingScreen(
                                    initialTab = approvalInitialTab,
                                    bills = bills,
                                    pendingPrices = pendingPrices,
                                    products = products,
                                    categories = categories,
                                    isBusy = isBusy,
                                    onResolvePendingPrice = viewModel::resolvePendingPrice,
                                    onApproveBill = viewModel::approveOrReviseBill,
                                    onRejectOrReturnBill = viewModel::rejectOrReturnBill,
                                    aiBillAuditState = aiBillAuditState,
                                    onAuditBill = viewModel::auditBillWithAi,
                                    onClearBillAudit = viewModel::clearBillAudit
                                )

                                "billing" -> StaffBillingScreen(
                                    shop = shop,
                                    products = products,
                                    customers = customers,
                                    staffList = staffList,
                                    activeStaffName = activeStaffName,
                                    bills = bills,
                                    voiceParseState = voiceParseState,
                                    aiSuggestions = aiSuggestions,
                                    isBusy = isBusy,
                                    onSelectStaffOperator = viewModel::setActiveStaffOperator,
                                    onSearchCatalog = viewModel::searchCatalog,
                                    onParseSpokenOrder = viewModel::parseSpokenOrderWithAi,
                                    onClearVoiceParse = viewModel::clearVoiceParseState,
                                    onFetchSuggestions = viewModel::fetchSmartSuggestions,
                                    onSubmitBill = viewModel::submitBillRequest,
                                    onViewBillReceipt = { previewingBill = it },
                                    onShareBillWhatsApp = { b ->
                                        ReceiptAndExportUtil.shareBillViaWhatsApp(context, shop, b, PaperFormat.A4)
                                    },
                                    onPrintBill = { b ->
                                        ReceiptAndExportUtil.printBillPdf(context, shop, b, PaperFormat.A4)
                                    }
                                )

                                "catalog" -> CatalogScreen(
                                    products = products,
                                    categories = categories,
                                    isAdmin = isAdmin && effectiveRole == UserRole.ADMIN,
                                    isBusy = isBusy,
                                    onSaveProduct = viewModel::saveProduct,
                                    onDeleteProduct = viewModel::deleteProduct,
                                    onSaveCategory = viewModel::saveCategory,
                                    onDeleteCategory = viewModel::deleteCategory
                                )

                                "history" -> BillingHistoryScreen(
                                    bills = bills,
                                    onSelectBill = { previewingBill = it }
                                )

                                "reports" -> OwnerAnalyticsScreen(
                                    shop = shop,
                                    metrics = metrics,
                                    bills = bills,
                                    staffList = staffList,
                                    aiReportState = aiReportState,
                                    onGenerateAiReport = viewModel::generateAiBusinessReport,
                                    onFeedback = viewModel::emitMessage
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNotifications) {
        NotificationsDialog(
            notifications = notifications,
            onDismiss = { showNotifications = false },
            onNotificationClick = { notif ->
                viewModel.markNotificationRead(notif.id)
                showNotifications = false
                val targetBill = bills.firstOrNull { it.id == notif.billId }
                if (targetBill != null) {
                    previewingBill = targetBill
                }
            }
        )
    }

    previewingBill?.let { selected ->
        val freshBill = bills.firstOrNull { it.id == selected.id } ?: selected
        ProfessionalReceiptDialog(
            shop = shop,
            bill = freshBill,
            isAdmin = isAdmin,
            versionsFlow = remember(freshBill.id) { viewModel.observeBillVersions(freshBill.id) },
            onDismiss = { previewingBill = null },
            onUpdatePayment = { method, status, paid ->
                viewModel.updateBillPayment(freshBill, method, status, paid)
            },
            onRequestReviseBill = if (isAdmin) {
                {
                    previewingBill = null
                    revisingBill = freshBill
                }
            } else null,
            onFeedback = viewModel::emitMessage
        )
    }

    revisingBill?.let { billToEdit ->
        AdminBillApprovalDialog(
            bill = billToEdit,
            catalog = products,
            isBusy = isBusy,
            aiBillAuditState = aiBillAuditState,
            onAuditBill = { items, discount, taxPct ->
                viewModel.auditBillWithAi(billToEdit, items, discount, taxPct)
            },
            onDismiss = {
                viewModel.clearBillAudit()
                revisingBill = null
            },
            onApprove = { items, discount, taxPct, notes, method, payStatus, paid ->
                viewModel.clearBillAudit()
                viewModel.approveOrReviseBill(billToEdit, items, discount, taxPct, notes, method, payStatus, paid) {
                    revisingBill = null
                }
            },
            onRejectOrReturn = { status, reason ->
                viewModel.clearBillAudit()
                viewModel.rejectOrReturnBill(billToEdit, status, reason) {
                    revisingBill = null
                }
            }
        )
    }
}
