package com.devraj.pricedropdiary.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.devraj.pricedropdiary.data.DbResult
import com.devraj.pricedropdiary.data.PriceDropRepository
import com.devraj.pricedropdiary.data.entity.Store
import com.devraj.pricedropdiary.domain.FieldResult
import com.devraj.pricedropdiary.domain.Validators
import com.devraj.pricedropdiary.domain.errorOrNull
import com.devraj.pricedropdiary.notify.BuyNotifier
import com.devraj.pricedropdiary.ui.AppViewModelProvider
import com.devraj.pricedropdiary.ui.components.BackButton
import com.devraj.pricedropdiary.ui.components.DropdownField
import com.devraj.pricedropdiary.ui.components.ValidatedField
import com.devraj.pricedropdiary.ui.components.formatMoney
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class LogPriceForm(
    val storeId: Long? = null,
    val price: String = "",
    val date: String = LocalDate.now().toString(),
    val note: String = "",
    val storeError: String? = null,
    val priceError: String? = null,
    val dateError: String? = null,
    val noteError: String? = null,
    val saving: Boolean = false,
    val done: Boolean = false,
    val message: String? = null
)

class LogPriceViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: PriceDropRepository,
    private val notifier: BuyNotifier
) : ViewModel() {
    val productId: Long = checkNotNull(savedStateHandle.get<Long>("productId"))

    private val _form = MutableStateFlow(LogPriceForm())
    val form: StateFlow<LogPriceForm> = _form.asStateFlow()

    val stores: StateFlow<List<Store>> =
        repository.stores.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onStore(id: Long) = _form.update { it.copy(storeId = id, storeError = null) }
    fun onPrice(v: String) = _form.update { it.copy(price = v, priceError = null) }
    fun onDate(v: String) = _form.update { it.copy(date = v, dateError = null) }
    fun onNote(v: String) = _form.update { it.copy(note = v, noteError = null) }
    fun messageShown() = _form.update { it.copy(message = null) }

    fun save() {
        val f = _form.value
        if (f.saving) return // ignore double taps
        val store = Validators.required(f.storeId, "store")
        val price = Validators.price(f.price)
        val date = Validators.observedDate(f.date)
        val note = Validators.note(f.note)

        if (store !is FieldResult.Valid || price !is FieldResult.Valid ||
            date !is FieldResult.Valid || note !is FieldResult.Valid
        ) {
            _form.update {
                it.copy(
                    storeError = store.errorOrNull,
                    priceError = price.errorOrNull,
                    dateError = date.errorOrNull,
                    noteError = note.errorOrNull
                )
            }
            return
        }

        _form.update { it.copy(saving = true) }
        viewModelScope.launch {
            when (val r = repository.logPrice(productId, store.value, price.value, date.value, note.value)) {
                is DbResult.Ok -> {
                    // Smart buy signal: post a local notification for each new deal at this store.
                    r.value.forEach { notifier.notify(it) }
                    _form.update { it.copy(saving = false, done = true) }
                }
                is DbResult.Error -> _form.update { it.copy(saving = false, message = r.message) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogPriceScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    onManageStores: () -> Unit,
    viewModel: LogPriceViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val stores by viewModel.stores.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(form.done) { if (form.done) onDone() }
    LaunchedEffect(form.message) {
        form.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Log a price") }, navigationIcon = { BackButton(onBack) }) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val selected = stores.firstOrNull { it.storeId == form.storeId }
            DropdownField(
                label = "Store *",
                options = stores,
                selectedLabel = selected?.storeName ?: "",
                optionLabel = { it.storeName },
                onSelect = { viewModel.onStore(it.storeId) },
                error = form.storeError,
                tag = "log-store",
                modifier = Modifier.fillMaxWidth()
            )
            if (stores.isEmpty()) {
                OutlinedButton(onClick = onManageStores) { Text("Add a store first") }
            }
            ValidatedField(
                value = form.price,
                onValueChange = viewModel::onPrice,
                label = "Price *",
                error = form.priceError,
                tag = "log-price-value",
                keyboardType = KeyboardType.Decimal,
                placeholder = "e.g. 249.99"
            )
            ValidatedField(
                value = form.date,
                onValueChange = viewModel::onDate,
                label = "Date seen * (YYYY-MM-DD)",
                error = form.dateError,
                tag = "log-date"
            )
            ValidatedField(
                value = form.note,
                onValueChange = viewModel::onNote,
                label = "Note (optional)",
                error = form.noteError,
                tag = "log-note",
                placeholder = "e.g. clearance sale",
                singleLine = false
            )
            Button(
                onClick = viewModel::save,
                enabled = !form.saving,
                modifier = Modifier.fillMaxWidth().testTag("save-price")
            ) {
                Text(if (form.price.isBlank()) "Save price" else "Save ${formatPreview(form.price)}")
            }
        }
    }
}

private fun formatPreview(raw: String): String =
    when (val r = Validators.price(raw)) {
        is FieldResult.Valid -> formatMoney(r.value)
        is FieldResult.Invalid -> "price"
    }
