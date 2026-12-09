package com.devraj.pricedropdiary.ui.products

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.devraj.pricedropdiary.data.entity.Category
import com.devraj.pricedropdiary.domain.FieldResult
import com.devraj.pricedropdiary.domain.Validators
import com.devraj.pricedropdiary.domain.errorOrNull
import com.devraj.pricedropdiary.ui.AppViewModelProvider
import com.devraj.pricedropdiary.ui.components.BackButton
import com.devraj.pricedropdiary.ui.components.ConfirmDialog
import com.devraj.pricedropdiary.ui.components.DropdownField
import com.devraj.pricedropdiary.ui.components.ValidatedField
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProductForm(
    val name: String = "",
    val categoryId: Long? = null,
    val target: String = "",
    val nameError: String? = null,
    val targetError: String? = null,
    val isEdit: Boolean = false,
    val loaded: Boolean = false,
    val done: Boolean = false,
    val deleted: Boolean = false,
    val message: String? = null
)

class ProductEditViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: PriceDropRepository
) : ViewModel() {
    private val productId: Long = savedStateHandle.get<Long>("productId") ?: -1L

    private val _form = MutableStateFlow(ProductForm(isEdit = productId > 0, loaded = productId <= 0))
    val form: StateFlow<ProductForm> = _form.asStateFlow()

    val categories: StateFlow<List<Category>> =
        repository.categories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        if (productId > 0) viewModelScope.launch {
            repository.getProduct(productId)?.let { p ->
                _form.update {
                    it.copy(
                        name = p.productName,
                        categoryId = p.categoryId,
                        target = p.targetPrice?.let { t -> String.format(java.util.Locale.US, "%.2f", t) } ?: "",
                        loaded = true
                    )
                }
            }
        }
    }

    // Clear a field's error as soon as the user edits it.
    fun onName(v: String) = _form.update { it.copy(name = v, nameError = null) }
    fun onTarget(v: String) = _form.update { it.copy(target = v, targetError = null) }
    fun onCategory(id: Long?) = _form.update { it.copy(categoryId = id) }
    fun messageShown() = _form.update { it.copy(message = null) }

    fun save() {
        val f = _form.value
        val name = Validators.productName(f.name)
        val target = Validators.targetPrice(f.target)
        if (name !is FieldResult.Valid || target !is FieldResult.Valid) {
            // stop here: nothing invalid ever reaches the database
            _form.update { it.copy(nameError = name.errorOrNull, targetError = target.errorOrNull) }
            return
        }
        viewModelScope.launch {
            val result = if (productId > 0) {
                repository.updateProduct(productId, name.value, f.categoryId, target.value)
            } else {
                repository.addProduct(name.value, f.categoryId, target.value)
            }
            when (result) {
                is DbResult.Ok -> _form.update { it.copy(done = true) }
                is DbResult.Error -> _form.update { it.copy(message = result.message) }
            }
        }
    }

    fun delete() {
        viewModelScope.launch {
            when (val r = repository.deleteProduct(productId)) {
                is DbResult.Ok -> _form.update { it.copy(deleted = true) }
                is DbResult.Error -> _form.update { it.copy(message = r.message) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductEditScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onDeleted: () -> Unit,
    viewModel: ProductEditViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(form.done) { if (form.done) onSaved() }
    LaunchedEffect(form.deleted) { if (form.deleted) onDeleted() }
    LaunchedEffect(form.message) {
        form.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (form.isEdit) "Edit product" else "Add product") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (form.isEdit) {
                        IconButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("delete-product")) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete product")
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ValidatedField(
                value = form.name,
                onValueChange = viewModel::onName,
                label = "Product name *",
                error = form.nameError,
                tag = "product-name"
            )
            val selectedCategory = categories.firstOrNull { it.categoryId == form.categoryId }
            DropdownField(
                label = "Category",
                options = categories,
                selectedLabel = selectedCategory?.categoryName ?: "Uncategorized",
                optionLabel = { it.categoryName },
                onSelect = { viewModel.onCategory(it.categoryId) },
                error = null,
                tag = "product-category",
                modifier = Modifier.fillMaxWidth(),
                leadingOption = "Uncategorized" to { viewModel.onCategory(null) }
            )
            ValidatedField(
                value = form.target,
                onValueChange = viewModel::onTarget,
                label = "Target price (optional)",
                error = form.targetError,
                tag = "product-target",
                keyboardType = KeyboardType.Decimal,
                placeholder = "e.g. 250.00"
            )
            Text(
                "Leave the target empty if you don't know a good price yet. The app will still flag " +
                    "historical deals once you have 3 or more prices.",
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                onClick = viewModel::save,
                enabled = form.loaded,
                modifier = Modifier.fillMaxWidth().testTag("save-product")
            ) { Text("Save") }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete ${form.name}?",
            text = "This also deletes every price logged for it (ON DELETE CASCADE). This can't be undone.",
            confirmLabel = "Delete",
            onConfirm = viewModel::delete,
            onDismiss = { confirmDelete = false }
        )
    }
}
