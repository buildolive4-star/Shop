package com.example.ai

import android.util.Log
import com.example.data.AiBusinessReport
import com.example.data.Bill
import com.example.data.BillStatus
import com.example.data.Customer
import com.example.data.ParsedVoiceItem
import com.example.data.Product
import com.example.data.StaffMember
import com.example.util.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "SmartShopAiService"
private const val MODEL_NAME = "gemini-3.8-flash"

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

    private val voiceModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = voiceOrderSchema
            }
        )
    }

    private val suggestionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = suggestionSchema
            }
        )
    }

    private val insightsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = insightsSchema
            }
        )
    }

    suspend fun parseVoiceOrder(
        spokenText: String,
        catalog: List<Product>
    ): Result<List<ParsedVoiceItem>> {
        if (spokenText.isBlank()) {
            return Result.failure(IllegalArgumentException("Please speak or enter items first."))
        }
        return try {
            val catalogSummary = catalog.take(120).joinToString("\n") { p ->
                "- id=${p.id} | name=${p.name} | hi=${p.nameHi} | unit=${p.unit} | price=${p.sellingPrice} | keywords=${p.searchKeywords.joinToString(",")}"
            }
            val prompt = """
                You are an expert Indian kirana & retail shop billing AI assistant.
                Convert the staff's spoken Hindi, Hinglish, or English order into structured bill items.
                Handle Hindi numbers ("पांच", "आधा", "ढाई", "पौने", "सवा", "दस", "दो"), spelling mistakes, and similar product detection.
                Match each item to the closest catalog product ID ONLY if it clearly refers to that catalog item.
                If an item is NOT in the catalog (e.g. a new oil brand or unlisted spice), set matchedProductId to "" so the admin can price it.

                SHOP CATALOG:
                $catalogSummary

                STAFF SPOKEN INPUT:
                "$spokenText"
            """.trimIndent()

            val response = withTimeout(60_000L) {
                voiceModel.generateContent(prompt)
            }
            val jsonText = response.text ?: throw IllegalStateException("AI returned an empty response.")
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("items")
            val catalogById = catalog.associateBy { it.id }

            val parsed = mutableListOf<ParsedVoiceItem>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val matchedId = obj.optString("matchedProductId", "").trim()
                    val catalogProd = catalogById[matchedId]
                    val qty = obj.optDouble("quantity", 1.0).let { if (it <= 0.0 || it.isNaN()) 1.0 else it }
                    val corrected = obj.optString("correctedName", obj.optString("spokenName", "")).trim()
                    if (corrected.isBlank()) continue

                    parsed.add(
                        ParsedVoiceItem(
                            spokenName = obj.optString("spokenName", corrected),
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
            val response = withTimeout(45_000L) {
                suggestionModel.generateContent(prompt)
            }
            val json = JSONObject(response.text ?: "{}")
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

            val response = withTimeout(60_000L) {
                insightsModel.generateContent(prompt)
            }
            val json = JSONObject(response.text ?: throw IllegalStateException("Empty AI report"))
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
}
