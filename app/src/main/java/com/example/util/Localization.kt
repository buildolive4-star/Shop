package com.example.util

import androidx.compose.runtime.compositionLocalOf
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppLanguage {
    HINDI, ENGLISH
}

val LocalAppLanguage = compositionLocalOf { AppLanguage.HINDI }

fun tr(lang: AppLanguage, en: String, hi: String): String =
    if (lang == AppLanguage.HINDI) hi else en

fun formatInr(amount: Double): String {
    val formatter = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        minimumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        maximumFractionDigits = 2
    }
    return "₹${formatter.format(amount)}"
}

fun formatQty(qty: Double): String {
    return if (qty % 1.0 == 0.0) qty.toLong().toString() else String.format(Locale.US, "%.2f", qty)
}

fun formatDateTime(date: Date?): String {
    if (date == null) return "—"
    return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(date)
}

fun formatShortDate(date: Date?): String {
    if (date == null) return "—"
    return SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(date)
}
