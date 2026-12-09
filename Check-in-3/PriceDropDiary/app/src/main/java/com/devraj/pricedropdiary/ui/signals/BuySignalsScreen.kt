package com.devraj.pricedropdiary.ui.signals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.devraj.pricedropdiary.data.PriceDropRepository
import com.devraj.pricedropdiary.data.model.BuySignal
import com.devraj.pricedropdiary.ui.AppViewModelProvider
import com.devraj.pricedropdiary.ui.components.BackButton
import com.devraj.pricedropdiary.ui.components.formatMoney
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class BuySignalsViewModel(repository: PriceDropRepository) : ViewModel() {
    val signals: StateFlow<List<BuySignal>> =
        repository.buySignals.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuySignalsScreen(
    onBack: () -> Unit,
    onOpenProduct: (Long) -> Unit,
    viewModel: BuySignalsViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val signals by viewModel.signals.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { TopAppBar(title = { Text("Buy-now signals") }, navigationIcon = { BackButton(onBack) }) }
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    "Only the latest price at each store counts. It triggers when it is at or below your " +
                        "target, or within 5% of the lowest price ever logged and below the average " +
                        "(needs 3+ prices).",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (signals.isEmpty()) item { Text("No deals right now.") }
            items(signals, key = { "${it.productId}-${it.storeId}" }) { s ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenProduct(s.productId) }
                        .testTag("buy-${s.productName}-${s.storeName}")
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(s.productName, fontWeight = FontWeight.Bold)
                        Text("${formatMoney(s.price)} at ${s.storeName} on ${s.observedDate}")
                        Text(s.reason, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
