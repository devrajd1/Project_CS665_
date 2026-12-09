package com.devraj.pricedropdiary.data

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import androidx.room.withTransaction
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

/** Result of a write: either the value, or a message the UI can show in a snackbar. */
sealed interface DbResult<out T> {
    data class Ok<T>(val value: T) : DbResult<T>
    data class Error(val message: String) : DbResult<Nothing>
}

/**
 * The only class the UI talks to for data. It
 *  - exposes Room Flows (screens update automatically when a table changes),
 *  - does business-rule checks that need the database (duplicates),
 *  - converts SQLite exceptions into friendly messages so the app never crashes on a constraint.
 *
 * Callers pass values that have ALREADY been through domain.Validators.
 */
class PriceDropRepository(private val db: PriceDropDatabase) {
    private val categoryDao = db.categoryDao()
    private val productDao = db.productDao()
    private val storeDao = db.storeDao()
    private val observationDao = db.observationDao()

    // ---------- reads ----------
    val categories: Flow<List<Category>> = categoryDao.observeAll()
    val categoriesWithCounts: Flow<List<CategoryWithCount>> = categoryDao.observeWithCounts()
    val stores: Flow<List<Store>> = storeDao.observeAll()
    val storesWithCounts: Flow<List<StoreWithCount>> = storeDao.observeWithCounts()
    val buySignals: Flow<List<BuySignal>> = observationDao.observeBuySignals()

    fun productSummaries(categoryId: Long?): Flow<List<ProductSummary>> =
        productDao.observeSummaries(categoryId)

    fun productSummary(productId: Long): Flow<ProductSummary?> = productDao.observeSummary(productId)

    fun history(productId: Long): Flow<List<HistoryRow>> = observationDao.observeHistory(productId)

    suspend fun getProduct(productId: Long): Product? = productDao.getById(productId)

    // ---------- products ----------
    suspend fun addProduct(name: String, categoryId: Long?, targetPrice: Double?): DbResult<Long> =
        safely { productDao.insert(Product(productName = name, categoryId = categoryId, targetPrice = targetPrice)) }

    /**
     * Uses @Update (UPDATE ... WHERE product_id = ?).
     * An earlier version used @Insert(onConflict = REPLACE) as an "upsert"; SQLite implements
     * REPLACE as DELETE + INSERT, and the DELETE cascaded to PriceObservation, wiping the history.
     */
    suspend fun updateProduct(productId: Long, name: String, categoryId: Long?, targetPrice: Double?): DbResult<Unit> =
        safely {
            val rows = productDao.update(
                Product(productId = productId, productName = name, categoryId = categoryId, targetPrice = targetPrice)
            )
            if (rows != 1) throw IllegalStateException("Product no longer exists")
            Unit
        }

    suspend fun deleteProduct(productId: Long): DbResult<Unit> = safely {
        val product = productDao.getById(productId)
        if (product != null) productDao.delete(product) // ON DELETE CASCADE removes its observations
        Unit
    }

    // ---------- stores ----------
    suspend fun addStore(name: String, isOnline: Boolean): DbResult<Long> {
        if (storeDao.countByName(name) > 0) return DbResult.Error("A store named \"$name\" already exists")
        return safely { storeDao.insert(Store(storeName = name, isOnline = isOnline)) }
    }

    suspend fun deleteStore(storeId: Long): DbResult<Unit> = safely { storeDao.deleteById(storeId); Unit }

    // ---------- categories ----------
    suspend fun addCategory(name: String): DbResult<Long> {
        if (categoryDao.countByName(name) > 0) return DbResult.Error("Category \"$name\" already exists")
        return safely { categoryDao.insert(Category(categoryName = name)) }
    }

    /** ON DELETE SET NULL: products stay, they just become uncategorised. */
    suspend fun deleteCategory(categoryId: Long): DbResult<Unit> = safely { categoryDao.deleteById(categoryId); Unit }

    // ---------- price observations ----------
    /**
     * Inserts a price and returns any buy-now signals this new price produced at that store,
     * so the caller can post a local notification.
     */
    suspend fun logPrice(
        productId: Long,
        storeId: Long,
        price: Double,
        date: String,
        note: String?
    ): DbResult<List<BuySignal>> {
        if (observationDao.countSameDay(productId, storeId, date) > 0) {
            return DbResult.Error("You already logged a price for this product at this store on $date. Delete it first or pick another date.")
        }
        return safely {
            db.withTransaction {
                observationDao.insert(
                    PriceObservation(productId = productId, storeId = storeId, price = price, observedDate = date, note = note)
                )
                observationDao.buySignalsFor(productId).filter { it.storeId == storeId }
            }
        }
    }

    suspend fun deleteObservation(obsId: Long): DbResult<Unit> = safely { observationDao.deleteById(obsId); Unit }

    // ---------- error mapping ----------
    private suspend fun <T> safely(block: suspend () -> T): DbResult<T> = try {
        DbResult.Ok(block())
    } catch (e: SQLiteConstraintException) {
        DbResult.Error(friendly(e.message.orEmpty()))
    } catch (e: SQLiteException) {
        DbResult.Error("Database error: ${e.message?.substringBefore(" (code") ?: "unknown"}")
    } catch (e: IllegalStateException) {
        DbResult.Error(e.message ?: "Something went wrong")
    }

    internal fun friendly(raw: String): String = when {
        "Store.store_name" in raw -> "A store with that name already exists"
        "Category.category_name" in raw -> "That category already exists"
        "PriceObservation.product_id, PriceObservation.store_id, PriceObservation.observed_date" in raw ->
            "A price for this product, store and date is already logged"
        "FOREIGN KEY" in raw -> "The linked product, store or category no longer exists"
        "CHECK price" in raw -> "Price must be greater than 0"
        "CHECK date" in raw -> "Date must be a real YYYY-MM-DD date"
        "CHECK target" in raw -> "Target price must be empty or greater than 0"
        "CHECK name" in raw -> "Name can't be blank"
        else -> "Could not save: ${raw.substringBefore(" (code")}"
    }
}
