package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.Category
import com.example.data.Product
import com.example.data.ProductStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.SmartShopMono
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusRejected
import com.example.util.LocalAppLanguage
import com.example.util.formatInr
import com.example.util.formatQty
import com.example.util.tr

@Composable
fun CatalogScreen(
    products: List<Product>,
    categories: List<Category>,
    isAdmin: Boolean,
    isBusy: Boolean,
    onSaveProduct: (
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
        onDone: () -> Unit
    ) -> Unit,
    onDeleteProduct: (Product) -> Unit,
    onSaveCategory: (String?, String, String, Long) -> Unit,
    onDeleteCategory: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }

    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showNewProductDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var showNewCategoryDialog by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            if (isAdmin) {
                FloatingActionButton(
                    onClick = {
                        if (selectedTab == 0) showNewProductDialog = true
                        else showNewCategoryDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("catalog_add_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add", tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(tr(lang, "Products (${products.size})", "प्रोडक्ट्स (${products.size})")) },
                    modifier = Modifier.testTag("catalog_tab_products")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(tr(lang, "Categories (${categories.size})", "कैटेगरी (${categories.size})")) },
                    modifier = Modifier.testTag("catalog_tab_categories")
                )
            }

            if (selectedTab == 0) {
                val filtered = remember(products, searchQuery, selectedCategoryId) {
                    products.filter { p ->
                        val catMatch = selectedCategoryId == null || p.categoryId == selectedCategoryId
                        val q = searchQuery.trim().lowercase()
                        val textMatch = q.isBlank() ||
                            p.name.lowercase().contains(q) ||
                            p.nameHi.lowercase().contains(q) ||
                            p.sku.lowercase().contains(q) ||
                            p.searchKeywords.any { it.lowercase().contains(q) }
                        catMatch && textMatch
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            placeholder = { Text(tr(lang, "Search products in Hindi or English...", "हिंदी या अंग्रेज़ी में प्रोडक्ट खोजें...")) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("catalog_search_input")
                        )
                    }

                    if (categories.isNotEmpty()) {
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = selectedCategoryId == null,
                                        onClick = { selectedCategoryId = null },
                                        label = { Text(tr(lang, "All", "सभी")) }
                                    )
                                }
                                items(categories, key = { it.id }) { cat ->
                                    FilterChip(
                                        selected = selectedCategoryId == cat.id,
                                        onClick = { selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id },
                                        label = { Text(if (lang == com.example.util.AppLanguage.HINDI && cat.nameHi.isNotBlank()) cat.nameHi else cat.nameEn) }
                                    )
                                }
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.Inventory2,
                                title = tr(lang, "No products found", "कोई प्रोडक्ट नहीं मिला"),
                                description = tr(lang, "Tap + to add your shop products with purchase & selling prices.", "नया प्रोडक्ट जोड़ने के लिए + बटन दबाएँ।")
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { prod ->
                            val isLowStock = prod.stockQuantity <= prod.minStockAlert
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = isAdmin) { editingProduct = prod }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!prod.imageUri.isNullOrBlank()) {
                                        AsyncImage(
                                            model = prod.imageUri,
                                            contentDescription = prod.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (prod.nameHi.isNotBlank()) "${prod.name} • ${prod.nameHi}" else prod.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${prod.categoryName.ifBlank { "General" }} • SKU: ${prod.sku}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text(
                                                text = "${formatInr(prod.sellingPrice)}/${prod.unit}",
                                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = SmartShopMono),
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            if (isAdmin && prod.purchasePrice > 0) {
                                                Text(
                                                    text = "${tr(lang, "Cost", "लागत")}: ${formatInr(prod.purchasePrice)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = SmartShopMono),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${tr(lang, "Stock", "स्टॉक")}: ${formatQty(prod.stockQuantity)} ${prod.unit}" +
                                                if (isLowStock) " (${tr(lang, "LOW", "कम")})" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isLowStock) StatusRejected else StatusApproved,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (isAdmin) {
                                        Column {
                                            IconButton(onClick = { editingProduct = prod }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit Product")
                                            }
                                            IconButton(onClick = { onDeleteProduct(prod) }) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Product", tint = StatusRejected)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (categories.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.Category,
                                title = tr(lang, "No categories yet", "कोई कैटेगरी नहीं"),
                                description = tr(lang, "Organize products by category (Flour, Dal, Spices, Oils).", "प्रोडक्ट को कैटेगरी में बाँटें।")
                            )
                        }
                    } else {
                        items(categories, key = { it.id }) { cat ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cat.nameEn, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        if (cat.nameHi.isNotBlank()) {
                                            Text(cat.nameHi, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    if (isAdmin) {
                                        Row {
                                            IconButton(onClick = { editingCategory = cat }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit Category")
                                            }
                                            IconButton(onClick = { onDeleteCategory(cat.id) }) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Category", tint = StatusRejected)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showNewProductDialog || editingProduct != null) {
        ProductEditorDialog(
            product = editingProduct,
            categories = categories,
            isBusy = isBusy,
            onDismiss = {
                showNewProductDialog = false
                editingProduct = null
            },
            onSave = { name, nameHi, catId, catName, sku, cost, sell, unit, stock, minAlert, status, imageUri ->
                onSaveProduct(editingProduct?.id, name, nameHi, catId, catName, sku, cost, sell, unit, stock, minAlert, status, imageUri) {
                    showNewProductDialog = false
                    editingProduct = null
                }
            }
        )
    }

    if (showNewCategoryDialog || editingCategory != null) {
        var nameEn by remember(editingCategory) { mutableStateOf(editingCategory?.nameEn.orEmpty()) }
        var nameHi by remember(editingCategory) { mutableStateOf(editingCategory?.nameHi.orEmpty()) }
        AlertDialog(
            onDismissRequest = {
                showNewCategoryDialog = false
                editingCategory = null
            },
            title = { Text(tr(lang, if (editingCategory == null) "New Category" else "Edit Category", "कैटेगरी")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameEn,
                        onValueChange = { nameEn = it },
                        label = { Text(tr(lang, "Category Name (English) *", "कैटेगरी नाम (अंग्रेज़ी) *")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = nameHi,
                        onValueChange = { nameHi = it },
                        label = { Text(tr(lang, "Category Name (Hindi)", "कैटेगरी नाम (हिंदी)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameEn.isNotBlank()) {
                            onSaveCategory(editingCategory?.id, nameEn, nameHi, (categories.size + 1).toLong())
                            showNewCategoryDialog = false
                            editingCategory = null
                        }
                    }
                ) {
                    Text(tr(lang, "Save", "सेव करें"))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showNewCategoryDialog = false
                    editingCategory = null
                }) { Text(tr(lang, "Cancel", "रद्द करें")) }
            }
        )
    }
}

@Composable
private fun ProductEditorDialog(
    product: Product?,
    categories: List<Category>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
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
        imageUri: String?
    ) -> Unit
) {
    val lang = LocalAppLanguage.current
    var name by remember(product) { mutableStateOf(product?.name.orEmpty()) }
    var nameHi by remember(product) { mutableStateOf(product?.nameHi.orEmpty()) }
    var sku by remember(product) { mutableStateOf(product?.sku.orEmpty()) }
    var purchaseStr by remember(product) { mutableStateOf(if (product != null) product.purchasePrice.toString() else "0") }
    var sellingStr by remember(product) { mutableStateOf(if (product != null) product.sellingPrice.toString() else "") }
    var unit by remember(product) { mutableStateOf(product?.unit ?: "KG") }
    var stockStr by remember(product) { mutableStateOf(if (product != null) product.stockQuantity.toString() else "50") }
    var minAlertStr by remember(product) { mutableStateOf(if (product != null) product.minStockAlert.toString() else "5") }
    var status by remember(product) { mutableStateOf(ProductStatus.fromRaw(product?.status)) }
    var selectedCat by remember(product) {
        mutableStateOf(categories.firstOrNull { it.id == product?.categoryId } ?: categories.firstOrNull())
    }
    var imageUri by remember(product) { mutableStateOf(product?.imageUri) }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let { imageUri = it.toString() } }
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (product == null) tr(lang, "Add Product", "नया प्रोडक्ट जोड़ें")
                else tr(lang, "Edit Product & Price", "प्रोडक्ट और कीमत बदलें")
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!imageUri.isNullOrBlank()) {
                        AsyncImage(
                            model = imageUri,
                            contentDescription = "Selected product image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr(lang, "Product Photo", "प्रोडक्ट फोटो"))
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr(lang, "Product Name (English) *", "प्रोडक्ट का नाम (अंग्रेज़ी) *")) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_name_input")
                )
                OutlinedTextField(
                    value = nameHi,
                    onValueChange = { nameHi = it },
                    label = { Text(tr(lang, "Hindi Name (for smart search)", "हिंदी नाम (सर्च के लिए)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sellingStr,
                        onValueChange = { sellingStr = it },
                        label = { Text(tr(lang, "Selling Price ₹ *", "बिक्री कीमत ₹ *")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_selling_price_input")
                    )
                    OutlinedTextField(
                        value = purchaseStr,
                        onValueChange = { purchaseStr = it },
                        label = { Text(tr(lang, "Purchase Cost ₹", "लागत मूल्य ₹")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text(tr(lang, "Unit (KG/Liter/Pkt)", "इकाई")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it },
                        label = { Text("SKU") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stockStr,
                        onValueChange = { stockStr = it },
                        label = { Text(tr(lang, "Stock Qty", "स्टॉक मात्रा")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minAlertStr,
                        onValueChange = { minAlertStr = it },
                        label = { Text(tr(lang, "Min Alert", "न्यूनतम अलर्ट")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (categories.isNotEmpty()) {
                    Text(tr(lang, "Category", "कैटेगरी"), style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(categories, key = { it.id }) { c ->
                            FilterChip(
                                selected = selectedCat?.id == c.id,
                                onClick = { selectedCat = c },
                                label = { Text(if (lang == com.example.util.AppLanguage.HINDI && c.nameHi.isNotBlank()) c.nameHi else c.nameEn) }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProductStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(tr(lang, st.labelEn, st.labelHi)) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sell = sellingStr.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank() && sell >= 0.0) {
                        onSave(
                            name,
                            nameHi,
                            selectedCat?.id.orEmpty(),
                            selectedCat?.nameEn.orEmpty(),
                            sku,
                            purchaseStr.toDoubleOrNull() ?: 0.0,
                            sell,
                            unit.ifBlank { "KG" },
                            stockStr.toDoubleOrNull() ?: 0.0,
                            minAlertStr.toDoubleOrNull() ?: 5.0,
                            status,
                            imageUri
                        )
                    }
                },
                enabled = !isBusy && name.isNotBlank() && sellingStr.isNotBlank(),
                modifier = Modifier.testTag("save_product_confirm_btn")
            ) {
                Text(tr(lang, "Save Product", "सेव करें"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr(lang, "Cancel", "रद्द करें")) }
        }
    )
}
