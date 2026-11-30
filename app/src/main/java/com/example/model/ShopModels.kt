package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val labelEn: String, val labelHi: String) {
    ADMIN("Admin", "एडमिन"),
    STAFF("Shop Staff", "स्टाफ"),
    OWNER("Owner", "मालिक");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: STAFF
    }
}

enum class ProductStatus(val labelEn: String, val labelHi: String) {
    ACTIVE("Active", "सक्रिय"),
    INACTIVE("Inactive", "निष्क्रिय"),
    OUT_OF_STOCK("Out of Stock", "स्टॉक समाप्त");

    companion object {
        fun fromRaw(raw: String?): ProductStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class BillStatus(val labelEn: String, val labelHi: String) {
    PENDING_APPROVAL("Pending Approval", "अप्रूवल बाकी"),
    PENDING_PRICE("Pending Price", "कीमत बाकी"),
    APPROVED("Approved", "अप्रूव्ड"),
    REJECTED("Rejected", "अस्वीकृत"),
    CORRECTION_NEEDED("Needs Correction", "सुधार आवश्यक");

    companion object {
        fun fromRaw(raw: String?): BillStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_APPROVAL
    }
}

enum class PaymentMethod(val labelEn: String, val labelHi: String) {
    CASH("Cash", "नकद"),
    UPI("UPI", "यूपीआई"),
    CARD("Card", "कार्ड"),
    BANK_TRANSFER("Bank Transfer", "बैंक ट्रांसफर"),
    CREDIT_UDHAAR("Credit / Udhaar", "उधार");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

enum class PaymentStatus(val labelEn: String, val labelHi: String) {
    PAID("Paid", "भुगतान पूर्ण"),
    UNPAID("Unpaid", "बकाया"),
    PARTIAL("Partial", "आंशिक भुगतान");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: UNPAID
    }
}

enum class PendingPriceStatus {
    PENDING, APPROVED, REJECTED;

    companion object {
        fun fromRaw(raw: String?): PendingPriceStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class NotificationType {
    NEW_BILL_REQUEST,
    PRICE_PENDING,
    BILL_APPROVED,
    BILL_REJECTED,
    BILL_UPDATED,
    PAYMENT_RECEIVED,
    LOW_STOCK_ALERT;

    companion object {
        fun fromRaw(raw: String?): NotificationType =
            entries.firstOrNull { it.name == raw } ?: NEW_BILL_REQUEST
    }
}

enum class AppLanguage(val label: String) {
    HINDI("हिन्दी"),
    ENGLISH("English")
}

enum class AppThemeMode(val labelEn: String, val labelHi: String) {
    SYSTEM("System", "सिस्टम"),
    LIGHT("Light", "लाइट"),
    DARK("Dark", "डार्क")
}

enum class PaperSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4 Paper", 595, 842),
    THERMAL_80MM("80mm Thermal", 226, 700),
    THERMAL_58MM("58mm Thermal", 164, 650)
}

@Keep
@IgnoreExtraProperties
data class Shop(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val adminUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val staffEmails: List<String> = emptyList(),
    val shopName: String = "",
    val branchName: String = "Main Branch",
    val address: String = "",
    val phone: String = "",
    val gstin: String = "",
    val taxPercent: Double = 0.0,
    val logoUrl: String? = null,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Category(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val nameEn: String = "",
    val nameHi: String = "",
    val iconName: String = "Category",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun displayName(lang: AppLanguage): String =
        if (lang == AppLanguage.HINDI && nameHi.isNotBlank()) nameHi else nameEn
}

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val nameHi: String = "",
    val searchKeywords: List<String> = emptyList(),
    val categoryId: String = "",
    val categoryName: String = "",
    val sku: String = "",
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val unit: String = "KG",
    val stockQuantity: Double = 0.0,
    val minStockAlert: Double = 5.0,
    val status: String = ProductStatus.ACTIVE.name,
    val imageUri: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val productStatus: ProductStatus get() = ProductStatus.fromRaw(status)
    val lowStock: Boolean get() = stockQuantity <= minStockAlert
    fun displayName(lang: AppLanguage): String =
        if (lang == AppLanguage.HINDI && nameHi.isNotBlank()) "$nameHi ($name)" else name
}

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val mobile: String = "",
    val totalPurchases: Long = 0L,
    val totalAmountSpent: Double = 0.0,
    val udhaarBalance: Double = 0.0,
    val notes: String? = null,
    val lastPurchaseAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val mobile: String = "",
    val username: String = "",
    val email: String? = null,
    val photoUri: String? = null,
    val role: String = UserRole.STAFF.name,
    val permissions: List<String> = listOf("CREATE_BILL", "VIEW_HISTORY", "RECORD_PAYMENT"),
    val status: String = "ACTIVE",
    val billsCreatedCount: Long = 0L,
    val totalSalesAmount: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val userRole: UserRole get() = UserRole.fromRaw(role)
    val activeMember: Boolean get() = status == "ACTIVE"
}

@Keep
@IgnoreExtraProperties
data class BillLineItem(
    val lineId: String = "",
    val productId: String = "",
    val productName: String = "",
    val unit: String = "KG",
    val quantity: Double = 1.0,
    val rate: Double = 0.0,
    val purchasePrice: Double = 0.0,
    val amount: Double = 0.0,
    val priceResolved: Boolean = false,
    val notes: String = ""
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "lineId" to lineId,
        "productId" to productId,
        "productName" to productName,
        "unit" to unit,
        "quantity" to quantity,
        "rate" to rate,
        "purchasePrice" to purchasePrice,
        "amount" to amount,
        "priceResolved" to priceResolved,
        "notes" to notes
    )
}

@Keep
@IgnoreExtraProperties
data class Bill(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val createdByUid: String = "",
    val billNumber: String = "",
    val version: Long = 1L,
    val customerId: String = "",
    val customerName: String = "",
    val customerMobile: String = "",
    val staffId: String = "",
    val staffName: String = "",
    val items: List<BillLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val discount: Double = 0.0,
    val taxPercent: Double = 0.0,
    val taxAmount: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paidAmount: Double = 0.0,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val paymentStatus: String = PaymentStatus.UNPAID.name,
    val status: String = BillStatus.PENDING_APPROVAL.name,
    val hasPendingPrices: Boolean = false,
    val adminNotes: String = "",
    val staffNotes: String = "",
    val approvedBy: String? = null,
    val approvedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val billStatus: BillStatus get() = BillStatus.fromRaw(status)
    val methodEnum: PaymentMethod get() = PaymentMethod.fromRaw(paymentMethod)
    val paymentStatusEnum: PaymentStatus get() = PaymentStatus.fromRaw(paymentStatus)
    val balanceDue: Double get() = (grandTotal - paidAmount).coerceAtLeast(0.0)
}

@Keep
@IgnoreExtraProperties
data class BillVersion(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val billId: String = "",
    val memberUids: List<String> = emptyList(),
    val version: Long = 1L,
    val billNumber: String = "",
    val customerName: String = "",
    val staffName: String = "",
    val items: List<BillLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val discount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val grandTotal: Double = 0.0,
    val status: String = "",
    val adminNotes: String = "",
    val editedByName: String = "",
    val changeSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PendingPriceRequest(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val requestedByUid: String = "",
    val billId: String = "",
    val billNumber: String = "",
    val lineId: String = "",
    val productName: String = "",
    val quantity: Double = 1.0,
    val unit: String = "KG",
    val staffName: String = "",
    val resolvedPrice: Double = 0.0,
    val linkedProductId: String = "",
    val status: String = PendingPriceStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val requestStatus: PendingPriceStatus get() = PendingPriceStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class ShopNotification(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val memberUids: List<String> = emptyList(),
    val type: String = NotificationType.NEW_BILL_REQUEST.name,
    val targetRole: String = "ALL",
    val title: String = "",
    val message: String = "",
    val billId: String = "",
    val billNumber: String = "",
    val customerName: String = "",
    val amount: Double = 0.0,
    val readStatus: String = "UNREAD",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val notificationType: NotificationType get() = NotificationType.fromRaw(type)
    val unread: Boolean get() = readStatus == "UNREAD"
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val memberUids: List<String> = emptyList(),
    val actorUid: String = "",
    val actorName: String = "",
    val actorRole: String = UserRole.STAFF.name,
    val actionType: String = "",
    val summary: String = "",
    val targetId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
