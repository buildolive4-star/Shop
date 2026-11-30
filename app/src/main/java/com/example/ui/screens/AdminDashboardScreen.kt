package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.PriceChange
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ActivityLog
import com.example.data.Product
import com.example.data.Shop
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KpiCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.SmartShopMono
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPriceMissing
import com.example.ui.theme.StatusRejected
import com.example.util.LocalAppLanguage
import com.example.util.formatInr
import com.example.util.formatQty
import com.example.util.formatShortDate
import com.example.util.tr
import com.example.viewmodel.DashboardMetrics

@Composable
fun AdminDashboardScreen(
    shop: Shop,
    metrics: DashboardMetrics,
    lowStockProducts: List<Product>,
    recentLogs: List<ActivityLog>,
    onNavigateApprovals: () -> Unit,
    onNavigatePendingPrices: () -> Unit,
    onNavigateCatalog: () -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigateReports: () -> Unit,
    onOpenCustomers: () -> Unit,
    onOpenStaff: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val lang = LocalAppLanguage.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Sales Banner
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF0A4742),
                                    Color(0xFF0F6B64),
                                    Color(0xFF177D73)
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = shop.shopName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "${shop.branchName} • ${tr(lang, "Admin Control Center", "एडमिन कंट्रोल सेंटर")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "${metrics.completedBillsCount} ${tr(lang, "Approved", "अप्रूव्ड")}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = tr(lang, "Today's Sales", "आज की बिक्री"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                Text(
                                    text = formatInr(metrics.todaySales),
                                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = SmartShopMono),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFFFD166)
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = tr(lang, "This Month", "इस महीने की बिक्री"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                Text(
                                    text = formatInr(metrics.monthSales),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = SmartShopMono),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Urgent Action Banner for Pending Approvals / Pending Price Requests
        if (metrics.pendingApprovalCount > 0 || metrics.pendingPriceCount > 0) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4E5)),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(StatusPriceMissing.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PendingActions, contentDescription = null, tint = StatusPriceMissing)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = tr(
                                        lang,
                                        "${metrics.pendingApprovalCount} Bills & ${metrics.pendingPriceCount} Prices Pending",
                                        "${metrics.pendingApprovalCount} बिल और ${metrics.pendingPriceCount} कीमतें बाकी"
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF7C2D12)
                                )
                                Text(
                                    text = tr(lang, "Staff is waiting for your approval", "स्टाफ आपके अप्रूवल का इंतज़ार कर रहा है"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF9A3412)
                                )
                            }
                        }
                        Button(
                            onClick = if (metrics.pendingPriceCount > 0) onNavigatePendingPrices else onNavigateApprovals,
                            colors = ButtonDefaults.buttonColors(containerColor = StatusPriceMissing),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("dashboard_review_pending_btn")
                        ) {
                            Text(tr(lang, "Review", "देखें"))
                        }
                    }
                }
            }
        }

        // 8 Admin Dashboard KPI Grid (2x3 + banner already has Today & Month)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = tr(lang, "Pending Approval", "पेंडिंग अप्रूवल"),
                        value = metrics.pendingApprovalCount.toString(),
                        icon = Icons.Default.PendingActions,
                        accentColor = StatusPending,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_pending_approval"),
                        onClick = onNavigateApprovals
                    )
                    KpiCard(
                        title = tr(lang, "Pending Prices", "कीमत अनुरोध"),
                        value = metrics.pendingPriceCount.toString(),
                        icon = Icons.Default.PriceChange,
                        accentColor = StatusPriceMissing,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_pending_prices"),
                        onClick = onNavigatePendingPrices
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = tr(lang, "Total Bills", "कुल बिल"),
                        value = metrics.totalBills.toString(),
                        icon = Icons.Default.ReceiptLong,
                        accentColor = StatusInfo,
                        subtitle = "${metrics.completedBillsCount} OK",
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateHistory
                    )
                    KpiCard(
                        title = tr(lang, "Total Products", "कुल प्रोडक्ट्स"),
                        value = metrics.totalProducts.toString(),
                        icon = Icons.Default.Inventory2,
                        accentColor = MaterialTheme.colorScheme.primary,
                        subtitle = if (metrics.lowStockCount > 0) "${metrics.lowStockCount} Low" else null,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateCatalog
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = tr(lang, "Active Staff", "सक्रिय स्टाफ"),
                        value = metrics.activeStaffCount.toString(),
                        icon = Icons.Default.Badge,
                        accentColor = StatusApproved,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenStaff
                    )
                    KpiCard(
                        title = tr(lang, "Customer Udhaar", "ग्राहक उधार"),
                        value = formatInr(metrics.totalUdhaar),
                        icon = Icons.Default.AccountBalanceWallet,
                        accentColor = if (metrics.totalUdhaar > 0) StatusRejected else StatusApproved,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenCustomers
                    )
                }
            }
        }

        // Quick Management Shortcuts
        item {
            SectionHeader(title = tr(lang, "Shop Controls", "दुकान प्रबंधन"))
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    QuickTile(Icons.Default.Group, tr(lang, "Customers", "ग्राहक"), onOpenCustomers, "quick_customers")
                }
                item {
                    QuickTile(Icons.Default.Badge, tr(lang, "Staff", "स्टाफ"), onOpenStaff, "quick_staff")
                }
                item {
                    QuickTile(Icons.Default.TrendingUp, tr(lang, "Reports", "रिपोर्ट्स"), onNavigateReports, "quick_reports")
                }
                item {
                    QuickTile(Icons.Default.History, tr(lang, "History", "इतिहास"), onNavigateHistory, "quick_history")
                }
                item {
                    QuickTile(Icons.Default.Store, tr(lang, "Shop & Settings", "दुकान सेटिंग्स"), onOpenSettings, "quick_settings")
                }
            }
        }

        // Low Stock Alert Strip
        if (lowStockProducts.isNotEmpty()) {
            item {
                SectionHeader(
                    title = tr(lang, "Low Stock Alerts (${lowStockProducts.size})", "कम स्टॉक अलर्ट (${lowStockProducts.size})"),
                    actionLabel = tr(lang, "Manage", "मैनेज करें"),
                    onActionClick = onNavigateCatalog
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(lowStockProducts.take(8), key = { it.id }) { prod ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.width(175.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = StatusRejected, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = prod.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${tr(lang, "Left", "बचा")}: ${formatQty(prod.stockQuantity)} ${prod.unit}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StatusRejected,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${tr(lang, "Rate", "कीमत")}: ${formatInr(prod.sellingPrice)}/${prod.unit}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Activities
        item {
            SectionHeader(title = tr(lang, "Recent Activities", "हालिया गतिविधियाँ"))
        }

        if (recentLogs.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.History,
                    title = tr(lang, "No activity yet", "अभी कोई गतिविधि नहीं"),
                    description = tr(
                        lang,
                        "Every bill submission, price approval, and product update is automatically logged here.",
                        "हर बिल, कीमत अप्रूवल और प्रोडक्ट बदलाव का रिकॉर्ड यहाँ दिखेगा।"
                    )
                )
            }
        } else {
            items(recentLogs.take(12), key = { it.id }) { log ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    log.actionType.contains("APPROV") -> Icons.Default.CheckCircle
                                    log.actionType.contains("PRICE") -> Icons.Default.CurrencyRupee
                                    else -> Icons.Default.Settings
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = log.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${log.actorName} (${log.actorRole}) • ${formatShortDate(log.createdAt?.toDate())}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
private fun QuickTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}
