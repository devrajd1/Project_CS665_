package com.devraj.pricedropdiary.data

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.devraj.pricedropdiary.BuildConfig
import com.devraj.pricedropdiary.data.dao.CategoryDao
import com.devraj.pricedropdiary.data.dao.ObservationDao
import com.devraj.pricedropdiary.data.dao.ProductDao
import com.devraj.pricedropdiary.data.dao.StoreDao
import com.devraj.pricedropdiary.data.entity.Category
import com.devraj.pricedropdiary.data.entity.PriceObservation
import com.devraj.pricedropdiary.data.entity.Product
import com.devraj.pricedropdiary.data.entity.Store
import java.util.concurrent.Executors

@Database(
    entities = [Category::class, Product::class, Store::class, PriceObservation::class],
    version = 1,
    exportSchema = true
)
abstract class PriceDropDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun productDao(): ProductDao
    abstract fun storeDao(): StoreDao
    abstract fun observationDao(): ObservationDao

    companion object {
        const val DB_NAME = "pricedrop.db"
        const val SQL_LOG_TAG = "RoomSQL"

        /**
         * @param name database file name, or null for an in-memory database (tests).
         * @param seed insert the Check-in 1/2 sample data on first creation.
         */
        fun build(context: Context, name: String? = DB_NAME, seed: Boolean = true): PriceDropDatabase {
            val builder = if (name == null) {
                Room.inMemoryDatabaseBuilder(context, PriceDropDatabase::class.java)
            } else {
                Room.databaseBuilder(context, PriceDropDatabase::class.java, name)
            }
            builder.addCallback(IntegrityCallback(seed))

            // Bypass the abstraction: print every SQL statement Room actually runs.
            // Filter Logcat by tag "RoomSQL" (debug builds only).
            if (BuildConfig.DEBUG) {
                builder.setQueryCallback(
                    RoomDatabase.QueryCallback { sql, args ->
                        Log.d(SQL_LOG_TAG, "$sql | args=$args")
                    },
                    Executors.newSingleThreadExecutor()
                )
            }
            return builder.build()
        }
    }

    /**
     * Runs once, right after Room has created the tables.
     * 1) Re-adds the Check-in 2 CHECK rules as triggers (Room entities cannot declare CHECK).
     * 2) Seeds the exact Check-in 1/2 sample data so all three check-ins share the same facts.
     */
    class IntegrityCallback(private val seed: Boolean) : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            INTEGRITY_TRIGGERS.forEach { db.execSQL(it) }
            if (seed) SEED_DATA.forEach { db.execSQL(it) }
        }
    }
}

/** CHECK (price > 0), CHECK (target_price IS NULL OR target_price > 0), real ISO dates, is_online IN (0,1). */
internal val INTEGRITY_TRIGGERS = listOf(
    """CREATE TRIGGER IF NOT EXISTS trg_obs_check_insert BEFORE INSERT ON PriceObservation
       BEGIN
         SELECT RAISE(ABORT, 'CHECK price: price must be greater than 0') WHERE NEW.price IS NULL OR NEW.price <= 0;
         SELECT RAISE(ABORT, 'CHECK date: observed_date must be a real YYYY-MM-DD date')
           WHERE NEW.observed_date NOT GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]'
              OR date(NEW.observed_date) IS NULL
              OR date(NEW.observed_date) <> NEW.observed_date;
       END""",
    """CREATE TRIGGER IF NOT EXISTS trg_obs_check_update BEFORE UPDATE ON PriceObservation
       BEGIN
         SELECT RAISE(ABORT, 'CHECK price: price must be greater than 0') WHERE NEW.price IS NULL OR NEW.price <= 0;
         SELECT RAISE(ABORT, 'CHECK date: observed_date must be a real YYYY-MM-DD date')
           WHERE NEW.observed_date NOT GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]'
              OR date(NEW.observed_date) IS NULL
              OR date(NEW.observed_date) <> NEW.observed_date;
       END""",
    """CREATE TRIGGER IF NOT EXISTS trg_product_check_insert BEFORE INSERT ON Product
       BEGIN
         SELECT RAISE(ABORT, 'CHECK target: target_price must be empty or greater than 0')
           WHERE NEW.target_price IS NOT NULL AND NEW.target_price <= 0;
         SELECT RAISE(ABORT, 'CHECK name: product_name must not be blank') WHERE trim(NEW.product_name) = '';
       END""",
    """CREATE TRIGGER IF NOT EXISTS trg_product_check_update BEFORE UPDATE ON Product
       BEGIN
         SELECT RAISE(ABORT, 'CHECK target: target_price must be empty or greater than 0')
           WHERE NEW.target_price IS NOT NULL AND NEW.target_price <= 0;
         SELECT RAISE(ABORT, 'CHECK name: product_name must not be blank') WHERE trim(NEW.product_name) = '';
       END""",
    """CREATE TRIGGER IF NOT EXISTS trg_store_check_insert BEFORE INSERT ON Store
       BEGIN
         SELECT RAISE(ABORT, 'CHECK online: is_online must be 0 or 1') WHERE NEW.is_online NOT IN (0, 1);
         SELECT RAISE(ABORT, 'CHECK name: store_name must not be blank') WHERE trim(NEW.store_name) = '';
       END"""
)

/** Same rows as Check-in 1 and Check-in 2. */
internal val SEED_DATA = listOf(
    "INSERT INTO Category (category_id, category_name) VALUES (1,'Electronics'),(2,'Apparel'),(3,'Kitchen')",
    """INSERT INTO Product (product_id, product_name, category_id, target_price) VALUES
       (1,'Noise-Cancelling Headphones',1,250.00),
       (2,'Running Shoes',2,90.00),
       (3,'Espresso Grinder',3,NULL)""",
    "INSERT INTO Store (store_id, store_name, is_online) VALUES (1,'Amazon',1),(2,'Best Buy',0),(3,'Target',0)",
    """INSERT INTO PriceObservation (obs_id, product_id, store_id, price, observed_date, note) VALUES
       (1,1,1,299.99,'2026-09-01',NULL),
       (2,1,2,279.99,'2026-09-15',NULL),
       (3,1,1,249.99,'2026-10-01',NULL),
       (4,2,3,110.00,'2026-09-10',NULL),
       (5,2,3,89.99,'2026-10-02',NULL),
       (6,2,1,95.00,'2026-10-02',NULL)"""
)
