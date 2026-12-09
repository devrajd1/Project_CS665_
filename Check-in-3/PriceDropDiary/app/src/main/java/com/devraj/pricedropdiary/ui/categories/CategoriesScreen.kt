package com.devraj.pricedropdiary.ui.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.devraj.pricedropdiary.data.model.CategoryWithCount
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

data class CategoryForm(val name: String = "", val nameError: String? = null, val message: String? = null)

class CategoriesViewModel(private val repository: PriceDropRepository) : ViewModel() {
    val categories: StateFlow<List<CategoryWithCount>> =
        repository.categoriesWithCounts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _form = MutableStateFlow(CategoryForm())
    val form: StateFlow<CategoryForm> = _form.asStateFlow()

    fun onName(v: String) = _form.update { it.copy(name = v, nameError = null) }
    fun messageShown() = _form.update { it.copy(message = null) }

    fun add() {
        val name = Validators.categoryName(_form.value.name)
        if (name is FieldResult.Invalid) {
            _form.update { it.copy(nameError = name.message) }
            return
        }
        val clean = (name as FieldResult.Valid).value
        viewModelScope.launch {
            when (val r = repository.addCategory(clean)) {
                is DbResult.Ok -> _form.update { CategoryForm(message = "Added $clean") }
                is DbResult.Error -> _form.update { it.copy(nameError = r.message) }
            }
        }
    }

    fun delete(category: CategoryWithCount) {
        viewModelScope.launch {
            val r = repository.deleteCategory(category.categoryId)
            _form.update {
                it.copy(message = if (r is DbResult.Error) r.message else "Deleted ${category.categoryName}")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    viewModel: CategoriesViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val form by viewModel.form.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<CategoryWithCount?>(null) }

    LaunchedEffect(form.message) {
        form.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Categories") }, navigationIcon = { BackButton(onBack) }) },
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
                        Text("Add a category", style = MaterialTheme.typography.titleMedium)
                        ValidatedField(
                            value = form.name,
                            onValueChange = viewModel::onName,
                            label = "Category name *",
                            error = form.nameError,
                            tag = "category-name"
                        )
                        Button(
                            onClick = viewModel::add,
                            modifier = Modifier.fillMaxWidth().testTag("add-category")
                        ) { Text("Add category") }
                    }
                }
            }
            items(categories, key = { it.categoryId }) { c ->
                Row(
                    Modifier.fillMaxWidth().testTag("category-${c.categoryName}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(c.categoryName, style = MaterialTheme.typography.titleSmall)
                        Text("${c.productCount} product(s)", style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { pendingDelete = c }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete ${c.categoryName}")
                    }
                }
                HorizontalDivider()
            }
        }
    }

    pendingDelete?.let { c ->
        ConfirmDialog(
            title = "Delete ${c.categoryName}?",
            text = "Its ${c.productCount} product(s) are kept and become Uncategorized (ON DELETE SET NULL).",
            confirmLabel = "Delete",
            onConfirm = { viewModel.delete(c) },
            onDismiss = { pendingDelete = null }
        )
    }
}
