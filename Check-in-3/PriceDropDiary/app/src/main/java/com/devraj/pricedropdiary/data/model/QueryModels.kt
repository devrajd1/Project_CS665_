package com.devraj.pricedropdiary.data.model

/*
 * Read-only result shapes for the @Query methods.
 * Room maps each SQL column alias onto the property with the same name.
 * Nothing here is stored: lowest/average/count and the buy signal are computed.
 */

/** Product list / stats card row (Check-in 1 Query 1 + Query 4). */
data class ProductSummary(
    val productId: Long,
    val productName: String,
    val categoryId: Long?,
    val categoryName: String?,
    val targetPrice: Double?,
    val lowestPrice: Double?,
    val averagePrice: Double?,
    val observations: Int
)

/** Price history row with store name (Check-in 1 Query 3). */
data class HistoryRow(
    val obsId: Long,
    val storeId: Long,
    val storeName: String,
    val price: Double,
    val observedDate: String,
    val note: String?
)

/** Smart buy-now signal (Check-in 1 Query 5 / Check-in 2 Check 4). */
data class BuySignal(
    val productId: Long,
    val productName: String,
    val storeId: Long,
    val storeName: String,
    val price: Double,
    val observedDate: String,
    val reason: String // "Target hit" or "Historical deal"
)

/** Store row with how many observations a delete would cascade to. */
data class StoreWithCount(
    val storeId: Long,
    val storeName: String,
    val isOnline: Boolean,
    val observationCount: Int
)

/** Category row with how many products use it. */
data class CategoryWithCount(
    val categoryId: Long,
    val categoryName: String,
    val productCount: Int
)
