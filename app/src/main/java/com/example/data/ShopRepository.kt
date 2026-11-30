package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ShopRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing Smart Shop.")

    private fun <T> observeMemberCollection(
        path: String,
        clazz: Class<T>,
        queryBuilder: (String) -> com.google.firebase.firestore.Query
    ): Flow<List<T>> = flow {
        val uid = requireUid()
        emitAll(
            queryBuilder(uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreErr == null && error is CancellationException) throw error
                    val toLog = firestoreErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeShops(): Flow<List<Shop>> =
        observeMemberCollection("shops", Shop::class.java) { uid ->
            val email = auth.currentUser?.email
            if (AdminConfig.isAuthorizedAdmin(email)) {
                db.collection("shops")
            } else {
                db.collection("shops").whereArrayContains("memberUids", uid)
            }
        }.map { list -> list.sortedBy { it.createdAt?.seconds ?: 0L } }

    fun observeCategories(shopId: String): Flow<List<Category>> =
        observeMemberCollection("shops/$shopId/categories", Category::class.java) { _ ->
            db.collection("shops").document(shopId).collection("categories")
        }.map { list -> list.sortedBy { it.sortOrder } }

    fun observeProducts(shopId: String): Flow<List<Product>> =
        observeMemberCollection("shops/$shopId/products", Product::class.java) { _ ->
            db.collection("shops").document(shopId).collection("products")
        }.map { list -> list.sortedBy { it.name.lowercase() } }

    fun observeCustomers(shopId: String): Flow<List<Customer>> =
        observeMemberCollection("shops/$shopId/customers", Customer::class.java) { _ ->
            db.collection("shops").document(shopId).collection("customers")
        }.map { list -> list.sortedByDescending { it.updatedAt?.seconds ?: 0L } }

    fun observeStaff(shopId: String): Flow<List<StaffMember>> =
        observeMemberCollection("shops/$shopId/staff", StaffMember::class.java) { _ ->
            db.collection("shops").document(shopId).collection("staff")
        }.map { list -> list.sortedBy { it.name.lowercase() } }

    fun observeBills(shopId: String): Flow<List<Bill>> =
        observeMemberCollection("shops/$shopId/bills", Bill::class.java) { _ ->
            db.collection("shops").document(shopId).collection("bills")
        }.map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }

    fun observeBillVersions(shopId: String, billId: String): Flow<List<BillVersion>> =
        observeMemberCollection("shops/$shopId/bills/$billId/versions", BillVersion::class.java) { _ ->
            db.collection("shops").document(shopId).collection("bills")
                .document(billId).collection("versions")
        }.map { list -> list.sortedByDescending { it.version } }

    fun observePendingPrices(shopId: String): Flow<List<PendingPriceRequest>> =
        observeMemberCollection("shops/$shopId/pendingPrices", PendingPriceRequest::class.java) { _ ->
            db.collection("shops").document(shopId).collection("pendingPrices")
        }.map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }

    fun observeNotifications(shopId: String): Flow<List<ShopNotification>> =
        observeMemberCollection("shops/$shopId/notifications", ShopNotification::class.java) { _ ->
            db.collection("shops").document(shopId).collection("notifications")
        }.map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }

    fun observeActivityLogs(shopId: String): Flow<List<ActivityLog>> =
        observeMemberCollection("shops/$shopId/activityLogs", ActivityLog::class.java) { _ ->
            db.collection("shops").document(shopId).collection("activityLogs")
        }.map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }

    suspend fun joinInvitedShops(email: String): Result<Int> {
        if (email.isBlank()) return Result.success(0)
        return try {
            val uid = requireUid()
            val normalized = email.trim().lowercase()
            val snap = if (AdminConfig.isAuthorizedAdmin(normalized)) {
                db.collection("shops").get().await()
            } else {
                db.collection("shops")
                    .whereArrayContains("staffEmails", normalized)
                    .get()
                    .await()
            }
            var joined = 0
            for (doc in snap.documents) {
                val members = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                val admins = (doc.get("adminUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                if (AdminConfig.isAuthorizedAdmin(normalized)) {
                    val updates = mutableMapOf<String, Any>()
                    if (uid !in members && members.size < 30) updates["memberUids"] = members + uid
                    if (uid !in admins && admins.size < 10) updates["adminUids"] = admins + uid
                    if (updates.isNotEmpty()) {
                        updates["updatedAt"] = FieldValue.serverTimestamp()
                        doc.reference.update(updates).await()
                        joined++
                    }
                } else if (uid !in members && members.size < 30) {
                    doc.reference.update(
                        mapOf(
                            "memberUids" to (members + uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    joined++
                }
            }
            Result.success(joined)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "shops")
            Result.failure(e)
        }
    }

    suspend fun createShop(
        shopName: String,
        branchName: String,
        address: String,
        phone: String,
        gstin: String,
        taxPercent: Double,
        includeStarterCatalog: Boolean
    ): Result<String> {
        val path = "shops"
        return try {
            val uid = requireUid()
            val email = auth.currentUser?.email.orEmpty()
            require(AdminConfig.isAuthorizedAdmin(email)) {
                "Only authorized Admins (daroo9009@gmail.com, buildolive4@gmail.com) can create a shop."
            }
            val displayName = auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Shop Admin"
            val trimmedName = shopName.trim().take(100)
            require(trimmedName.isNotBlank()) { "Shop name is required" }

            val shopRef = db.collection("shops").document()
            val shopId = shopRef.id
            val members = listOf(uid)

            val shopPayload = mapOf(
                "ownerUid" to uid,
                "ownerEmail" to email.take(200),
                "adminUids" to listOf(uid),
                "memberUids" to members,
                "staffEmails" to emptyList<String>(),
                "shopName" to trimmedName,
                "branchName" to branchName.trim().ifBlank { "Main Branch" }.take(80),
                "address" to address.trim().take(250),
                "phone" to phone.trim().take(30),
                "gstin" to gstin.trim().uppercase().take(30),
                "taxPercent" to taxPercent.coerceIn(0.0, 50.0),
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            shopRef.set(shopPayload).await()

            // Create Admin as initial staff profile
            val staffRef = shopRef.collection("staff").document()
            staffRef.set(
                mapOf(
                    "shopId" to shopId,
                    "ownerUid" to uid,
                    "memberUids" to members,
                    "name" to displayName.take(100),
                    "mobile" to phone.trim().take(20),
                    "username" to "admin",
                    "email" to email.take(200),
                    "role" to UserRole.ADMIN.name,
                    "permissions" to listOf("ALL_ADMIN", "CREATE_BILL", "APPROVE_BILL", "MANAGE_PRODUCTS", "VIEW_REPORTS"),
                    "status" to "ACTIVE",
                    "billsCreatedCount" to 0L,
                    "totalSalesAmount" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (includeStarterCatalog) {
                seedStarterCatalog(shopId, uid, members)
            }

            logActivityInternal(
                shopId = shopId,
                memberUids = members,
                actorName = displayName,
                actorRole = UserRole.ADMIN,
                actionType = "SHOP_CREATED",
                summary = "Created shop $trimmedName (${branchName.ifBlank { "Main Branch" }})",
                targetId = shopId
            )

            Result.success(shopId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun seedStarterCatalog(shopId: String, uid: String, members: List<String>) {
        val batch = db.batch()
        val shopRef = db.collection("shops").document(shopId)

        val starterCategories = listOf(
            Triple("cat_grains", "Flour & Grains", "आटा और अनाज"),
            Triple("cat_pulses", "Pulses & Dal", "दालें"),
            Triple("cat_rice", "Rice", "चावल"),
            Triple("cat_oils", "Oil & Ghee", "तेल और घी"),
            Triple("cat_spices", "Spices", "मसाले"),
            Triple("cat_sugar", "Sugar & Salt", "चीनी और नमक"),
            Triple("cat_dryfruits", "Dry Fruits", "ड्राई फ्रूट्स"),
            Triple("cat_household", "Household", "घरेलू सामान"),
            Triple("cat_other", "Other Items", "अन्य सामान")
        )

        starterCategories.forEachIndexed { idx, (catId, en, hi) ->
            batch.set(
                shopRef.collection("categories").document(catId),
                mapOf(
                    "shopId" to shopId,
                    "ownerUid" to uid,
                    "memberUids" to members,
                    "nameEn" to en,
                    "nameHi" to hi,
                    "iconName" to "Category",
                    "sortOrder" to (idx + 1).toLong(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        data class SeedProd(
            val name: String,
            val nameHi: String,
            val keywords: List<String>,
            val catId: String,
            val catName: String,
            val sku: String,
            val cost: Double,
            val sell: Double,
            val unit: String,
            val stock: Double
        )

        val starterProducts = listOf(
            SeedProd("Wheat Flour (Gehu Atta)", "गेहूं आटा", listOf("atta", "aata", "gehu", "wheat", "आटा", "गेहूं"), "cat_grains", "Flour & Grains", "GRN-001", 30.0, 35.0, "KG", 120.0),
            SeedProd("Chakki Fresh Atta", "चक्की आटा", listOf("atta", "chakki", "aata", "आटा", "चक्की"), "cat_grains", "Flour & Grains", "GRN-002", 33.0, 38.0, "KG", 85.0),
            SeedProd("Multigrain Atta", "मल्टीग्रेन आटा", listOf("atta", "multigrain", "aata", "आटा", "मल्टीग्रेन"), "cat_grains", "Flour & Grains", "GRN-003", 46.0, 55.0, "KG", 40.0),
            SeedProd("Basmati Rice", "बासमती चावल", listOf("rice", "chawal", "basmati", "चावल"), "cat_rice", "Rice", "RIC-001", 52.0, 60.0, "KG", 150.0),
            SeedProd("Toor / Arhar Dal", "अरहर दाल", listOf("dal", "daal", "toor", "arhar", "दाल"), "cat_pulses", "Pulses & Dal", "DAL-001", 86.0, 100.0, "KG", 70.0),
            SeedProd("Refined Sugar", "चीनी", listOf("sugar", "chini", "cheeni", "चीनी"), "cat_sugar", "Sugar & Salt", "SUG-001", 40.0, 45.0, "KG", 90.0),
            SeedProd("Iodized Salt", "नमक", listOf("salt", "namak", "नमक"), "cat_sugar", "Sugar & Salt", "SLT-001", 20.0, 25.0, "KG", 60.0),
            SeedProd("Turmeric Powder", "हल्दी पाउडर", listOf("haldi", "turmeric", "masala", "हल्दी"), "cat_spices", "Spices", "SPC-001", 155.0, 190.0, "KG", 18.0),
            SeedProd("Pure Desi Ghee", "देसी घी", listOf("ghee", "desi", "oil", "घी"), "cat_oils", "Oil & Ghee", "OIL-001", 540.0, 620.0, "Liter", 12.0),
            SeedProd("Almonds (Badam)", "बादाम", listOf("badam", "almond", "dryfruit", "बादाम"), "cat_dryfruits", "Dry Fruits", "DRY-001", 680.0, 780.0, "KG", 8.0)
        )

        starterProducts.forEach { p ->
            batch.set(
                shopRef.collection("products").document(),
                mapOf(
                    "shopId" to shopId,
                    "ownerUid" to uid,
                    "memberUids" to members,
                    "name" to p.name,
                    "nameHi" to p.nameHi,
                    "searchKeywords" to p.keywords,
                    "categoryId" to p.catId,
                    "categoryName" to p.catName,
                    "sku" to p.sku,
                    "purchasePrice" to p.cost,
                    "sellingPrice" to p.sell,
                    "unit" to p.unit,
                    "stockQuantity" to p.stock,
                    "minStockAlert" to 10.0,
                    "status" to ProductStatus.ACTIVE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
    }

    suspend fun updateShopSettings(
        shop: Shop,
        shopName: String,
        branchName: String,
        address: String,
        phone: String,
        gstin: String,
        taxPercent: Double
    ): Result<Unit> {
        val path = "shops/${shop.id}"
        return try {
            requireUid()
            require(shop.id.isNotBlank())
            db.collection("shops").document(shop.id).update(
                mapOf(
                    "shopName" to shopName.trim().take(100),
                    "branchName" to branchName.trim().take(80),
                    "address" to address.trim().take(250),
                    "phone" to phone.trim().take(30),
                    "gstin" to gstin.trim().uppercase().take(30),
                    "taxPercent" to taxPercent.coerceIn(0.0, 50.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCategory(
        shop: Shop,
        categoryId: String?,
        nameEn: String,
        nameHi: String,
        sortOrder: Long
    ): Result<Unit> {
        val colPath = "shops/${shop.id}/categories"
        return try {
            val uid = requireUid()
            require(nameEn.isNotBlank()) { "Category name is required" }
            val col = db.collection("shops").document(shop.id).collection("categories")
            if (categoryId.isNullOrBlank()) {
                col.document().set(
                    mapOf(
                        "shopId" to shop.id,
                        "ownerUid" to shop.ownerUid,
                        "memberUids" to shop.memberUids,
                        "nameEn" to nameEn.trim().take(80),
                        "nameHi" to nameHi.trim().take(80),
                        "iconName" to "Category",
                        "sortOrder" to sortOrder.coerceIn(0L, 10000L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                col.document(categoryId).update(
                    mapOf(
                        "nameEn" to nameEn.trim().take(80),
                        "nameHi" to nameHi.trim().take(80),
                        "sortOrder" to sortOrder.coerceIn(0L, 10000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(shopId: String, categoryId: String): Result<Unit> {
        val path = "shops/$shopId/categories/$categoryId"
        return try {
            requireUid()
            db.collection("shops").document(shopId).collection("categories").document(categoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveProduct(
        shop: Shop,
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
        actorName: String
    ): Result<String> {
        val colPath = "shops/${shop.id}/products"
        return try {
            requireUid()
            val cleanName = name.trim().take(120)
            require(cleanName.isNotBlank()) { "Product name is required" }
            val keywords = buildList {
                addAll(cleanName.lowercase().split(Regex("[\\s/(),-]+")).filter { it.length >= 2 })
                addAll(nameHi.trim().split(Regex("[\\s/(),-]+")).filter { it.isNotBlank() })
                if (sku.isNotBlank()) add(sku.trim().lowercase())
            }.distinct().take(25)

            val col = db.collection("shops").document(shop.id).collection("products")
            val docId: String
            if (existingId.isNullOrBlank()) {
                val docRef = col.document()
                docId = docRef.id
                val payload = mutableMapOf<String, Any?>(
                    "shopId" to shop.id,
                    "ownerUid" to shop.ownerUid,
                    "memberUids" to shop.memberUids,
                    "name" to cleanName,
                    "nameHi" to nameHi.trim().take(120),
                    "searchKeywords" to keywords,
                    "categoryId" to categoryId.take(128),
                    "categoryName" to categoryName.take(80),
                    "sku" to sku.trim().ifBlank { "SKU-${docId.take(5).uppercase()}" }.take(60),
                    "purchasePrice" to purchasePrice.coerceAtLeast(0.0),
                    "sellingPrice" to sellingPrice.coerceAtLeast(0.0),
                    "unit" to unit.trim().ifBlank { "KG" }.take(20),
                    "stockQuantity" to stockQuantity.coerceAtLeast(0.0),
                    "minStockAlert" to minStockAlert.coerceAtLeast(0.0),
                    "status" to status.name,
                    "imageUri" to imageUri?.takeIf { it.isNotBlank() }?.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
                logActivityInternal(shop.id, shop.memberUids, actorName, UserRole.ADMIN, "PRODUCT_CREATED", "Added product $cleanName (₹$sellingPrice/$unit)", docId)
            } else {
                docId = existingId
                val updateMap = mutableMapOf<String, Any?>(
                    "name" to cleanName,
                    "nameHi" to nameHi.trim().take(120),
                    "searchKeywords" to keywords,
                    "categoryId" to categoryId.take(128),
                    "categoryName" to categoryName.take(80),
                    "sku" to sku.trim().take(60),
                    "purchasePrice" to purchasePrice.coerceAtLeast(0.0),
                    "sellingPrice" to sellingPrice.coerceAtLeast(0.0),
                    "unit" to unit.trim().ifBlank { "KG" }.take(20),
                    "stockQuantity" to stockQuantity.coerceAtLeast(0.0),
                    "minStockAlert" to minStockAlert.coerceAtLeast(0.0),
                    "status" to status.name,
                    "imageUri" to imageUri?.takeIf { it.isNotBlank() }?.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                col.document(existingId).update(updateMap).await()
                logActivityInternal(shop.id, shop.memberUids, actorName, UserRole.ADMIN, "PRODUCT_UPDATED", "Updated $cleanName — ₹$sellingPrice/$unit", existingId)
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(shop: Shop, productId: String, productName: String, actorName: String): Result<Unit> {
        val path = "shops/${shop.id}/products/$productId"
        return try {
            requireUid()
            db.collection("shops").document(shop.id).collection("products").document(productId).delete().await()
            logActivityInternal(shop.id, shop.memberUids, actorName, UserRole.ADMIN, "PRODUCT_DELETED", "Deleted product $productName", productId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCustomer(
        shop: Shop,
        existingId: String?,
        name: String,
        mobile: String,
        notes: String?
    ): Result<String> {
        val colPath = "shops/${shop.id}/customers"
        return try {
            requireUid()
            val cleanName = name.trim().take(100)
            require(cleanName.isNotBlank()) { "Customer name is required" }
            val col = db.collection("shops").document(shop.id).collection("customers")
            if (existingId.isNullOrBlank()) {
                val docRef = col.document()
                val payload = mutableMapOf<String, Any?>(
                    "shopId" to shop.id,
                    "ownerUid" to shop.ownerUid,
                    "memberUids" to shop.memberUids,
                    "name" to cleanName,
                    "mobile" to mobile.trim().take(20),
                    "totalPurchases" to 0L,
                    "totalAmountSpent" to 0.0,
                    "udhaarBalance" to 0.0,
                    "notes" to notes?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val updateMap = mutableMapOf<String, Any?>(
                    "name" to cleanName,
                    "mobile" to mobile.trim().take(20),
                    "notes" to notes?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                col.document(existingId).update(updateMap).await()
                Result.success(existingId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }

    suspend fun recordUdhaarSettlement(shop: Shop, customer: Customer, paidAmount: Double, actorName: String): Result<Unit> {
        val path = "shops/${shop.id}/customers/${customer.id}"
        return try {
            requireUid()
            require(paidAmount > 0.0) { "Payment amount must be positive" }
            val newBalance = (customer.udhaarBalance - paidAmount).coerceAtLeast(0.0)
            db.collection("shops").document(shop.id).collection("customers").document(customer.id).update(
                mapOf(
                    "udhaarBalance" to newBalance,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            createNotificationInternal(
                shop = shop,
                type = "PAYMENT_RECEIVED",
                targetRole = "ALL",
                title = "Udhaar Payment Received",
                message = "${customer.name} paid ₹${paidAmount.toLong()}. Remaining balance: ₹${newBalance.toLong()}",
                billId = "",
                billNumber = "",
                customerName = customer.name,
                amount = paidAmount
            )
            logActivityInternal(shop.id, shop.memberUids, actorName, UserRole.ADMIN, "UDHAAR_PAID", "Received ₹$paidAmount Udhaar from ${customer.name}", customer.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveStaffMember(
        shop: Shop,
        existingId: String?,
        name: String,
        mobile: String,
        username: String,
        email: String?,
        role: UserRole,
        permissions: List<String>,
        status: String,
        actorName: String
    ): Result<Unit> {
        val colPath = "shops/${shop.id}/staff"
        return try {
            requireUid()
            val cleanName = name.trim().take(100)
            val cleanUser = username.trim().ifBlank { cleanName.lowercase().replace(" ", "_") }.take(50)
            val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.take(200)
            require(cleanName.isNotBlank()) { "Staff name is required" }
            // Enforce strict 2-admin policy: non-authorized emails can only have STAFF role
            val effectiveRole = if (AdminConfig.isAuthorizedAdmin(cleanEmail)) role else UserRole.STAFF

            val col = db.collection("shops").document(shop.id).collection("staff")
            if (existingId.isNullOrBlank()) {
                val docRef = col.document()
                val payload = mutableMapOf<String, Any?>(
                    "shopId" to shop.id,
                    "ownerUid" to shop.ownerUid,
                    "memberUids" to shop.memberUids,
                    "name" to cleanName,
                    "mobile" to mobile.trim().take(20),
                    "username" to cleanUser,
                    "email" to cleanEmail,
                    "role" to effectiveRole.name,
                    "permissions" to permissions.take(15),
                    "status" to status,
                    "billsCreatedCount" to 0L,
                    "totalSalesAmount" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            } else {
                val updateMap = mutableMapOf<String, Any?>(
                    "name" to cleanName,
                    "mobile" to mobile.trim().take(20),
                    "username" to cleanUser,
                    "email" to cleanEmail,
                    "role" to effectiveRole.name,
                    "permissions" to permissions.take(15),
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                col.document(existingId).update(updateMap).await()
            }

            if (cleanEmail != null && cleanEmail !in shop.staffEmails && shop.staffEmails.size < 30) {
                db.collection("shops").document(shop.id).update(
                    mapOf(
                        "staffEmails" to (shop.staffEmails + cleanEmail),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            logActivityInternal(shop.id, shop.memberUids, actorName, UserRole.ADMIN, "STAFF_SAVED", "Saved staff member $cleanName (${role.name})", existingId ?: "")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStaffMember(shop: Shop, staffId: String, staffName: String, actorName: String): Result<Unit> {
        val path = "shops/${shop.id}/staff/$staffId"
        return try {
            requireUid()
            db.collection("shops").document(shop.id).collection("staff").document(staffId).delete().await()
            logActivityInternal(shop.id, shop.memberUids, actorName, UserRole.ADMIN, "STAFF_DELETED", "Removed staff $staffName", staffId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun submitBillRequest(
        shop: Shop,
        existingCustomerId: String,
        customerName: String,
        customerMobile: String,
        staffId: String,
        staffName: String,
        items: List<BillLineItem>,
        staffNotes: String,
        nextBillSequence: Int
    ): Result<String> {
        val colPath = "shops/${shop.id}/bills"
        return try {
            val uid = requireUid()
            require(items.isNotEmpty()) { "Add at least one item to submit a bill" }
            val cleanCustomer = customerName.trim().ifBlank { "Walk-in Customer" }.take(100)
            val cleanMobile = customerMobile.trim().take(20)

            // Upsert customer if new
            val customerId = if (existingCustomerId.isNotBlank()) {
                existingCustomerId
            } else {
                saveCustomer(shop, null, cleanCustomer, cleanMobile, null).getOrDefault("")
            }

            val normalizedItems = items.map { item ->
                val lineId = item.lineId.ifBlank { UUID.randomUUID().toString().take(8) }
                val amt = if (item.priceResolved) item.quantity * item.rate else 0.0
                item.copy(lineId = lineId, amount = amt)
            }
            val hasPending = normalizedItems.any { !it.priceResolved }
            val subtotal = normalizedItems.sumOf { it.amount }
            val taxAmount = if (shop.taxPercent > 0.0) (subtotal * shop.taxPercent / 100.0) else 0.0
            val grandTotal = subtotal + taxAmount
            val status = if (hasPending) BillStatus.PENDING_PRICE else BillStatus.PENDING_APPROVAL
            val billNumber = "BILL-${1000 + nextBillSequence}"

            val billRef = db.collection("shops").document(shop.id).collection("bills").document()
            val billId = billRef.id

            val billPayload = mapOf(
                "shopId" to shop.id,
                "ownerUid" to shop.ownerUid,
                "memberUids" to shop.memberUids,
                "createdByUid" to uid,
                "billNumber" to billNumber,
                "version" to 1L,
                "customerId" to customerId,
                "customerName" to cleanCustomer,
                "customerMobile" to cleanMobile,
                "staffId" to staffId,
                "staffName" to staffName.ifBlank { "Shop Staff" }.take(100),
                "items" to normalizedItems.map { it.toFirestoreMap() },
                "subtotal" to subtotal,
                "discount" to 0.0,
                "taxPercent" to shop.taxPercent,
                "taxAmount" to taxAmount,
                "grandTotal" to grandTotal,
                "paidAmount" to 0.0,
                "paymentMethod" to PaymentMethod.CASH.name,
                "paymentStatus" to PaymentStatus.UNPAID.name,
                "status" to status.name,
                "hasPendingPrices" to hasPending,
                "adminNotes" to "",
                "staffNotes" to staffNotes.trim().take(400),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            billRef.set(billPayload).await()

            // Create PendingPriceRequest entries for every unknown-price item
            val pendingItems = normalizedItems.filter { !it.priceResolved }
            for (pItem in pendingItems) {
                db.collection("shops").document(shop.id).collection("pendingPrices").document().set(
                    mapOf(
                        "shopId" to shop.id,
                        "ownerUid" to shop.ownerUid,
                        "memberUids" to shop.memberUids,
                        "requestedByUid" to uid,
                        "billId" to billId,
                        "billNumber" to billNumber,
                        "lineId" to pItem.lineId,
                        "productName" to pItem.productName.take(120),
                        "quantity" to pItem.quantity,
                        "unit" to pItem.unit.take(20),
                        "staffName" to staffName.ifBlank { "Shop Staff" }.take(100),
                        "resolvedPrice" to 0.0,
                        "linkedProductId" to "",
                        "status" to "PENDING",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            createNotificationInternal(
                shop = shop,
                type = if (hasPending) "PRICE_PENDING" else "NEW_BILL_REQUEST",
                targetRole = "ADMIN",
                title = if (hasPending) "Price Pending: $billNumber" else "New Bill Request: $billNumber",
                message = "$staffName submitted ${normalizedItems.size} items for $cleanCustomer" +
                    if (pendingItems.isNotEmpty()) " (${pendingItems.size} price pending)" else "",
                billId = billId,
                billNumber = billNumber,
                customerName = cleanCustomer,
                amount = grandTotal
            )

            logActivityInternal(
                shopId = shop.id,
                memberUids = shop.memberUids,
                actorName = staffName.ifBlank { "Staff" },
                actorRole = UserRole.STAFF,
                actionType = "BILL_SUBMITTED",
                summary = "Submitted $billNumber for $cleanCustomer (${normalizedItems.size} items)",
                targetId = billId
            )

            Result.success(billNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, colPath)
            Result.failure(e)
        }
    }

    suspend fun resolvePendingPrice(
        shop: Shop,
        request: PendingPriceRequest,
        bill: Bill,
        enteredRate: Double,
        createNewCatalogProduct: Boolean,
        linkedExistingProduct: Product?,
        purchasePriceForNew: Double,
        categoryIdForNew: String,
        categoryNameForNew: String,
        actorName: String
    ): Result<Unit> {
        val reqPath = "shops/${shop.id}/pendingPrices/${request.id}"
        return try {
            requireUid()
            require(enteredRate > 0.0) { "Rate must be greater than ₹0" }

            var finalProductId = linkedExistingProduct?.id ?: ""
            var finalProductName = linkedExistingProduct?.name ?: request.productName
            var finalPurchasePrice = linkedExistingProduct?.purchasePrice ?: purchasePriceForNew

            if (createNewCatalogProduct && linkedExistingProduct == null) {
                val createdId = saveProduct(
                    shop = shop,
                    existingId = null,
                    name = request.productName,
                    nameHi = request.productName,
                    categoryId = categoryIdForNew,
                    categoryName = categoryNameForNew,
                    sku = "",
                    purchasePrice = purchasePriceForNew,
                    sellingPrice = enteredRate,
                    unit = request.unit,
                    stockQuantity = 50.0,
                    minStockAlert = 5.0,
                    status = ProductStatus.ACTIVE,
                    imageUri = null,
                    actorName = actorName
                ).getOrDefault("")
                finalProductId = createdId
            }

            // Update pending price request
            db.collection("shops").document(shop.id).collection("pendingPrices").document(request.id).update(
                mapOf(
                    "resolvedPrice" to enteredRate,
                    "linkedProductId" to finalProductId,
                    "status" to "APPROVED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Update matching line item in Bill & recalculate totals
            val updatedItems = bill.items.map { item ->
                if (item.lineId == request.lineId || (!item.priceResolved && item.productName == request.productName)) {
                    item.copy(
                        productId = finalProductId.ifBlank { item.productId },
                        productName = finalProductName,
                        rate = enteredRate,
                        purchasePrice = finalPurchasePrice,
                        amount = item.quantity * enteredRate,
                        priceResolved = true
                    )
                } else item
            }
            val stillPending = updatedItems.any { !it.priceResolved }
            val subtotal = updatedItems.sumOf { it.amount }
            val taxable = (subtotal - bill.discount).coerceAtLeast(0.0)
            val taxAmt = taxable * bill.taxPercent / 100.0
            val grandTotal = taxable + taxAmt

            db.collection("shops").document(shop.id).collection("bills").document(bill.id).update(
                mapOf(
                    "items" to updatedItems.map { it.toFirestoreMap() },
                    "subtotal" to subtotal,
                    "taxAmount" to taxAmt,
                    "grandTotal" to grandTotal,
                    "hasPendingPrices" to stillPending,
                    "status" to if (stillPending) BillStatus.PENDING_PRICE.name else BillStatus.PENDING_APPROVAL.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logActivityInternal(
                shopId = shop.id,
                memberUids = shop.memberUids,
                actorName = actorName,
                actorRole = UserRole.ADMIN,
                actionType = "PRICE_RESOLVED",
                summary = "Set price ₹$enteredRate/${request.unit} for ${request.productName} on ${bill.billNumber}",
                targetId = bill.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, reqPath)
            Result.failure(e)
        }
    }

    suspend fun approveOrReviseBill(
        shop: Shop,
        bill: Bill,
        editedItems: List<BillLineItem>,
        discount: Double,
        taxPercent: Double,
        adminNotes: String,
        paymentMethod: PaymentMethod,
        paymentStatus: PaymentStatus,
        paidAmount: Double,
        products: List<Product>,
        customers: List<Customer>,
        staffList: List<StaffMember>,
        actorName: String
    ): Result<Unit> {
        val path = "shops/${shop.id}/bills/${bill.id}"
        return try {
            requireUid()
            require(editedItems.isNotEmpty()) { "Bill must contain at least one item" }
            require(editedItems.all { it.priceResolved && it.rate > 0.0 }) {
                "All item prices must be set before approving the bill."
            }

            val wasAlreadyApproved = BillStatus.fromRaw(bill.status) == BillStatus.APPROVED
            val newVersion = if (wasAlreadyApproved) bill.version + 1L else bill.version
            val recalcItems = editedItems.map { it.copy(amount = it.quantity * it.rate, priceResolved = true) }
            val subtotal = recalcItems.sumOf { it.amount }
            val cleanDiscount = discount.coerceIn(0.0, subtotal)
            val cleanTaxPct = taxPercent.coerceIn(0.0, 50.0)
            val taxAmount = ((subtotal - cleanDiscount) * cleanTaxPct / 100.0)
            val grandTotal = (subtotal - cleanDiscount + taxAmount).coerceAtLeast(0.0)
            val effectivePaid = when (paymentStatus) {
                PaymentStatus.PAID -> grandTotal
                PaymentStatus.UNPAID -> 0.0
                PaymentStatus.PARTIAL -> paidAmount.coerceIn(0.0, grandTotal)
            }

            val safeActor = actorName.ifBlank { "Admin" }.take(100)
            val billRef = db.collection("shops").document(shop.id).collection("bills").document(bill.id)
            billRef.update(
                mapOf(
                    "version" to newVersion,
                    "items" to recalcItems.map { it.toFirestoreMap() },
                    "subtotal" to subtotal,
                    "discount" to cleanDiscount,
                    "taxPercent" to cleanTaxPct,
                    "taxAmount" to taxAmount,
                    "grandTotal" to grandTotal,
                    "paidAmount" to effectivePaid,
                    "paymentMethod" to paymentMethod.name,
                    "paymentStatus" to paymentStatus.name,
                    "status" to BillStatus.APPROVED.name,
                    "hasPendingPrices" to false,
                    "adminNotes" to adminNotes.trim().take(400),
                    "approvedBy" to safeActor,
                    "approvedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Archive immutable BillVersion snapshot (Section 8 & 25 business logic!)
            billRef.collection("versions").document("v${newVersion}_${System.currentTimeMillis()}").set(
                mapOf(
                    "shopId" to shop.id,
                    "billId" to bill.id,
                    "memberUids" to shop.memberUids,
                    "version" to newVersion,
                    "billNumber" to bill.billNumber,
                    "customerName" to bill.customerName,
                    "staffName" to bill.staffName,
                    "items" to recalcItems.map { it.toFirestoreMap() },
                    "subtotal" to subtotal,
                    "discount" to cleanDiscount,
                    "taxAmount" to taxAmount,
                    "grandTotal" to grandTotal,
                    "status" to BillStatus.APPROVED.name,
                    "adminNotes" to adminNotes.trim().take(400),
                    "editedByName" to safeActor,
                    "changeSummary" to if (wasAlreadyApproved) "Revised & re-approved v$newVersion" else "Approved initial bill v1",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // On first approval, deduct stock, update customer totals/Udhaar, and update staff metrics
            if (!wasAlreadyApproved) {
                val productMap = products.associateBy { it.id }
                for (line in recalcItems) {
                    val prod = productMap[line.productId] ?: continue
                    val newStock = (prod.stockQuantity - line.quantity).coerceAtLeast(0.0)
                    val newStatus = if (newStock <= 0.0) ProductStatus.OUT_OF_STOCK.name else prod.status
                    db.collection("shops").document(shop.id).collection("products").document(prod.id).update(
                        mapOf(
                            "stockQuantity" to newStock,
                            "status" to newStatus,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    if (newStock <= prod.minStockAlert) {
                        createNotificationInternal(
                            shop = shop,
                            type = "LOW_STOCK_ALERT",
                            targetRole = "ADMIN",
                            title = "Low Stock: ${prod.name}",
                            message = "Only $newStock ${prod.unit} remaining (alert level: ${prod.minStockAlert})",
                            billId = bill.id,
                            billNumber = bill.billNumber,
                            customerName = "",
                            amount = 0.0
                        )
                    }
                }

                // Update Customer stats
                val customer = customers.firstOrNull { it.id == bill.customerId }
                if (customer != null) {
                    val due = (grandTotal - effectivePaid).coerceAtLeast(0.0)
                    db.collection("shops").document(shop.id).collection("customers").document(customer.id).update(
                        mapOf(
                            "totalPurchases" to (customer.totalPurchases + 1L),
                            "totalAmountSpent" to (customer.totalAmountSpent + grandTotal),
                            "udhaarBalance" to (customer.udhaarBalance + due),
                            "lastPurchaseAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }

                // Update Staff activity
                val staff = staffList.firstOrNull { it.id == bill.staffId || it.name == bill.staffName }
                if (staff != null) {
                    db.collection("shops").document(shop.id).collection("staff").document(staff.id).update(
                        mapOf(
                            "billsCreatedCount" to (staff.billsCreatedCount + 1L),
                            "totalSalesAmount" to (staff.totalSalesAmount + grandTotal),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            // Notify Staff immediately (Section 9)
            createNotificationInternal(
                shop = shop,
                type = if (wasAlreadyApproved) "BILL_UPDATED" else "BILL_APPROVED",
                targetRole = "STAFF",
                title = if (wasAlreadyApproved) "Bill Updated: ${bill.billNumber} (v$newVersion)" else "YOUR BILL IS APPROVED! ${bill.billNumber}",
                message = "Customer: ${bill.customerName} | Total: ₹${grandTotal.toLong()} | Status: APPROVED",
                billId = bill.id,
                billNumber = bill.billNumber,
                customerName = bill.customerName,
                amount = grandTotal
            )

            logActivityInternal(
                shopId = shop.id,
                memberUids = shop.memberUids,
                actorName = actorName,
                actorRole = UserRole.ADMIN,
                actionType = if (wasAlreadyApproved) "BILL_REVISED" else "BILL_APPROVED",
                summary = "Approved ${bill.billNumber} (v$newVersion) for ${bill.customerName} — ₹${grandTotal.toLong()}",
                targetId = bill.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectOrReturnBill(
        shop: Shop,
        bill: Bill,
        newStatus: BillStatus,
        reason: String,
        actorName: String
    ): Result<Unit> {
        val path = "shops/${shop.id}/bills/${bill.id}"
        return try {
            requireUid()
            require(newStatus == BillStatus.REJECTED || newStatus == BillStatus.CORRECTION_NEEDED)
            db.collection("shops").document(shop.id).collection("bills").document(bill.id).update(
                mapOf(
                    "status" to newStatus.name,
                    "adminNotes" to reason.trim().take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            createNotificationInternal(
                shop = shop,
                type = if (newStatus == BillStatus.REJECTED) "BILL_REJECTED" else "BILL_UPDATED",
                targetRole = "STAFF",
                title = if (newStatus == BillStatus.REJECTED) "Bill Rejected: ${bill.billNumber}" else "Correction Needed: ${bill.billNumber}",
                message = reason.ifBlank { "Please review bill for ${bill.customerName}" },
                billId = bill.id,
                billNumber = bill.billNumber,
                customerName = bill.customerName,
                amount = bill.grandTotal
            )

            logActivityInternal(
                shopId = shop.id,
                memberUids = shop.memberUids,
                actorName = actorName,
                actorRole = UserRole.ADMIN,
                actionType = newStatus.name,
                summary = "${newStatus.labelEn} ${bill.billNumber}: $reason",
                targetId = bill.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBillPayment(
        shop: Shop,
        bill: Bill,
        paymentMethod: PaymentMethod,
        paymentStatus: PaymentStatus,
        paidAmount: Double,
        customer: Customer?,
        actorName: String
    ): Result<Unit> {
        val path = "shops/${shop.id}/bills/${bill.id}"
        return try {
            requireUid()
            val cleanPaid = when (paymentStatus) {
                PaymentStatus.PAID -> bill.grandTotal
                PaymentStatus.UNPAID -> 0.0
                PaymentStatus.PARTIAL -> paidAmount.coerceIn(0.0, bill.grandTotal)
            }
            val oldDue = (bill.grandTotal - bill.paidAmount).coerceAtLeast(0.0)
            val newDue = (bill.grandTotal - cleanPaid).coerceAtLeast(0.0)
            val deltaDue = newDue - oldDue

            db.collection("shops").document(shop.id).collection("bills").document(bill.id).update(
                mapOf(
                    "paymentMethod" to paymentMethod.name,
                    "paymentStatus" to paymentStatus.name,
                    "paidAmount" to cleanPaid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (customer != null && deltaDue != 0.0) {
                val updatedUdhaar = (customer.udhaarBalance + deltaDue).coerceAtLeast(0.0)
                db.collection("shops").document(shop.id).collection("customers").document(customer.id).update(
                    mapOf(
                        "udhaarBalance" to updatedUdhaar,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            if (cleanPaid > bill.paidAmount) {
                createNotificationInternal(
                    shop = shop,
                    type = "PAYMENT_RECEIVED",
                    targetRole = "ALL",
                    title = "Payment Updated: ${bill.billNumber}",
                    message = "${bill.customerName} — ${paymentStatus.labelEn} via ${paymentMethod.labelEn} (₹${cleanPaid.toLong()})",
                    billId = bill.id,
                    billNumber = bill.billNumber,
                    customerName = bill.customerName,
                    amount = cleanPaid
                )
            }

            logActivityInternal(
                shopId = shop.id,
                memberUids = shop.memberUids,
                actorName = actorName,
                actorRole = UserRole.ADMIN,
                actionType = "PAYMENT_UPDATED",
                summary = "Updated payment on ${bill.billNumber}: ${paymentStatus.labelEn} (${paymentMethod.labelEn})",
                targetId = bill.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(shopId: String, notificationId: String): Result<Unit> {
        val path = "shops/$shopId/notifications/$notificationId"
        return try {
            requireUid()
            db.collection("shops").document(shopId).collection("notifications").document(notificationId).update(
                mapOf(
                    "readStatus" to "READ",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun createNotificationInternal(
        shop: Shop,
        type: String,
        targetRole: String,
        title: String,
        message: String,
        billId: String,
        billNumber: String,
        customerName: String,
        amount: Double
    ) {
        try {
            db.collection("shops").document(shop.id).collection("notifications").document().set(
                mapOf(
                    "shopId" to shop.id,
                    "memberUids" to shop.memberUids,
                    "type" to type,
                    "targetRole" to targetRole,
                    "title" to title.take(120),
                    "message" to message.take(300),
                    "billId" to billId.take(128),
                    "billNumber" to billNumber.take(40),
                    "customerName" to customerName.take(100),
                    "amount" to amount.coerceAtLeast(0.0),
                    "readStatus" to "UNREAD",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "shops/${shop.id}/notifications")
        }
    }

    private suspend fun logActivityInternal(
        shopId: String,
        memberUids: List<String>,
        actorName: String,
        actorRole: UserRole,
        actionType: String,
        summary: String,
        targetId: String
    ) {
        try {
            val uid = requireUid()
            db.collection("shops").document(shopId).collection("activityLogs").document().set(
                mapOf(
                    "shopId" to shopId,
                    "memberUids" to memberUids,
                    "actorUid" to uid,
                    "actorName" to actorName.ifBlank { "User" }.take(100),
                    "actorRole" to actorRole.name,
                    "actionType" to actionType.take(60),
                    "summary" to summary.take(300),
                    "targetId" to targetId.take(128),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "shops/$shopId/activityLogs")
        }
    }
}
