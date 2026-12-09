package com.devraj.pricedropdiary.ui.stores

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.devraj.pricedropdiary.data.DbResult
import com.devraj.pricedropdiary.data.PriceDropRepository
import com.devraj.pricedropdiary.data.model.StoreWithCount
import com.devraj.pricedropdiary.domain.FieldResult
import com.devraj.pricedropdiary.domain.Validators
import com.devraj.pricedropdiary.ui.AppViewModelProvider
import com.devraj.pricedropdiary.ui.components.BackButton
import com.devraj.pricedropdiary.ui.components.ConfirmDialog
import com.devraj.pricedropdiary.ui.components.ValidatedField
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StoreForm(
    val name: String = "",
    val online: Boolean = false,
    val nameError: String? = null,
    val message: String? = null
)

class StoresViewModel(private val repository: PriceDropRepository) : ViewModel() {
    val stores: StateFlow<List<StoreWithCount>> =
        repository.storesWithCounts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _form = MutableStateFlow(StoreForm())
    val form: StateFlow<StoreForm> = _form.asStateFlow()

    fun onName(v: String) = _form.update { it.copy(name = v, nameError = null) }
    fun onOnline(v: Boolean) = _form.update { it.copy(online = v) }
    fun messageShown() = _form.update { it.copy(message = null) }

    fun add() {
        val name = Validators.storeName(_form.value.name)
        if (name is FieldResult.Invalid) {
            _form.update { it.copy(nameError = name.message) }
            return
        }
        val clean = (name as FieldResult.Valid).value
        viewModelScope.launch {
            when (val r = repository.addStore(clean, _form.value.online)) {
                is DbResult.Ok -> _form.update { StoreForm(message = "Added $clean") }
                // duplicate name is shown under the field, other DB errors in a snackbar
                is DbResult.Error -> _form.update {
                    if (r.message.contains("already exists")) it.copy(nameError = r.message)
                    else it.copy(message = r.message)
                }
            }
        }
    }

    fun delete(store: StoreWithCount) {
        viewModelScope.launch {
            val r = repository.deleteStore(store.storeId)
            _form.update {
                it.copy(message = if (r is DbResult.Error) r.message else "Deleted ${store.storeName}")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoresScreen(
    onBack: () -> Unit,
    viewModel: StoresViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val stores by viewModel.stores.collectAsStateWithLifecycle()
    val form by viewModel.form.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<StoreWithCount?>(null) }

    LaunchedEffect(form.message) {
        form.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Stores") }, navigationIcon = { BackButton(onBack) }) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Add a store", style = MaterialTheme.typography.titleMedium)
                        ValidatedField(
                            value = form.name,
                            onValueChange = viewModel::onName,
                            label = "Store name *",
                            error = form.nameError,
                            tag = "store-name"
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Online store", modifier = Modifier.weight(1f))
                            Switch(
                                checked = form.online,
                                onCheckedChange = viewModel::onOnline,
                                modifier = Modifier.testTag("store-online")
                            )
                        }
                        Button(
                            onClick = viewModel::add,
                            modifier = Modifier.fillMaxWidth().testTag("add-store")
                        ) { Text("Add store") }
                    }
                }
            }
            items(stores, key = { it.storeId }) { store ->
                Row(
                    Modifier.fillMaxWidth().testTag("store-${store.storeName}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(store.storeName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            (if (store.isOnline) "Online" else "Physical") + " · ${store.observationCount} prices",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = { pendingDelete = store }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete ${store.storeName}")
                    }
                }
                HorizontalDivider()
            }
        }
    }

    pendingDelete?.let { store ->
        ConfirmDialog(
            title = "Delete ${store.storeName}?",
            text = "This also deletes its ${store.observationCount} logged price(s) (ON DELETE CASCADE).",
            confirmLabel = "Delete",
            onConfirm = { viewModel.delete(store) },
            onDismiss = { pendingDelete = null }
        )
    }
}
