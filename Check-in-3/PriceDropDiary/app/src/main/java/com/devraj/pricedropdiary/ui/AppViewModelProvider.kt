package com.devraj.pricedropdiary.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.devraj.pricedropdiary.PriceDropApp
import com.devraj.pricedropdiary.ui.categories.CategoriesViewModel
import com.devraj.pricedropdiary.ui.detail.LogPriceViewModel
import com.devraj.pricedropdiary.ui.detail.ProductDetailViewModel
import com.devraj.pricedropdiary.ui.products.ProductEditViewModel
import com.devraj.pricedropdiary.ui.products.ProductListViewModel
import com.devraj.pricedropdiary.ui.signals.BuySignalsViewModel
import com.devraj.pricedropdiary.ui.stores.StoresViewModel

/** Builds every ViewModel with the shared repository (and nav arguments via SavedStateHandle). */
object AppViewModelProvider {
    val Factory: ViewModelProvider.Factory = viewModelFactory {
        initializer { ProductListViewModel(app().container.repository) }
        initializer { ProductEditViewModel(createSavedStateHandle(), app().container.repository) }
        initializer { ProductDetailViewModel(createSavedStateHandle(), app().container.repository) }
        initializer {
            LogPriceViewModel(createSavedStateHandle(), app().container.repository, app().container.notifier)
        }
        initializer { StoresViewModel(app().container.repository) }
        initializer { CategoriesViewModel(app().container.repository) }
        initializer { BuySignalsViewModel(app().container.repository) }
    }
}

private fun CreationExtras.app(): PriceDropApp =
    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as PriceDropApp
