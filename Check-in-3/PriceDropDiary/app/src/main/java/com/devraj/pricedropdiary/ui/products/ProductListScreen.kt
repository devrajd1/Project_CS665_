package com.devraj.pricedropdiary.ui.products

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.devraj.pricedropdiary.data.PriceDropRepository
import com.devraj.pricedropdiary.data.entity.Category
import com.devraj.pricedropdiary.data.model.ProductSummary
import com.devraj.pricedropdiary.ui.AppViewModelProvider
import com.devraj.pricedropdiary.ui.components.formatMoney
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class ProductListState(
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: Long? = null,
    val products: List<ProductSummary> = emptyList(),
    val buyNowProductIds: Set<Long> = emptySet(),
    val signalCount: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class ProductListViewModel(repository: PriceDropRepository) : ViewModel() {
    private val selectedCategory = MutableStateFlow<Long?>(null)

    val state: StateFlow<ProductListState> = combine(
        repository.categories,
        selectedCategory,
        selectedCategory.flatMapLatest { repository.productSummaries(it) },
        repository.buySignals
    ) { categories, selected, products, signals ->
        ProductListState(
            categories = categories,
            selectedCategoryId = selected,
            products = products,
            buyNowProductIds = signals.map { it.productId }.toSet(),
            signalCount = signals.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProductListState())

    fun selectCategory(categoryId: Long?) {
        selectedCategory.value = categoryId
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductListScreen(
    onAddProduct: () -> Unit,
    onOpenProduct: (Long) -> Unit,
    onOpenStores: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenSignals: () -> Unit,
    viewModel: ProductListViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PriceDrop Diary") },
                actions = {
                    IconButton(onClick = onOpenSignals, modifier = Modifier.testTag("nav-signals")) {
                        BadgedBox(badge = {
                            if (state.signalCount > 0) Badge { Text("${state.signalCount}") }
                        }) { Icon(Icons.Filled.Notifications, contentDescription = "Buy-now signals") }
                    }
                    IconButton(onClick = onOpenStores, modifier = Modifier.testTag("nav-stores")) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = "Stores")
                    }
                    IconButton(onClick = onOpenCategories, modifier = Modifier.testTag("nav-categories")) {
                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Categories")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddProduct, modifier = Modifier.testTag("add-product")) {
                Icon(Icons.Filled.Add, contentDescription = "Add product")
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // Category filter (Check-in 1 Query 2 / Check-in 2 Check 1)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = state.selectedCategoryId == null,
                        onClick = { viewModel.selectCategory(null) },
                        label = { Text("All") },
                        modifier = Modifier.testTag("filter-All")
                    )
                }
                items(state.categories, key = { it.categoryId }) { category ->
                    FilterChip(
                        selected = state.selectedCategoryId == category.categoryId,
                        onClick = { viewModel.selectCategory(category.categoryId) },
                        label = { Text(category.categoryName) },
                        modifier = Modifier.testTag("filter-${category.categoryName}")
                    )
                }
            }

            if (state.products.isEmpty()) {
                Text(
                    "No products here yet. Tap + to add one.",
                    modifier = Modifier.padding(24.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("product-list")
            ) {
                items(state.products, key = { it.productId }) { product ->
                    ProductCard(
                        product = product,
                        buyNow = product.productId in state.buyNowProductIds,
                        onClick = { onOpenProduct(product.productId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductCard(product: ProductSummary, buyNow: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("product-${product.productName}"),
        colors = if (buyNow) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else CardDefaults.cardColors()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    product.productName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (buyNow) {
                    Spacer(Modifier.width(8.dp))
                    Badge(containerColor = MaterialTheme.colorScheme.primary) {
                        Text("BUY NOW", modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
            }
            Text(
                "${product.categoryName ?: "Uncategorized"} · Target ${
                    product.targetPrice?.let { formatMoney(it) } ?: "none"
                }",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                if (product.observations == 0) "No prices logged yet"
                else "Low ${formatMoney(product.lowestPrice)} · Avg ${formatMoney(product.averagePrice)} · ${product.observations} obs",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
