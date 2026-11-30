package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AiBusinessReport
import com.example.data.Bill
import com.example.data.BillStatus
import com.example.data.PaymentMethod
import com.example.data.Shop
import com.example.data.StaffMember
import com.example.data.UiState
import com.example.ui.components.KpiCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.SmartShopMono
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusRejected
import com.example.util.LocalAppLanguage
import com.example.util.ReceiptAndExportUtil
import com.example.util.formatInr
import com.example.util.formatQty
import com.example.util.tr
import com.example.viewmodel.DashboardMetrics

@Composable
fun OwnerAnalyticsScreen(
    shop: Shop,
    metrics: DashboardMetrics,
    bills: List<Bill>,
    staffList: List<StaffMember>,
    aiReportState: UiState<AiBusinessReport>,
    onGenerateAiReport: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current

    val approvedBills = remember(bills) {
        bills.filter { BillStatus.fromRaw(it.status) == BillStatus.APPROVED }
    }
    val topProducts = remember(approvedBills) {
        approvedBills.flatMap { it.items }
            .groupBy { it.productName }
            .map { (name, list) -> Triple(name, list.sumOf { it.quantity }, list.sumOf { it.amount }) }
            .sortedByDescending { it.third }
            .take(6)
    }
    val paymentBreakdown = remember(approvedBills) {
        PaymentMethod.entries.map { m ->
            m to approvedBills.filter { PaymentMethod.fromRaw(it.paymentMethod) == m }.sumOf { it.grandTotal }
        }.filter { it.second > 0.0 }
    }
    val totalDiscounts = remember(approvedBills) { approvedBills.sumOf { it.discount } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Export PDF & Excel CSV Header
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tr(lang, "Owner Business Overview & Exports", "मालिक बिजनेस ओवरव्यू और रिपोर्ट्स"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                ReceiptAndExportUtil.exportSalesReportPdf(context, shop, bills)
                                onFeedback("PDF Sales Report ready!")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_report_pdf_btn")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr(lang, "Export PDF", "PDF रिपोर्ट"))
                        }
                        Button(
                            onClick = {
                                ReceiptAndExportUtil.exportSalesReportCsv(context, shop, bills)
                                onFeedback("Excel (CSV) Report ready!")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_report_excel_btn")
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr(lang, "Export Excel", "Excel (CSV)"))
                        }
                    }
                }
            }
        }

        // Revenue & Profit KPIs
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = tr(lang, "Daily Sales", "दैनिक बिक्री"),
                        value = formatInr(metrics.todaySales),
                        icon = Icons.Default.CurrencyRupee,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = tr(lang, "Monthly Sales", "मासिक बिक्री"),
                        value = formatInr(metrics.monthSales),
                        icon = Icons.Default.TrendingUp,
                        accentColor = StatusInfo,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = tr(lang, "Yearly Sales", "वार्षिक बिक्री"),
                        value = formatInr(metrics.yearSales),
                        icon = Icons.Default.BarChart,
                        accentColor = StatusPending,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = tr(lang, "Est. Profit", "अनुमानित लाभ"),
                        value = formatInr(metrics.estimatedProfit),
                        icon = Icons.Default.AccountBalanceWallet,
                        accentColor = StatusApproved,
                        subtitle = if (totalDiscounts > 0) "Disc ${formatInr(totalDiscounts)}" else null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Gemini AI Business Analyst Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)),
                shape = MaterialTheme.shapes.large
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = tr(lang, "AI Sales & Stock Analyst", "AI सेल्स और स्टॉक विश्लेषक"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = tr(lang, "Daily Summary • Low Stock Prediction • Profit Tips", "दैनिक सारांश • कम स्टॉक भविष्यवाणी • लाभ सुझाव"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = onGenerateAiReport,
                            enabled = aiReportState !is UiState.Loading,
                            modifier = Modifier.testTag("generate_ai_report_btn")
                        ) {
                            Text(tr(lang, "Analyze", "रिपोर्ट बनाएं"))
                        }
                    }

                    when (aiReportState) {
                        is UiState.Idle -> {
                            Text(
                                text = tr(
                                    lang,
                                    "Tap Analyze to generate an automatic AI sales summary and low-stock forecast from your live shop data.",
                                    "अपनी दुकान के लाइव डेटा से AI दैनिक सेल्स सारांश और स्टॉक भविष्यवाणी पाने के लिए 'रिपोर्ट बनाएं' दबाएँ।"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is UiState.Loading -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                Text(tr(lang, "Generating AI business report...", "AI बिजनेस रिपोर्ट तैयार हो रही है..."))
                            }
                        }
                        is UiState.Error -> {
                            Text(aiReportState.message, color = StatusRejected, style = MaterialTheme.typography.bodySmall)
                        }
                        is UiState.Success -> {
                            val rep = aiReportState.data
                            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp)) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(tr(lang, "Daily Summary", "दैनिक सारांश"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    Text(rep.dailySummary, style = MaterialTheme.typography.bodySmall)
                                    HorizontalDivider()
                                    Text(tr(lang, "Sales Analysis", "बिक्री विश्लेषण"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    Text(rep.salesAnalysis, style = MaterialTheme.typography.bodySmall)
                                    if (rep.lowStockPredictions.isNotEmpty()) {
                                        HorizontalDivider()
                                        Text(tr(lang, "Low Stock Predictions", "कम स्टॉक भविष्यवाणी"), style = MaterialTheme.typography.labelLarge, color = StatusRejected, fontWeight = FontWeight.Bold)
                                        rep.lowStockPredictions.forEach { tip ->
                                            Text("• $tip", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    if (rep.recommendations.isNotEmpty()) {
                                        HorizontalDivider()
                                        Text(tr(lang, "AI Recommendations", "AI सुझाव"), style = MaterialTheme.typography.labelLarge, color = StatusApproved, fontWeight = FontWeight.Bold)
                                        rep.recommendations.forEach { tip ->
                                            Text("• $tip", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top Product Performance Chart (Canvas Bar Chart)
        if (topProducts.isNotEmpty()) {
            item {
                SectionHeader(title = tr(lang, "Product-wise Sales Performance", "प्रोडक्ट के अनुसार बिक्री"))
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.medium
                ) {
                    val maxVal = topProducts.maxOf { it.third }.coerceAtLeast(1.0)
                    val barColor = MaterialTheme.colorScheme.primary
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant

                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        topProducts.forEach { (name, qty, sales) ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                    Text(name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    Text(
                                        "${formatQty(qty)} sold • ${formatInr(sales)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = SmartShopMono),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                ) {
                                    drawRoundRect(
                                        color = trackColor,
                                        size = Size(size.width, size.height),
                                        cornerRadius = CornerRadius(6f, 6f)
                                    )
                                    val ratio = (sales / maxVal).toFloat().coerceIn(0.04f, 1f)
                                    drawRoundRect(
                                        color = barColor,
                                        topLeft = Offset.Zero,
                                        size = Size(size.width * ratio, size.height),
                                        cornerRadius = CornerRadius(6f, 6f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Payment Method Report
        if (paymentBreakdown.isNotEmpty()) {
            item {
                SectionHeader(title = tr(lang, "Payment Report", "भुगतान रिपोर्ट"))
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        paymentBreakdown.forEach { (method, total) ->
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                Text(tr(lang, method.labelEn, method.labelHi), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(formatInr(total), style = MaterialTheme.typography.titleSmall.copy(fontFamily = SmartShopMono), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }

        // Staff-wise Activity Report
        if (staffList.isNotEmpty()) {
            item {
                SectionHeader(title = tr(lang, "Staff Activity & Sales", "स्टाफ के अनुसार बिक्री"))
            }
            items(staffList, key = { it.id }) { st ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(st.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${st.role} • ${st.billsCreatedCount} ${tr(lang, "bills", "बिल")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = formatInr(st.totalSalesAmount),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = SmartShopMono),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}
