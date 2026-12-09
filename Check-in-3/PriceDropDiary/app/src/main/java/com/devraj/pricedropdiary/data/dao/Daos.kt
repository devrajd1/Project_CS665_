package com.devraj.pricedropdiary.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.devraj.pricedropdiary.data.entity.Category
import com.devraj.pricedropdiary.data.entity.PriceObservation
import com.devraj.pricedropdiary.data.entity.Product
import com.devraj.pricedropdiary.data.entity.Store
import com.devraj.pricedropdiary.data.model.BuySignal
import com.devraj.pricedropdiary.data.model.CategoryWithCount
import com.devraj.pricedropdiary.data.model.HistoryRow
import com.devraj.pricedropdiary.data.model.ProductSummary
import com.devraj.pricedropdiary.data.model.StoreWithCount
import kotlinx.coroutines.flow.Flow

/*
 * DAOs: the hand-written SQL that Room checks at compile time.
 * Every write uses OnConflictStrategy.ABORT on purpose (see the Check-in 3
 * roadblock: REPLACE silently deleted rows and cascaded to the price history).
 */

// ---------- Product summary (list screen + stats card) ----------
private const val PRODUCT_SUMMARY_SELECT = """
    SELECT p.product_id      AS productId,
           p.product_name    AS productName,
           p.category_id     AS categoryId,
           c.category_name   AS categoryName,
           p.target_price    AS targetPrice,
           MIN(o.price)      AS lowestPrice,
           AVG(o.price)      AS averagePrice,
           COUNT(o.obs_id)   AS observations
    FROM Product p
    LEFT JOIN Category c         ON c.category_id = p.category_id
    LEFT JOIN PriceObservation o ON o.product_id  = p.product_id
"""

// ---------- Smart buy-now rule (exact Check-in 1 rule) ----------
// latest price per product/store; Target hit OR (n>=3 AND price<=1.05*low AND price<avg)
private const val BUY_SIGNAL_SELECT = """
    SELECT p.product_id     AS productId,
           p.product_name   AS productName,
           s.store_id       AS storeId,
           s.store_name     AS storeName,
           l.price          AS price,
           l.observed_date  AS observedDate,
           CASE WHEN p.target_price IS NOT NULL AND l.price <= p.target_price
                THEN 'Target hit' ELSE 'Historical deal' END AS reason
    FROM PriceObservation l
    JOIN Product p ON p.product_id = l.product_id
    JOIN Store   s ON s.store_id   = l.store_id
    JOIN (SELECT product_id, MIN(price) AS low, AVG(price) AS avg_price, COUNT(*) AS n
          FROM PriceObservation GROUP BY product_id) t
         ON t.product_id = l.product_id
    WHERE NOT EXISTS (SELECT 1 FROM PriceObservation newer
                      WHERE newer.product_id = l.product_id
                        AND newer.store_id   = l.store_id
                        AND newer.observed_date > l.observed_date)
      AND (   (p.target_price IS NOT NULL AND l.price <= p.target_price)
           OR (t.n >= 3 AND l.price <= 1.05 * t.low AND l.price < t.avg_price))
"""

@Dao
interface CategoryDao {
    @Query("SELECT * FROM Category ORDER BY category_name COLLATE NOCASE")
    fun observeAll(): Flow<List<Category>>

    @Query(
        """SELECT c.category_id AS categoryId, c.category_name AS categoryName,
                  COUNT(p.product_id) AS productCount
           FROM Category c LEFT JOIN Product p ON p.category_id = c.category_id
           GROUP BY c.category_id ORDER BY c.category_name COLLATE NOCASE"""
    )
    fun observeWithCounts(): Flow<List<CategoryWithCount>>

    @Query("SELECT COUNT(*) FROM Category WHERE category_name = :name COLLATE NOCASE")
    suspend fun countByName(name: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: Category): Long

    @Query("DELETE FROM Category WHERE category_id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface ProductDao {
    @Query(
        PRODUCT_SUMMARY_SELECT +
            " WHERE (:categoryId IS NULL OR p.category_id = :categoryId)" +
            " GROUP BY p.product_id ORDER BY p.product_name COLLATE NOCASE"
    )
    fun observeSummaries(categoryId: Long?): Flow<List<ProductSummary>>

    @Query(PRODUCT_SUMMARY_SELECT + " WHERE p.product_id = :productId GROUP BY p.product_id")
    fun observeSummary(productId: Long): Flow<ProductSummary?>

    @Query("SELECT * FROM Product WHERE product_id = :productId")
    suspend fun getById(productId: Long): Product?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(product: Product): Long

    /** UPDATE ... WHERE product_id = ? : keeps the row, so price history survives. */
    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun update(product: Product): Int

    @Delete
    suspend fun delete(product: Product): Int

    /**
     * ROADBLOCK REPRODUCTION ONLY: the original "upsert" from early development. Never called by the app.
     * Room generates "INSERT OR REPLACE INTO `Product` ...". SQLite performs REPLACE as
     * DELETE old row + INSERT new row, and the DELETE fires ON DELETE CASCADE on PriceObservation.
     * Used by PriceDropDatabaseTest.legacyUpsert_wipesHistory_demonstratesTheBug().
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLegacyDoNotUse(product: Product): Long
}

@Dao
interface StoreDao {
    @Query("SELECT * FROM Store ORDER BY store_name COLLATE NOCASE")
    fun observeAll(): Flow<List<Store>>

    @Query(
        """SELECT s.store_id AS storeId, s.store_name AS storeName, s.is_online AS isOnline,
                  COUNT(o.obs_id) AS observationCount
           FROM Store s LEFT JOIN PriceObservation o ON o.store_id = s.store_id
           GROUP BY s.store_id ORDER BY s.store_name COLLATE NOCASE"""
    )
    fun observeWithCounts(): Flow<List<StoreWithCount>>

    @Query("SELECT COUNT(*) FROM Store WHERE store_name = :name COLLATE NOCASE")
    suspend fun countByName(name: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(store: Store): Long

    @Query("DELETE FROM Store WHERE store_id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface ObservationDao {
    @Query(
        """SELECT o.obs_id AS obsId, s.store_id AS storeId, s.store_name AS storeName,
                  o.price AS price, o.observed_date AS observedDate, o.note AS note
           FROM PriceObservation o JOIN Store s ON s.store_id = o.store_id
           WHERE o.product_id = :productId
           ORDER BY o.observed_date DESC, o.obs_id DESC"""
    )
    fun observeHistory(productId: Long): Flow<List<HistoryRow>>

    @Query(
        """SELECT COUNT(*) FROM PriceObservation
           WHERE product_id = :productId AND store_id = :storeId AND observed_date = :date"""
    )
    suspend fun countSameDay(productId: Long, storeId: Long, date: String): Int

    @Query("SELECT COUNT(*) FROM PriceObservation WHERE product_id = :productId")
    suspend fun countForProduct(productId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(observation: PriceObservation): Long

    @Query("DELETE FROM PriceObservation WHERE obs_id = :obsId")
    suspend fun deleteById(obsId: Long): Int

    @Query(BUY_SIGNAL_SELECT + " ORDER BY p.product_id, s.store_id")
    fun observeBuySignals(): Flow<List<BuySignal>>

    @Query(BUY_SIGNAL_SELECT + " AND l.product_id = :productId ORDER BY s.store_id")
    suspend fun buySignalsFor(productId: Long): List<BuySignal>
}
