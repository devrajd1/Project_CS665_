package com.devraj.pricedropdiary.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Room entities = the Check-in 2 3NF tables, mapped one-to-one.
 * Table and column names are kept identical to the Check-in 2 SQL so the same
 * validation queries still run against the database the app creates.
 *
 * Room cannot express CHECK constraints, so the CHECK rules from Check-in 2 are
 * restored as triggers in PriceDropDatabase.IntegrityCallback.
 */

@Entity(
    tableName = "Category",
    indices = [Index(value = ["category_name"], unique = true)]
)
data class Category(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "category_id") val categoryId: Long = 0,
    @ColumnInfo(name = "category_name") val categoryName: String
)

@Entity(
    tableName = "Product",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["category_id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index(value = ["category_id"])]
)
data class Product(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "product_id") val productId: Long = 0,
    @ColumnInfo(name = "product_name") val productName: String,
    @ColumnInfo(name = "category_id") val categoryId: Long?,
    @ColumnInfo(name = "target_price") val targetPrice: Double?
)

@Entity(
    tableName = "Store",
    indices = [Index(value = ["store_name"], unique = true)]
)
data class Store(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "store_id") val storeId: Long = 0,
    @ColumnInfo(name = "store_name") val storeName: String,
    // Room stores Boolean as INTEGER 0/1, matching is_online IN (0,1)
    @ColumnInfo(name = "is_online", defaultValue = "0") val isOnline: Boolean = false
)

@Entity(
    tableName = "PriceObservation",
    foreignKeys = [
        ForeignKey(
            entity = Product::class,
            parentColumns = ["product_id"],
            childColumns = ["product_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Store::class,
            parentColumns = ["store_id"],
            childColumns = ["store_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        // One price per product / store / day (Check-in 1 rule). This unique index
        // also serves the latest-price lookup, so the separate idx_observation_*
        // index from Check-in 2 is not needed.
        Index(value = ["product_id", "store_id", "observed_date"], unique = true),
        Index(value = ["store_id"])
    ]
)
data class PriceObservation(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "obs_id") val obsId: Long = 0,
    @ColumnInfo(name = "product_id") val productId: Long,
    @ColumnInfo(name = "store_id") val storeId: Long,
    @ColumnInfo(name = "price") val price: Double,
    @ColumnInfo(name = "observed_date") val observedDate: String, // ISO yyyy-MM-dd
    @ColumnInfo(name = "note") val note: String?
)
