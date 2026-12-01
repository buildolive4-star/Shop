package com.example.ai

import android.util.Log
import com.example.data.AiBillAuditResult
import com.example.data.AiBusinessReport
import com.example.data.AiChatMessage
import com.example.data.Bill
import com.example.data.BillLineItem
import com.example.data.BillStatus
import com.example.data.Customer
import com.example.data.ParsedVoiceItem
import com.example.data.PendingPriceRequest
import com.example.data.Product
import com.example.data.Shop
import com.example.data.StaffMember
import com.example.util.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "SmartShopAiService"
private const val MODEL_PRIMARY = "gemini-3.8-flash"
private const val MODEL_FAST_LITE = "gemini-3.5-flash-lite"

class SmartShopAiService {

    private val voiceOrderSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                description = "Extracted shopping list line items from spoken Hindi, Hinglish, or English text.",
                items = Schema.obj(
                    properties = mapOf(
                        "spokenName" to Schema.string(description = "Original product phrase mentioned by speaker"),
                        "correctedName" to Schema.string(description = "Clean corrected product name in Hindi/English"),
                        "matchedProductId" to Schema.string(description = "Exact ID from the provided catalog if matched, or empty string if unknown/unlisted"),
                        "quantity" to Schema.double(description = "Numeric quantity, default 1.0"),
                        "unit" to Schema.string(description = "Unit such as KG, Gram, Liter, Pack, Piece, Dozen"),
                        "note" to Schema.string(description = "Short note if product was corrected or matched to similar catalog item")
                    ),
                    optionalProperties = listOf("note")
                )
            )
        )
    )

    private val suggestionSchema = Schema.obj(
        properties = mapOf(
            "productIds" to Schema.array(
                items = Schema.string(),
                description = "Up to 4 recommended catalog product IDs that complement the current basket"
            ),
            "reason" to Schema.string(description = "Brief 1-sentence reason for suggestions")
        )
    )

    private val insightsSchema = Schema.obj(
        properties = mapOf(
            "dailySummary" to Schema.string(description = "Concise summary of today's and recent sales performance"),
            "salesAnalysis" to Schema.string(description = "Key trends in top selling products, payment methods, and staff activity"),
            "lowStockPredictions" to Schema.array(
                items = Schema.string(),
                description = "Up to 5 products likely to run out soon with restock quantities"
            ),
            "recommendations" to Schema.array(
                items = Schema.string(),
                description = "Up to 4 actionable profit, pricing, or Udhaar collection tips for the shop owner"
            )
        )
    )

    private val billAuditSchema = Schema.obj(
        properties = mapOf(
            "hasIssues" to Schema.boolean(description = "True if any pricing, quantity, margin, or duplicate mistake is detected"),
            "riskLevel" to Schema.enumeration(
                values = listOf("OK", "WARNING", "CRITICAL"),
                description = "Overall accuracy risk level of the bill"
            ),
            "summary" to Schema.string(description = "Short 1-2 sentence audit verdict"),
            "warnings" to Schema.array(
                items = Schema.string(),
                description = "Specific bullet warnings about mistakes, below-cost rates, unusual quantities, or missing rates"
            )
        )
    )

    private fun jsonModel(modelName: String, schema: Schema): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
            }
        )

    // Voice & suggestions prioritize ultra-fast high-volume Flash-Lite, with automatic Flash fallback
    private val voiceLiteModel by lazy { jsonModel(MODEL_FAST_LITE, voiceOrderSchema) }
    private val voicePrimaryModel by lazy { jsonModel(MODEL_PRIMARY, voiceOrderSchema) }

    private val suggestionLiteModel by lazy { jsonModel(MODEL_FAST_LITE, suggestionSchema) }
    private val suggestionPrimaryModel by lazy { jsonModel(MODEL_PRIMARY, suggestionSchema) }

    // Reports, audits & assistant prioritize Flash, with automatic instant failover to Flash-Lite
    private val insightsPrimaryModel by lazy { jsonModel(MODEL_PRIMARY, insightsSchema) }
    private val insightsLiteModel by lazy { jsonModel(MODEL_FAST_LITE, insightsSchema) }

    private val billAuditPrimaryModel by lazy { jsonModel(MODEL_PRIMARY, billAuditSchema) }
    private val billAuditLiteModel by lazy { jsonModel(MODEL_FAST_LITE, billAuditSchema) }

    private val assistantPrimaryModel by lazy { Firebase.ai.generativeModel(modelName = MODEL_PRIMARY) }
    private val assistantLiteModel by lazy { Firebase.ai.generativeModel(modelName = MODEL_FAST_LITE) }

    private fun isTransientDemandError(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            val msg = current.message?.lowercase().orEmpty()
            if (
                msg.contains("high demand") ||
                msg.contains("overloaded") ||
                msg.contains("unavailable") ||
                msg.contains("503") ||
                msg.contains("429") ||
                msg.contains("resource exhausted") ||
                msg.contains("rate limit") ||
                msg.contains("try again") ||
                msg.contains("temporarily")
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }

    /**
     * Executes Firebase AI Logic generation across primary + fallback Gemini 3 models with automatic
     * failover and brief backoff on transient high-demand / 503 spikes.
     */
    private suspend fun generateJsonWithFailover(
        prompt: String,
        primary: GenerativeModel,
        fallback: GenerativeModel,
        timeoutMs: Long = 60_000L
    ): String {
        val attempts = listOf(
            "primary" to primary,
            "fallback" to fallback,
            "fallback-retry" to fallback
        )
        var lastError: Exception? = null
        return withTimeout(timeoutMs) {
            for ((index, entry) in attempts.withIndex()) {
                val (label, model) = entry
                try {
                    val response = model.generateContent(prompt)
                    val text = response.text
                    if (!text.isNullOrBlank()) {
                        return@withTimeout text
                    }
                    lastError = IllegalStateException("AI returned an empty response.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    Log.w(TAG, "AI attempt '$label' failed: ${e.localizedMessage}")
                    val transient = isTransientDemandError(e)
                    // Non-transient error (e.g. App Check / offline): fail over once to backup model, don't retry same model twice
                    if (!transient && index >= 1) {
                        throw e
                    }
                    if (index == 1) {
                        delay(1_200L)
                    }
                }
            }
            throw (lastError ?: IllegalStateException("AI service is temporarily busy. Please try again."))
        }
    }

    private fun findCatalogFallbackMatch(spokenName: String, correctedName: String, catalog: List<Product>): Product? {
        val queries = listOf(correctedName, spokenName)
            .map { it.trim().lowercase() }
            .filter { it.length >= 2 }
        if (queries.isEmpty()) return null

        return catalog.firstOrNull { prod ->
            val pName = prod.name.lowercase()
            val pHi = prod.nameHi.lowercase()
            val kw = prod.searchKeywords.map { it.lowercase() }
            queries.any { q ->
                pName == q || pHi == q ||
                    (q.length >= 3 && (pName.contains(q) || pHi.contains(q))) ||
                    kw.any { it == q }
            }
        }
    }

    suspend fun parseVoiceOrder(
        spokenText: String,
        catalog: List<Product>
    ): Result<List<ParsedVoiceItem>> {
        if (spokenText.isBlank()) {
            return Result.failure(IllegalArgumentException("Please speak or enter items first."))
        }
        return try {
            val catalogSummary = catalog.take(150).joinToString("\n") { p ->
                "- id=${p.id} | name=${p.name} | hi=${p.nameHi} | unit=${p.unit} | price=${p.sellingPrice} | keywords=${p.searchKeywords.joinToString(",")}"
            }
            val prompt = """
                You are an expert Indian kirana & retail shop billing AI assistant.
                Convert the staff's spoken Hindi, Hinglish, or English order into accurate structured bill items with ZERO math or quantity mistakes.
                - Understand Hindi numbers accurately: "पांच"=5, "दस"=10, "दो"=2, "आधा"=0.5, "पाव"=0.25, "डेढ़"=1.5, "ढाई"=2.5, "सवा"=1.25, "पौने दो"=1.75.
                - Handle unit conversions sensibly (e.g., "500 gram" -> quantity=0.5, unit=KG if catalog unit is KG, or quantity=500, unit=Gram if unlisted).
                - Match each item to the exact catalog product ID whenever it matches a catalog item (even with Hindi/English spelling typos like aata/atta/आटा, chawal/चावल, daal/दाल, cheeni/चीनी).
                - If an item is NOT in the catalog, set matchedProductId to "" so Admin can price it under Pending Price.

                SHOP CATALOG:
                $catalogSummary

                STAFF SPOKEN INPUT:
                "$spokenText"
            """.trimIndent()

            val jsonText = generateJsonWithFailover(
                prompt = prompt,
                primary = voiceLiteModel,
                fallback = voicePrimaryModel,
                timeoutMs = 60_000L
            )
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("items")
            val catalogById = catalog.associateBy { it.id }

            val parsed = mutableListOf<ParsedVoiceItem>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val matchedId = obj.optString("matchedProductId", "").trim()
                    val spoken = obj.optString("spokenName", "").trim()
                    val corrected = obj.optString("correctedName", spoken).trim()
                    if (corrected.isBlank()) continue

                    val catalogProd = catalogById[matchedId]
                        ?: findCatalogFallbackMatch(spoken, corrected, catalog)
                    val qty = obj.optDouble("quantity", 1.0).let { if (it <= 0.0 || it.isNaN()) 1.0 else it }

                    parsed.add(
                        ParsedVoiceItem(
                            spokenName = spoken.ifBlank { corrected },
                            correctedName = catalogProd?.let {
                                if (it.nameHi.isNotBlank()) "${it.name} (${it.nameHi})" else it.name
                            } ?: corrected,
                            matchedProductId = catalogProd?.id ?: "",
                            quantity = qty,
                            unit = catalogProd?.unit ?: obj.optString("unit", "KG").ifBlank { "KG" },
                            knownRate = catalogProd?.sellingPrice ?: 0.0,
                            priceResolved = catalogProd != null && catalogProd.sellingPrice > 0.0,
                            note = obj.optString("note", "")
                        )
                    )
                }
            }
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Voice parsing timed out", e)
            Result.failure(Exception("AI took too long to respond. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voice parsing failed", e)
            Result.failure(e)
        }
    }

    suspend fun suggestComplementaryProducts(
        currentItemNames: List<String>,
        catalog: List<Product>
    ): Result<List<Product>> {
        if (catalog.isEmpty()) return Result.success(emptyList())
        return try {
            val catalogSummary = catalog.take(80).joinToString("\n") {
                "${it.id}: ${it.name} (${it.nameHi}) - ₹${it.sellingPrice}/${it.unit}"
            }
            val prompt = """
                A retail shop customer is buying: ${currentItemNames.joinToString(", ")}.
                Suggest up to 4 complementary products from the catalog below that are NOT already in the basket.
                CATALOG:
                $catalogSummary
            """.trimIndent()
            val jsonText = generateJsonWithFailover(
                prompt = prompt,
                primary = suggestionLiteModel,
                fallback = suggestionPrimaryModel,
                timeoutMs = 45_000L
            )
            val json = JSONObject(jsonText)
            val ids = json.optJSONArray("productIds")
            val byId = catalog.associateBy { it.id }
            val result = mutableListOf<Product>()
            if (ids != null) {
                for (i in 0 until ids.length()) {
                    byId[ids.optString(i)]?.let { result.add(it) }
                }
            }
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Product suggestions failed", e)
            Result.failure(e)
        }
    }

    suspend fun auditBillForMistakes(
        bill: Bill,
        editedItems: List<BillLineItem>,
        discount: Double,
        taxPercent: Double,
        catalog: List<Product>,
        language: AppLanguage
    ): Result<AiBillAuditResult> {
        return try {
            val catalogById = catalog.associateBy { it.id }
            val linesText = editedItems.joinToString("\n") { line ->
                val cat = catalogById[line.productId]
                val costInfo = if (cat != null) "catalogSell=₹${cat.sellingPrice}, cost=₹${cat.purchasePrice}, stock=${cat.stockQuantity}" else "unlisted"
                "- ${line.productName}: qty=${line.quantity} ${line.unit}, rate=₹${line.rate}, total=₹${line.quantity * line.rate}, resolved=${line.priceResolved} ($costInfo)"
            }
            val langInstruction = if (language == AppLanguage.HINDI) {
                "Respond in clear, simple Hindi (Devanagari) with ₹ numbers."
            } else {
                "Respond in clear, concise English with ₹ numbers."
            }
            val prompt = """
                You are a zero-mistake retail billing auditor for Smart Shop.
                Audit this bill BEFORE the Admin approves it. Check for:
                1. Any item with rate <= 0 or unresolved price.
                2. Selling rate LOWER than purchase cost (loss risk!) or very different (>30%) from catalog selling price.
                3. Unusually high or typo quantities (e.g. 500 KG instead of 5 KG) or exceeding available stock.
                4. Duplicate line items or excessive discount (>25% of subtotal).
                If everything looks accurate and profitable, set hasIssues=false and riskLevel="OK".
                $langInstruction

                BILL: ${bill.billNumber} | Customer: ${bill.customerName} | Staff: ${bill.staffName}
                Discount: ₹$discount | Tax: $taxPercent%
                ITEMS:
                $linesText
            """.trimIndent()

            val jsonText = generateJsonWithFailover(
                prompt = prompt,
                primary = billAuditPrimaryModel,
                fallback = billAuditLiteModel,
                timeoutMs = 45_000L
            )
            val json = JSONObject(jsonText)
            val warnings = mutableListOf<String>()
            json.optJSONArray("warnings")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val w = arr.optString(i).trim()
                    if (w.isNotBlank()) warnings.add(w)
                }
            }
            Result.success(
                AiBillAuditResult(
                    hasIssues = json.optBoolean("hasIssues", warnings.isNotEmpty()),
                    riskLevel = json.optString("riskLevel", if (warnings.isEmpty()) "OK" else "WARNING"),
                    summary = json.optString("summary", ""),
                    warnings = warnings
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Bill audit timed out", e)
            Result.failure(Exception("AI check timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Bill audit failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateBusinessReport(
        bills: List<Bill>,
        products: List<Product>,
        customers: List<Customer>,
        staff: List<StaffMember>,
        language: AppLanguage
    ): Result<AiBusinessReport> {
        return try {
            val approvedBills = bills.filter { BillStatus.fromRaw(it.status) == BillStatus.APPROVED }
            val totalRevenue = approvedBills.sumOf { it.grandTotal }
            val pendingCount = bills.count {
                val s = BillStatus.fromRaw(it.status)
                s == BillStatus.PENDING_APPROVAL || s == BillStatus.PENDING_PRICE
            }
            val totalUdhaar = customers.sumOf { it.udhaarBalance }
            val productSummary = products.take(40).joinToString("\n") {
                "${it.name}: stock=${it.stockQuantity} ${it.unit}, minAlert=${it.minStockAlert}, sell=₹${it.sellingPrice}, cost=₹${it.purchasePrice}"
            }
            val topItems = approvedBills.flatMap { it.items }
                .groupBy { it.productName }
                .mapValues { (_, list) -> list.sumOf { it.quantity } to list.sumOf { it.amount } }
                .entries.sortedByDescending { it.value.second }
                .take(10)
                .joinToString("\n") { "${it.key}: qty=${it.value.first}, sales=₹${it.value.second}" }
            val staffSummary = staff.joinToString("\n") {
                "${it.name} (${it.role}): bills=${it.billsCreatedCount}, sales=₹${it.totalSalesAmount}"
            }
            val langInstruction = if (language == AppLanguage.HINDI) {
                "Write all fields in simple, natural Hindi (Devanagari script) mixed with clear numbers in ₹."
            } else {
                "Write all fields in crisp, clear business English with ₹ currency."
            }

            val prompt = """
                You are an AI Business Analyst for an Indian retail shop (Smart Shop).
                $langInstruction

                METRICS:
                - Total Bills: ${bills.size}
                - Approved Bills: ${approvedBills.size}
                - Pending Approval/Price Bills: $pendingCount
                - Total Approved Sales: ₹$totalRevenue
                - Total Customer Udhaar (Credit Pending): ₹$totalUdhaar

                TOP SELLING PRODUCTS:
                ${topItems.ifBlank { "No approved sales yet." }}

                INVENTORY SNAPSHOT:
                ${productSummary.ifBlank { "No products yet." }}

                STAFF ACTIVITY:
                ${staffSummary.ifBlank { "No staff activity yet." }}

                Provide a daily summary, sales analysis, low stock predictions, and practical recommendations.
            """.trimIndent()

            val jsonText = generateJsonWithFailover(
                prompt = prompt,
                primary = insightsPrimaryModel,
                fallback = insightsLiteModel,
                timeoutMs = 60_000L
            )
            val json = JSONObject(jsonText)
            val lowStock = mutableListOf<String>()
            json.optJSONArray("lowStockPredictions")?.let { arr ->
                for (i in 0 until arr.length()) lowStock.add(arr.optString(i))
            }
            val recs = mutableListOf<String>()
            json.optJSONArray("recommendations")?.let { arr ->
                for (i in 0 until arr.length()) recs.add(arr.optString(i))
            }
            Result.success(
                AiBusinessReport(
                    dailySummary = json.optString("dailySummary", ""),
                    salesAnalysis = json.optString("salesAnalysis", ""),
                    lowStockPredictions = lowStock,
                    recommendations = recs
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Business Report timed out", e)
            Result.failure(Exception("AI report timed out. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Business Report failed", e)
            Result.failure(e)
        }
    }

    fun streamShopAssistantAnswer(
        question: String,
        history: List<AiChatMessage>,
        shop: Shop,
        bills: List<Bill>,
        products: List<Product>,
        customers: List<Customer>,
        pendingPrices: List<PendingPriceRequest>,
        staff: List<StaffMember>,
        language: AppLanguage
    ): Flow<String> = flow {
        val approved = bills.filter { BillStatus.fromRaw(it.status) == BillStatus.APPROVED }
        val pendingBills = bills.filter {
            val s = BillStatus.fromRaw(it.status)
            s == BillStatus.PENDING_APPROVAL || s == BillStatus.PENDING_PRICE
        }
        val lowStock = products.filter { it.stockQuantity <= it.minStockAlert }
        val lossOrZeroMargin = products.filter { it.purchasePrice > 0 && it.sellingPrice <= it.purchasePrice }
        val udhaarCustomers = customers.filter { it.udhaarBalance > 0.0 }.sortedByDescending { it.udhaarBalance }
        val recentHistory = history.takeLast(6).joinToString("\n") { msg ->
            "${if (msg.isUser) "User" else "Assistant"}: ${msg.text}"
        }
        val langRule = if (language == AppLanguage.HINDI) {
            "Answer in clear, helpful Hindi (or Hinglish if the user asks in Hinglish) with exact ₹ figures and bullet points."
        } else {
            "Answer in clear, helpful English with exact ₹ figures and bullet points."
        }

        val prompt = """
            You are Smart Shop AI — an accurate, zero-mistake shop management assistant for "${shop.shopName}" (${shop.branchName}).
            Base EVERY number strictly on the LIVE SHOP DATA below. Never invent fake numbers.
            $langRule

            LIVE SHOP DATA:
            - Total Products: ${products.size} | Low Stock (${lowStock.size}): ${lowStock.take(15).joinToString { "${it.name} (${it.stockQuantity}/${it.minStockAlert} ${it.unit})" }.ifBlank { "None" }}
            - Loss/Zero-Margin Pricing Risks: ${lossOrZeroMargin.take(10).joinToString { "${it.name}: cost ₹${it.purchasePrice}, sell ₹${it.sellingPrice}" }.ifBlank { "None" }}
            - Approved Bills: ${approved.size} | Total Approved Sales: ₹${approved.sumOf { it.grandTotal }}
            - Pending Approval/Price Bills (${pendingBills.size}): ${pendingBills.take(10).joinToString { "${it.billNumber} (${it.customerName}, ${it.status})" }.ifBlank { "None" }}
            - Pending Price Items (${pendingPrices.count { it.status == "PENDING" }}): ${pendingPrices.filter { it.status == "PENDING" }.take(10).joinToString { "${it.productName} ${it.quantity} ${it.unit}" }.ifBlank { "None" }}
            - Customer Udhaar (${udhaarCustomers.size} customers, Total ₹${udhaarCustomers.sumOf { it.udhaarBalance }}): ${udhaarCustomers.take(10).joinToString { "${it.name}: ₹${it.udhaarBalance}" }.ifBlank { "None" }}
            - Active Staff (${staff.count { it.status == "ACTIVE" }}): ${staff.take(10).joinToString { "${it.name} (${it.billsCreatedCount} bills, ₹${it.totalSalesAmount})" }.ifBlank { "None" }}

            CONVERSATION HISTORY:
            ${recentHistory.ifBlank { "New conversation" }}

            USER QUESTION:
            $question
        """.trimIndent()

        val streamCandidates = listOf(
            "primary" to assistantPrimaryModel,
            "lite-fallback" to assistantLiteModel,
            "lite-retry" to assistantLiteModel
        )
        var lastError: Exception? = null
        var succeeded = false

        withTimeout(60_000L) {
            for ((index, entry) in streamCandidates.withIndex()) {
                val (label, model) = entry
                val accumulated = StringBuilder()
                try {
                    model.generateContentStream(prompt).collect { chunk ->
                        val text = chunk.text.orEmpty()
                        if (text.isNotEmpty()) {
                            accumulated.append(text)
                            emit(accumulated.toString())
                        }
                    }
                    if (accumulated.isNotBlank()) {
                        succeeded = true
                        break
                    }
                    lastError = IllegalStateException("AI returned an empty response. Please try again.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    Log.w(TAG, "AI Assistant stream attempt '$label' failed: ${e.localizedMessage}")
                    if (accumulated.isNotBlank()) {
                        // Already streamed partial output; don't overwrite with duplicate attempt
                        succeeded = true
                        break
                    }
                    if (!isTransientDemandError(e) && index >= 1) {
                        throw e
                    }
                    if (index == 1) {
                        delay(1_200L)
                    }
                }
            }
        }

        if (!succeeded) {
            throw (lastError ?: IllegalStateException("AI returned an empty response. Please try again."))
        }
    }
}
