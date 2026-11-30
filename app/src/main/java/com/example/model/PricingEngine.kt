package com.example.model

import java.util.UUID
import kotlin.math.roundToInt

data class BillTotals(
    val subtotal: Double,
    val discount: Double,
    val taxAmount: Double,
    val grandTotal: Double,
    val hasPendingPrices: Boolean
)

data class ProfitSummary(
    val totalRevenue: Double,
    val knownCostTotal: Double,
    val estimatedProfit: Double,
    val itemsWithCostCount: Int,
    val totalItemsCount: Int
)

object PricingEngine {

    fun roundCurrency(value: Double): Double =
        (value * 100.0).roundToInt() / 100.0

    fun buildLineItemFromProduct(
        product: Product,
        quantity: Double,
        notes: String = ""
    ): BillLineItem {
        val safeQty = quantity.coerceAtLeast(0.01)
        val hasPrice = product.sellingPrice > 0.0
        val amount = if (hasPrice) roundCurrency(product.sellingPrice * safeQty) else 0.0
        return BillLineItem(
            lineId = "line_${UUID.randomUUID().toString().take(8)}",
            productId = product.id,
            productName = if (product.nameHi.isNotBlank()) "${product.nameHi} (${product.name})" else product.name,
            unit = product.unit,
            quantity = safeQty,
            rate = product.sellingPrice,
            purchasePrice = product.purchasePrice,
            amount = amount,
            priceResolved = hasPrice,
            notes = notes
        )
    }

    fun buildUnknownLineItem(
        productName: String,
        quantity: Double,
        unit: String,
        notes: String = ""
    ): BillLineItem {
        val safeQty = quantity.coerceAtLeast(0.01)
        return BillLineItem(
            lineId = "line_${UUID.randomUUID().toString().take(8)}",
            productId = "",
            productName = productName.trim(),
            unit = unit.trim().ifBlank { "KG" },
            quantity = safeQty,
            rate = 0.0,
            purchasePrice = 0.0,
            amount = 0.0,
            priceResolved = false,
            notes = notes
        )
    }

    fun resolveLineItemPrice(
        item: BillLineItem,
        newRate: Double,
        linkedProduct: Product? = null
    ): BillLineItem {
        val safeRate = newRate.coerceAtLeast(0.0)
        val amount = roundCurrency(safeRate * item.quantity)
        return item.copy(
            productId = linkedProduct?.id ?: item.productId,
            productName = if (linkedProduct != null) {
                if (linkedProduct.nameHi.isNotBlank()) "${linkedProduct.nameHi} (${linkedProduct.name})" else linkedProduct.name
            } else item.productName,
            unit = linkedProduct?.unit ?: item.unit,
            rate = safeRate,
            purchasePrice = linkedProduct?.purchasePrice ?: item.purchasePrice,
            amount = amount,
            priceResolved = safeRate > 0.0
        )
    }

    fun computeTotals(
        items: List<BillLineItem>,
        discount: Double = 0.0,
        taxPercent: Double = 0.0
    ): BillTotals {
        val normalized = items.map { item ->
            if (item.priceResolved) {
                item.copy(amount = roundCurrency(item.rate * item.quantity))
            } else {
                item.copy(amount = 0.0)
            }
        }
        val subtotal = roundCurrency(normalized.sumOf { it.amount })
        val safeDiscount = discount.coerceIn(0.0, subtotal)
        val taxable = (subtotal - safeDiscount).coerceAtLeast(0.0)
        val safeTaxPercent = taxPercent.coerceIn(0.0, 50.0)
        val taxAmount = roundCurrency(taxable * safeTaxPercent / 100.0)
        val grandTotal = roundCurrency(taxable + taxAmount)
        val hasPending = normalized.any { !it.priceResolved }
        return BillTotals(
            subtotal = subtotal,
            discount = safeDiscount,
            taxAmount = taxAmount,
            grandTotal = grandTotal,
            hasPendingPrices = hasPending
        )
    }

    fun searchProducts(products: List<Product>, query: String): List<Product> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return products
        val tokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }
        return products.filter { p ->
            val searchable = buildString {
                append(p.name.lowercase())
                append(' ')
                append(p.nameHi.lowercase())
                append(' ')
                append(p.categoryName.lowercase())
                append(' ')
                append(p.sku.lowercase())
                append(' ')
                p.searchKeywords.forEach { kw ->
                    append(kw.lowercase())
                    append(' ')
                }
            }
            tokens.all { token -> searchable.contains(token) }
        }
    }

    fun computeProfitForApprovedBills(bills: List<Bill>): ProfitSummary {
        val approved = bills.filter { it.billStatus == BillStatus.APPROVED }
        var totalRev = 0.0
        var totalCost = 0.0
        var knownCount = 0
        var totalCount = 0
        for (bill in approved) {
            totalRev += bill.grandTotal
            for (line in bill.items) {
                totalCount++
                if (line.purchasePrice > 0.0 && line.priceResolved) {
                    knownCount++
                    totalCost += line.purchasePrice * line.quantity
                }
            }
        }
        val revRounded = roundCurrency(totalRev)
        val costRounded = roundCurrency(totalCost)
        return ProfitSummary(
            totalRevenue = revRounded,
            knownCostTotal = costRounded,
            estimatedProfit = roundCurrency((revRounded - costRounded).coerceAtLeast(0.0)),
            itemsWithCostCount = knownCount,
            totalItemsCount = totalCount
        )
    }

    fun formatInr(amount: Double): String {
        val rounded = roundCurrency(amount)
        return if (rounded == rounded.toLong().toDouble()) {
            "₹${rounded.toLong()}"
        } else {
            "₹${String.format("%.2f", rounded)}"
        }
    }
}
