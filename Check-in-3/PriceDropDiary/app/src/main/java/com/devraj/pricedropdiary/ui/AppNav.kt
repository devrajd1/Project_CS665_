package com.devraj.pricedropdiary.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.devraj.pricedropdiary.ui.categories.CategoriesScreen
import com.devraj.pricedropdiary.ui.detail.LogPriceScreen
import com.devraj.pricedropdiary.ui.detail.ProductDetailScreen
import com.devraj.pricedropdiary.ui.products.ProductEditScreen
import com.devraj.pricedropdiary.ui.products.ProductListScreen
import com.devraj.pricedropdiary.ui.signals.BuySignalsScreen
import com.devraj.pricedropdiary.ui.stores.StoresScreen

object Routes {
    const val PRODUCTS = "products"
    const val EDIT = "product/edit?productId={productId}"
    const val DETAIL = "product/{productId}"
    const val LOG = "product/{productId}/log"
    const val STORES = "stores"
    const val CATEGORIES = "categories"
    const val SIGNALS = "signals"

    fun edit(productId: Long = -1L) = "product/edit?productId=$productId"
    fun detail(productId: Long) = "product/$productId"
    fun log(productId: Long) = "product/$productId/log"
}

@Composable
fun PriceDropNavHost() {
    val nav = rememberNavController()
    val idArg = navArgument("productId") { type = NavType.LongType }

    NavHost(navController = nav, startDestination = Routes.PRODUCTS) {
        composable(Routes.PRODUCTS) {
            ProductListScreen(
                onAddProduct = { nav.navigate(Routes.edit()) },
                onOpenProduct = { nav.navigate(Routes.detail(it)) },
                onOpenStores = { nav.navigate(Routes.STORES) },
                onOpenCategories = { nav.navigate(Routes.CATEGORIES) },
                onOpenSignals = { nav.navigate(Routes.SIGNALS) }
            )
        }
        composable(
            Routes.EDIT,
            arguments = listOf(navArgument("productId") { type = NavType.LongType; defaultValue = -1L })
        ) {
            ProductEditScreen(
                onBack = { nav.popBackStack() },
                onSaved = { nav.popBackStack() },
                onDeleted = { nav.popBackStack(Routes.PRODUCTS, inclusive = false) }
            )
        }
        composable(Routes.DETAIL, arguments = listOf(idArg)) {
            ProductDetailScreen(
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate(Routes.edit(it)) },
                onLogPrice = { nav.navigate(Routes.log(it)) }
            )
        }
        composable(Routes.LOG, arguments = listOf(idArg)) {
            LogPriceScreen(
                onBack = { nav.popBackStack() },
                onDone = { nav.popBackStack() },
                onManageStores = { nav.navigate(Routes.STORES) }
            )
        }
        composable(Routes.STORES) { StoresScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.CATEGORIES) { CategoriesScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.SIGNALS) {
            BuySignalsScreen(
                onBack = { nav.popBackStack() },
                onOpenProduct = { nav.navigate(Routes.detail(it)) }
            )
        }
    }
}
