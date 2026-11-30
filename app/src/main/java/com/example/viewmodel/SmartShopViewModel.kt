package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.SmartShopAiService
import com.example.data.ActivityLog
import com.example.data.AdminConfig
import com.example.data.AiBillAuditResult
import com.example.data.AiBusinessReport
import com.example.data.AiChatMessage
import com.example.data.Bill
import com.example.data.BillLineItem
import com.example.data.BillStatus
import com.example.data.BillVersion
import com.example.data.Category
import com.example.data.Customer
import com.example.data.ParsedVoiceItem
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.data.PendingPriceRequest
import com.example.data.PreferencesManager
import com.example.data.Product
import com.example.data.ProductStatus
import com.example.data.Shop
import com.example.data.ShopNotification
import com.example.data.ShopRepository
import com.example.data.StaffMember
import com.example.data.UiState
import com.example.data.UserRole
import java.util.UUID
import com.example.ui.theme.ThemeMode
import com.example.util.AppLanguage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class DashboardMetrics(
    val todaySales: Double = 0.0,
    val monthSales: Double = 0.0,
    val yearSales: Double = 0.0,
    val totalSales: Double = 0.0,
    val estimatedProfit: Double = 0.0,
    val totalBills: Int = 0,
    val pendingApprovalCount: Int = 0,
    val pendingPriceCount: Int = 0,
    val completedBillsCount: Int = 0,
    val totalProducts: Int = 0,
    val lowStockCount: Int = 0,
    val activeStaffCount: Int = 0,
    val totalUdhaar: Double = 0.0
)

@OptIn(ExperimentalCoroutinesApi::class)
class SmartShopViewModel(
    private val repository: ShopRepository,
    private val aiService: SmartShopAiService,
    private val prefs: PreferencesManager,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentUserName: String
) : ViewModel() {

    private companion object {
        const val TAG = "SmartShopVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    val language: StateFlow<AppLanguage> = prefs.languageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppLanguage.HINDI)

    val themeMode: StateFlow<ThemeMode> = prefs.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ThemeMode.LIGHT)

    val isAuthorizedAdminUser: Boolean = AdminConfig.isAuthorizedAdmin(currentUserEmail)

    val activeRole: StateFlow<UserRole> = prefs.activeRoleFlow
        .map { saved -> if (isAuthorizedAdminUser) saved else UserRole.STAFF }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            if (isAuthorizedAdminUser) UserRole.ADMIN else UserRole.STAFF
        )

    val activeStaffOperatorName: StateFlow<String> = prefs.activeStaffNameFlow
        .map { it?.takeIf { s -> s.isNotBlank() } ?: currentUserName.ifBlank { "Shop Operator" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), currentUserName.ifBlank { "Shop Operator" })

    private val _selectedShopIdOverride = MutableStateFlow<String?>(null)

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages = _snackbarMessages.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    // Two-tier error unwrapping helper for Firestore snapshot flows
    private fun <T> Flow<T>.safeStateIn(
        initial: UiState<T> = UiState.Loading,
        fallbackLabel: String
    ): StateFlow<UiState<T>> = this
        .map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Stream error ($fallbackLabel)", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $fallbackLabel"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initial)

    val shopsState: StateFlow<UiState<List<Shop>>> = repository.observeShops()
        .safeStateIn(UiState.Loading, "shops")

    val activeShop: StateFlow<Shop?> = combine(
        shopsState,
        prefs.activeShopIdFlow,
        _selectedShopIdOverride
    ) { state, savedId, overrideId ->
        val shops = (state as? UiState.Success)?.data.orEmpty()
        val targetId = overrideId ?: savedId
        shops.firstOrNull { it.id == targetId } ?: shops.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val isCurrentUserAdmin: StateFlow<Boolean> = MutableStateFlow(isAuthorizedAdminUser).asStateFlow()

    val categories: StateFlow<List<Category>> = activeShop.flatMapLatest { shop ->
        if (shop == null) flowOf(emptyList())
        else repository.observeCategories(shop.id).catch { emit(emptyList()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val products: StateFlow<List<Product>> = activeShop.flatMapLatest { shop ->
        if (shop == null) flowOf(emptyList())
        else repository.observeProducts(shop.id).catch { emit(emptyList()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val customers: StateFlow<List<Customer>> = activeShop.flatMapLatest { shop ->
        if (shop == null) flowOf(emptyList())
        else repository.observeCustomers(shop.id).catch { emit(emptyList()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val staffList: StateFlow<List<StaffMember>> = activeShop.flatMapLatest { shop ->
        if (shop == null) flowOf(emptyList())
        else repository.observeStaff(shop.id).catch { emit(emptyList()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val bills: StateFlow<List<Bill>> = activeShop.flatMapLatest { shop ->
        if (shop == null) flowOf(emptyList())
        else repository.observeBills(shop.id).catch { emit(emptyList()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val pendingPrices: StateFlow<List<PendingPriceRequest>> = activeShop.flatMapLatest { shop ->
        if (shop == null) flowOf(emptyList())
        else repository.observePendingPrices(shop.id).catch { emit(emptyList()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val notifications: StateFlow<List<ShopNotification>> = activeShop.flatMapLatest { shop ->
        if (shop == null) flowOf(emptyList())
        else repository.observeNotifications(shop.id).catch { emit(emptyList()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val activityLogs: StateFlow<List<ActivityLog>> = activeShop.flatMapLatest { shop ->
        if (shop == null) flowOf(emptyList())
        else repository.observeActivityLogs(shop.id).catch { emit(emptyList()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val metrics: StateFlow<DashboardMetrics> = combine(
        bills, products, staffList, pendingPrices, customers
    ) { billList, prodList, staffMembers, pendingList, customerList ->
        val nowCal = Calendar.getInstance()
        val todayYear = nowCal.get(Calendar.YEAR)
        val todayDay = nowCal.get(Calendar.DAY_OF_YEAR)
        val todayMonth = nowCal.get(Calendar.MONTH)

        var todaySales = 0.0
        var monthSales = 0.0
        var yearSales = 0.0
        var totalSales = 0.0
        var estimatedProfit = 0.0
        var completed = 0
        var pendingApproval = 0

        for (b in billList) {
            val status = BillStatus.fromRaw(b.status)
            if (status == BillStatus.PENDING_APPROVAL || status == BillStatus.PENDING_PRICE) {
                pendingApproval++
            }
            if (status == BillStatus.APPROVED) {
                completed++
                totalSales += b.grandTotal
                val billCost = b.items.sumOf { item ->
                    if (item.purchasePrice > 0.0) item.purchasePrice * item.quantity else 0.0
                }
                if (billCost > 0.0) {
                    estimatedProfit += (b.subtotal - b.discount - billCost)
                }
                val date = (b.approvedAt ?: b.createdAt)?.toDate()
                if (date != null) {
                    val c = Calendar.getInstance().apply { time = date }
                    if (c.get(Calendar.YEAR) == todayYear) {
                        yearSales += b.grandTotal
                        if (c.get(Calendar.MONTH) == todayMonth) {
                            monthSales += b.grandTotal
                        }
                        if (c.get(Calendar.DAY_OF_YEAR) == todayDay) {
                            todaySales += b.grandTotal
                        }
                    }
                }
            }
        }

        DashboardMetrics(
            todaySales = todaySales,
            monthSales = monthSales,
            yearSales = yearSales,
            totalSales = totalSales,
            estimatedProfit = estimatedProfit,
            totalBills = billList.size,
            pendingApprovalCount = pendingApproval,
            pendingPriceCount = pendingList.count { it.status == "PENDING" },
            completedBillsCount = completed,
            totalProducts = prodList.size,
            lowStockCount = prodList.count { it.stockQuantity <= it.minStockAlert },
            activeStaffCount = staffMembers.count { it.status == "ACTIVE" },
            totalUdhaar = customerList.sumOf { it.udhaarBalance }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DashboardMetrics())

    // AI States
    private val _voiceParseState = MutableStateFlow<UiState<List<ParsedVoiceItem>>>(UiState.Idle)
    val voiceParseState: StateFlow<UiState<List<ParsedVoiceItem>>> = _voiceParseState.asStateFlow()

    private val _aiSuggestions = MutableStateFlow<List<Product>>(emptyList())
    val aiSuggestions: StateFlow<List<Product>> = _aiSuggestions.asStateFlow()

    private val _aiReportState = MutableStateFlow<UiState<AiBusinessReport>>(UiState.Idle)
    val aiReportState: StateFlow<UiState<AiBusinessReport>> = _aiReportState.asStateFlow()

    private val _aiBillAuditState = MutableStateFlow<UiState<AiBillAuditResult>>(UiState.Idle)
    val aiBillAuditState: StateFlow<UiState<AiBillAuditResult>> = _aiBillAuditState.asStateFlow()

    private val _aiChatMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiChatMessages: StateFlow<List<AiChatMessage>> = _aiChatMessages.asStateFlow()

    private val _aiStreamingReply = MutableStateFlow("")
    val aiStreamingReply: StateFlow<String> = _aiStreamingReply.asStateFlow()

    private val _aiChatLoading = MutableStateFlow(false)
    val aiChatLoading: StateFlow<Boolean> = _aiChatLoading.asStateFlow()

    private val _aiChatError = MutableStateFlow<String?>(null)
    val aiChatError: StateFlow<String?> = _aiChatError.asStateFlow()

    init {
        if (currentUserEmail.isNotBlank()) {
            viewModelScope.launch {
                repository.joinInvitedShops(currentUserEmail)
            }
        }
    }

    fun refreshShopAccess() {
        if (currentUserEmail.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.joinInvitedShops(currentUserEmail)
                .onSuccess { count ->
                    if (count > 0) emitMessage("Shop access connected!")
                    else emitMessage("No invited shop found yet for $currentUserEmail.")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not check access") }
            _isBusy.value = false
        }
    }

    fun observeBillVersions(billId: String): Flow<List<BillVersion>> {
        val shop = activeShop.value ?: return flowOf(emptyList())
        return repository.observeBillVersions(shop.id, billId).catch { emit(emptyList()) }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch { prefs.setLanguage(lang) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setActiveRole(role: UserRole) {
        if (!isCurrentUserAdmin.value && role != UserRole.STAFF) {
            emitMessage("Only Shop Admin/Owner can access ${role.labelEn} panel.")
            return
        }
        viewModelScope.launch { prefs.setActiveRole(role) }
    }

    fun selectShop(shopId: String) {
        _selectedShopIdOverride.value = shopId
        viewModelScope.launch { prefs.setActiveShopId(shopId) }
    }

    fun setActiveStaffOperator(name: String) {
        viewModelScope.launch { prefs.setActiveStaffName(name) }
    }

    fun emitMessage(msg: String) {
        _snackbarMessages.tryEmit(msg)
    }

    fun createShop(
        shopName: String,
        branchName: String,
        address: String,
        phone: String,
        gstin: String,
        taxPercent: Double,
        includeStarterCatalog: Boolean,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.createShop(shopName, branchName, address, phone, gstin, taxPercent, includeStarterCatalog)
                .onSuccess { shopId ->
                    selectShop(shopId)
                    emitMessage("Shop \"$shopName\" is ready!")
                    onComplete()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to create shop") }
            _isBusy.value = false
        }
    }

    fun updateShopSettings(
        shopName: String,
        branchName: String,
        address: String,
        phone: String,
        gstin: String,
        taxPercent: Double
    ) {
        val shop = activeShop.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateShopSettings(shop, shopName, branchName, address, phone, gstin, taxPercent)
                .onSuccess { emitMessage("Shop settings saved.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to save settings") }
            _isBusy.value = false
        }
    }

    fun saveCategory(id: String?, nameEn: String, nameHi: String, sortOrder: Long) {
        val shop = activeShop.value ?: return
        viewModelScope.launch {
            repository.saveCategory(shop, id, nameEn, nameHi, sortOrder)
                .onSuccess { emitMessage("Category saved.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not save category") }
        }
    }

    fun deleteCategory(categoryId: String) {
        val shop = activeShop.value ?: return
        viewModelScope.launch {
            repository.deleteCategory(shop.id, categoryId)
                .onSuccess { emitMessage("Category deleted.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not delete category") }
        }
    }

    fun saveProduct(
        existingId: String?,
        name: String,
        nameHi: String,
        categoryId: String,
        categoryName: String,
        sku: String,
        purchasePrice: Double,
        sellingPrice: Double,
        unit: String,
        stockQuantity: Double,
        minStockAlert: Double,
        status: ProductStatus,
        imageUri: String?,
        onDone: () -> Unit = {}
    ) {
        val shop = activeShop.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveProduct(
                shop, existingId, name, nameHi, categoryId, categoryName, sku,
                purchasePrice, sellingPrice, unit, stockQuantity, minStockAlert,
                status, imageUri, activeStaffOperatorName.value
            )
                .onSuccess {
                    emitMessage("Product saved.")
                    onDone()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not save product") }
            _isBusy.value = false
        }
    }

    fun deleteProduct(product: Product) {
        val shop = activeShop.value ?: return
        viewModelScope.launch {
            repository.deleteProduct(shop, product.id, product.name, activeStaffOperatorName.value)
                .onSuccess { emitMessage("Product removed.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Delete failed") }
        }
    }

    fun saveCustomer(existingId: String?, name: String, mobile: String, notes: String?) {
        val shop = activeShop.value ?: return
        viewModelScope.launch {
            repository.saveCustomer(shop, existingId, name, mobile, notes)
                .onSuccess { emitMessage("Customer saved.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not save customer") }
        }
    }

    fun settleCustomerUdhaar(customer: Customer, amount: Double) {
        val shop = activeShop.value ?: return
        viewModelScope.launch {
            repository.recordUdhaarSettlement(shop, customer, amount, activeStaffOperatorName.value)
                .onSuccess { emitMessage("Udhaar payment recorded.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Payment failed") }
        }
    }

    fun saveStaffMember(
        existingId: String?,
        name: String,
        mobile: String,
        username: String,
        email: String?,
        role: UserRole,
        permissions: List<String>,
        status: String
    ) {
        val shop = activeShop.value ?: return
        viewModelScope.launch {
            repository.saveStaffMember(
                shop, existingId, name, mobile, username, email,
                role, permissions, status, activeStaffOperatorName.value
            )
                .onSuccess { emitMessage("Staff profile saved.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not save staff") }
        }
    }

    fun deleteStaffMember(staff: StaffMember) {
        val shop = activeShop.value ?: return
        viewModelScope.launch {
            repository.deleteStaffMember(shop, staff.id, staff.name, activeStaffOperatorName.value)
                .onSuccess { emitMessage("Staff member removed.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not remove staff") }
        }
    }

    fun submitBillRequest(
        existingCustomerId: String,
        customerName: String,
        customerMobile: String,
        items: List<BillLineItem>,
        staffNotes: String,
        onSubmitted: (String) -> Unit
    ) {
        val shop = activeShop.value ?: return
        val operatorName = activeStaffOperatorName.value
        val matchedStaff = staffList.value.firstOrNull { it.name.equals(operatorName, ignoreCase = true) }
        val nextSeq = bills.value.size + 1
        viewModelScope.launch {
            _isBusy.value = true
            repository.submitBillRequest(
                shop = shop,
                existingCustomerId = existingCustomerId,
                customerName = customerName,
                customerMobile = customerMobile,
                staffId = matchedStaff?.id.orEmpty(),
                staffName = operatorName,
                items = items,
                staffNotes = staffNotes,
                nextBillSequence = nextSeq
            )
                .onSuccess { billNo ->
                    emitMessage("Bill $billNo sent for Admin Approval!")
                    onSubmitted(billNo)
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to submit bill") }
            _isBusy.value = false
        }
    }

    fun resolvePendingPrice(
        request: PendingPriceRequest,
        rate: Double,
        createNewProduct: Boolean,
        linkedProduct: Product?,
        purchasePrice: Double,
        categoryId: String,
        categoryName: String,
        onDone: () -> Unit = {}
    ) {
        val shop = activeShop.value ?: return
        val bill = bills.value.firstOrNull { it.id == request.billId } ?: run {
            emitMessage("Parent bill not found.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.resolvePendingPrice(
                shop, request, bill, rate, createNewProduct, linkedProduct,
                purchasePrice, categoryId, categoryName, activeStaffOperatorName.value
            )
                .onSuccess {
                    emitMessage("Price ₹$rate saved and bill updated!")
                    onDone()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not resolve price") }
            _isBusy.value = false
        }
    }

    fun approveOrReviseBill(
        bill: Bill,
        editedItems: List<BillLineItem>,
        discount: Double,
        taxPercent: Double,
        adminNotes: String,
        paymentMethod: PaymentMethod,
        paymentStatus: PaymentStatus,
        paidAmount: Double,
        onApproved: () -> Unit = {}
    ) {
        val shop = activeShop.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.approveOrReviseBill(
                shop = shop,
                bill = bill,
                editedItems = editedItems,
                discount = discount,
                taxPercent = taxPercent,
                adminNotes = adminNotes,
                paymentMethod = paymentMethod,
                paymentStatus = paymentStatus,
                paidAmount = paidAmount,
                products = products.value,
                customers = customers.value,
                staffList = staffList.value,
                actorName = activeStaffOperatorName.value
            )
                .onSuccess {
                    emitMessage("Bill ${bill.billNumber} approved & sent to Staff!")
                    onApproved()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Approval failed") }
            _isBusy.value = false
        }
    }

    fun rejectOrReturnBill(bill: Bill, status: BillStatus, reason: String, onDone: () -> Unit = {}) {
        val shop = activeShop.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.rejectOrReturnBill(shop, bill, status, reason, activeStaffOperatorName.value)
                .onSuccess {
                    emitMessage("Bill ${bill.billNumber} marked ${status.labelEn}.")
                    onDone()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Action failed") }
            _isBusy.value = false
        }
    }

    fun updateBillPayment(
        bill: Bill,
        method: PaymentMethod,
        status: PaymentStatus,
        paidAmount: Double
    ) {
        val shop = activeShop.value ?: return
        val customer = customers.value.firstOrNull { it.id == bill.customerId }
        viewModelScope.launch {
            repository.updateBillPayment(shop, bill, method, status, paidAmount, customer, activeStaffOperatorName.value)
                .onSuccess { emitMessage("Payment recorded.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Payment update failed") }
        }
    }

    fun markNotificationRead(notificationId: String) {
        val shop = activeShop.value ?: return
        viewModelScope.launch {
            repository.markNotificationRead(shop.id, notificationId)
        }
    }

    // --- Bilingual Smart Search (Hindi + English + Keywords) ---
    fun searchCatalog(query: String): List<Product> {
        val q = query.trim().lowercase()
        val all = products.value.filter { ProductStatus.fromRaw(it.status) != ProductStatus.INACTIVE }
        if (q.isBlank()) return all
        return all.filter { p ->
            p.name.lowercase().contains(q) ||
                p.nameHi.lowercase().contains(q) ||
                p.categoryName.lowercase().contains(q) ||
                p.sku.lowercase().contains(q) ||
                p.searchKeywords.any { it.lowercase().contains(q) }
        }
    }

    // --- AI Features via Firebase AI Logic ---
    fun parseSpokenOrderWithAi(spokenText: String) {
        viewModelScope.launch {
            _voiceParseState.value = UiState.Loading
            aiService.parseVoiceOrder(spokenText, products.value)
                .onSuccess { items ->
                    if (items.isEmpty()) {
                        _voiceParseState.value = UiState.Error("No items could be recognized. Please try again.")
                    } else {
                        _voiceParseState.value = UiState.Success(items)
                    }
                }
                .onFailure { e ->
                    _voiceParseState.value = UiState.Error(e.localizedMessage ?: "AI voice parsing failed")
                }
        }
    }

    fun clearVoiceParseState() {
        _voiceParseState.value = UiState.Idle
    }

    fun fetchSmartSuggestions(currentItems: List<BillLineItem>) {
        if (currentItems.isEmpty() || products.value.size < 3) return
        viewModelScope.launch {
            aiService.suggestComplementaryProducts(
                currentItems.map { it.productName },
                products.value
            ).onSuccess { list ->
                val existingIds = currentItems.map { it.productId }.toSet()
                _aiSuggestions.value = list.filter { it.id !in existingIds }
            }
        }
    }

    fun generateAiBusinessReport() {
        viewModelScope.launch {
            _aiReportState.value = UiState.Loading
            aiService.generateBusinessReport(
                bills = bills.value,
                products = products.value,
                customers = customers.value,
                staff = staffList.value,
                language = language.value
            )
                .onSuccess { _aiReportState.value = UiState.Success(it) }
                .onFailure { e ->
                    _aiReportState.value = UiState.Error(e.localizedMessage ?: "Failed to generate AI report")
                }
        }
    }

    fun auditBillWithAi(bill: Bill, editedItems: List<BillLineItem>, discount: Double, taxPercent: Double) {
        viewModelScope.launch {
            _aiBillAuditState.value = UiState.Loading
            aiService.auditBillForMistakes(
                bill = bill,
                editedItems = editedItems,
                discount = discount,
                taxPercent = taxPercent,
                catalog = products.value,
                language = language.value
            )
                .onSuccess { _aiBillAuditState.value = UiState.Success(it) }
                .onFailure { e ->
                    _aiBillAuditState.value = UiState.Error(e.localizedMessage ?: "AI bill check failed")
                }
        }
    }

    fun clearBillAudit() {
        _aiBillAuditState.value = UiState.Idle
    }

    fun askAiAssistant(question: String) {
        val clean = question.trim()
        val shop = activeShop.value ?: return
        if (clean.isBlank() || _aiChatLoading.value) return

        val historyBefore = _aiChatMessages.value
        val userMsg = AiChatMessage(id = UUID.randomUUID().toString(), isUser = true, text = clean)
        _aiChatMessages.value = historyBefore + userMsg
        _aiChatError.value = null
        _aiStreamingReply.value = ""
        _aiChatLoading.value = true

        viewModelScope.launch {
            var latestReply = ""
            try {
                aiService.streamShopAssistantAnswer(
                    question = clean,
                    history = historyBefore,
                    shop = shop,
                    bills = bills.value,
                    products = products.value,
                    customers = customers.value,
                    pendingPrices = pendingPrices.value,
                    staff = staffList.value,
                    language = language.value
                ).collect { partial ->
                    latestReply = partial
                    _aiStreamingReply.value = partial
                }
                if (latestReply.isNotBlank()) {
                    _aiChatMessages.value = _aiChatMessages.value + AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = latestReply
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Assistant chat failed", e)
                _aiChatError.value = e.localizedMessage ?: "AI assistant could not respond. Please retry."
            } finally {
                _aiStreamingReply.value = ""
                _aiChatLoading.value = false
            }
        }
    }

    fun clearAiChat() {
        _aiChatMessages.value = emptyList()
        _aiStreamingReply.value = ""
        _aiChatError.value = null
    }
}
