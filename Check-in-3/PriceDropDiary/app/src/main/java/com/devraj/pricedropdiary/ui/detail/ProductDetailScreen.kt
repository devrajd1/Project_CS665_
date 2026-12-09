package com.devraj.pricedropdiary.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.devraj.pricedropdiary.data.DbResult
import com.devraj.pricedropdiary.data.PriceDropRepository
import com.devraj.pricedropdiary.data.model.BuySignal
import com.devraj.pricedropdiary.data.model.HistoryRow
import com.devraj.pricedropdiary.data.model.ProductSummary
import com.devraj.pricedropdiary.ui.AppViewModelProvider
import com.devraj.pricedropdiary.ui.components.BackButton
import com.devraj.pricedropdiary.ui.components.ConfirmDialog
import com.devraj.pricedropdiary.ui.components.formatMoney
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DetailState(
    val summary: ProductSummary? = null,
    val history: List<HistoryRow> = emptyList(),
    val signals: List<BuySignal> = emptyList(),
    val message: String? = null
)

class ProductDetailViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: PriceDropRepository
) : ViewModel() {
    val productId: Long = checkNotNull(savedStateHandle.get<Long>("productId"))
    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<DetailState> = combine(
        repository.productSummary(productId),
        repository.history(productId),
        repository.buySignals,
        message
    ) { summary, history, signals, msg ->
        DetailState(summary, history, signals.filter { it.productId == productId }, msg)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailState())

    fun deleteObservation(obsId: Long) {
        viewModelScope.launch {
            val r = repository.deleteObservation(obsId)
            message.value = if (r is DbResult.Error) r.message else "Price deleted"
        }
    }

    fun messageShown() {
        message.value = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onLogPrice: (Long) -> Unit,
    viewModel: ProductDetailViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<HistoryRow?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.summary?.productName ?: "Product") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = { onEdit(viewModel.productId) }, modifier = Modifier.testTag("edit-product")) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit product")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onLogPrice(viewModel.productId) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Log a price") },
                modifier = Modifier.testTag("log-price")
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            state.summary?.let { s -> item { StatsCard(s) } }

            items(state.signals, key = { "sig-${it.storeId}" }) { signal ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth().testTag("signal-${signal.storeName}")
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("BUY NOW at ${signal.storeName}", fontWeight = FontWeight.Bold)
                        Text("${formatMoney(signal.price)} on ${signal.observedDate} · ${signal.reason}")
                    }
                }
            }

            item {
                Text(
                    "Price history",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            if (state.history.isEmpty()) {
                item { Text("No prices yet. Tap \"Log a price\".") }
            }
            items(state.history, key = { it.obsId }) { row ->
                Row(
                    Modifier.fillMaxWidth().testTag("history-${row.obsId}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("${row.storeName} · ${formatMoney(row.price)}", fontWeight = FontWeight.Medium)
                        Text(
                            row.observedDate + (row.note?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    IconButton(onClick = { pendingDelete = row }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete price ${row.obsId}")
                    }
                }
                HorizontalDivider()
            }
        }
    }

    pendingDelete?.let { row ->
        ConfirmDialog(
            title = "Delete this price?",
            text = "${row.storeName} ${formatMoney(row.price)} on ${row.observedDate}. Lowest, average and the buy signal will be recalculated.",
            confirmLabel = "Delete",
            onConfirm = { viewModel.deleteObservation(row.obsId) },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun StatsCard(s: ProductSummary) {
    Card(Modifier.fillMaxWidth().testTag("stats-card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(s.categoryName ?: "Uncategorized", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("Lowest", formatMoney(s.lowestPrice), "stat-low")
                Stat("Average", formatMoney(s.averagePrice), "stat-avg")
                Stat("Prices", "${s.observations}", "stat-count")
                Stat("Target", formatMoney(s.targetPrice), "stat-target")
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, tag: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Text(value, style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag(tag))
    }
}
