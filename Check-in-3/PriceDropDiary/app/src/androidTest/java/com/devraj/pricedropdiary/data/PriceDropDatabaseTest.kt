package com.devraj.pricedropdiary.data

import android.database.sqlite.SQLiteConstraintException
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.devraj.pricedropdiary.data.entity.PriceObservation
import com.devraj.pricedropdiary.data.entity.Product
import com.devraj.pricedropdiary.data.model.BuySignal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented tests against a real SQLite database created by Room (in memory, seeded with
 * the Check-in 1/2 data). Run with: ./gradlew connectedAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class PriceDropDatabaseTest {
    private lateinit var db: PriceDropDatabase
    private lateinit var repo: PriceDropRepository

    @Before fun setUp() {
        db = PriceDropDatabase.build(ApplicationProvider.getApplicationContext(), name = null, seed = true)
        repo = PriceDropRepository(db)
    }

    @After fun tearDown() = db.close()

    // TC-03 price history with store names (Check-in 1 Query 3)
    @Test fun history_matchesCheckIn1() = runBlocking<Unit> {
        val rows = repo.history(1).first()
        assertEquals(listOf("Amazon", "Best Buy", "Amazon"), rows.map { it.storeName })
        assertEquals(listOf(249.99, 279.99, 299.99), rows.map { it.price })
    }

    // TC-04 lowest / average / count (Check-in 1 Query 4)
    @Test fun stats_matchCheckIn2() = runBlocking<Unit> {
        val headphones = repo.productSummary(1).first()!!
        assertEquals(249.99, headphones.lowestPrice!!, 0.001)
        assertEquals(276.66, headphones.averagePrice!!, 0.01)
        assertEquals(3, headphones.observations)

        val shoes = repo.productSummary(2).first()!!
        assertEquals(98.33, shoes.averagePrice!!, 0.01)

        val grinder = repo.productSummary(3).first()!!
        assertEquals(0, grinder.observations)
        assertNull(grinder.lowestPrice)
    }

    // TC-02 category filter (Check-in 1 Query 2)
    @Test fun categoryFilter_electronicsOnly() = runBlocking<Unit> {
        val electronics = repo.productSummaries(1).first()
        assertEquals(listOf("Noise-Cancelling Headphones"), electronics.map { it.productName })
        assertEquals(3, repo.productSummaries(null).first().size)
    }

    // TC-05 smart buy-now rule (Check-in 1 Query 5)
    @Test fun buySignals_matchCheckIn2() = runBlocking<Unit> {
        val s = repo.buySignals.first()
        assertEquals(
            listOf("Noise-Cancelling Headphones@Amazon", "Running Shoes@Target"),
            s.map { "${it.productName}@${it.storeName}" }
        )
        assertTrue(s.all { it.reason == "Target hit" })
    }

    // TC-06 historical-deal branch with no target (Espresso Grinder)
    @Test fun historicalDeal_firesOnThirdPrice() = runBlocking<Unit> {
        val r1 = repo.logPrice(3, 3, 150.00, "2026-10-01", null) as DbResult.Ok<List<BuySignal>>
        val r2 = repo.logPrice(3, 3, 140.00, "2026-10-05", null) as DbResult.Ok<List<BuySignal>>
        val r3 = repo.logPrice(3, 3, 120.00, "2026-10-10", "holiday sale") as DbResult.Ok<List<BuySignal>>
        assertTrue(r1.value.isEmpty())   // n = 1
        assertTrue(r2.value.isEmpty())   // n = 2
        assertEquals("Historical deal", r3.value.single().reason) // n = 3, 120 <= 1.05*120 and < 136.67
    }

    // TC-10 duplicate product/store/date is refused, never silently replaced
    @Test fun duplicateSameDay_isRefused() = runBlocking<Unit> {
        val r = repo.logPrice(1, 1, 199.99, "2026-10-01", null)
        assertTrue(r is DbResult.Error)
        assertEquals(3, repo.history(1).first().size)
        try {
            db.observationDao().insert(PriceObservation(productId = 1, storeId = 1, price = 1.0, observedDate = "2026-10-01", note = null))
            fail("UNIQUE(product_id, store_id, observed_date) should have rejected this")
        } catch (expected: SQLiteConstraintException) { }
    }

    // DB-level CHECK (restored as triggers): bad data is rejected even if the UI were bypassed
    @Test fun trigger_rejectsNonPositivePrice() = runBlocking<Unit> {
        try {
            db.observationDao().insert(PriceObservation(productId = 2, storeId = 2, price = -5.0, observedDate = "2026-10-05", note = null))
            fail("price <= 0 should be rejected")
        } catch (e: SQLiteConstraintException) {
            assertTrue(e.message!!.contains("CHECK price"))
        }
    }

    @Test fun trigger_rejectsImpossibleDate() = runBlocking<Unit> {
        try {
            db.observationDao().insert(PriceObservation(productId = 2, storeId = 2, price = 10.0, observedDate = "2026-02-30", note = null))
            fail("2026-02-30 should be rejected")
        } catch (e: SQLiteConstraintException) {
            assertTrue(e.message!!.contains("CHECK date"))
        }
    }

    // TC-08 / Roadblock regression: editing a product must keep its price history
    @Test fun updateProduct_keepsHistory() = runBlocking<Unit> {
        val r = repo.updateProduct(1, "Noise-Cancelling Headphones", 1, 240.00)
        assertTrue(r is DbResult.Ok)
        assertEquals(3, repo.history(1).first().size)
        assertEquals(240.00, repo.getProduct(1)!!.targetPrice!!, 0.0)
    }

    // Roadblock reproduction: what the old @Insert(onConflict = REPLACE) "upsert" actually did
    @Test fun legacyUpsert_wipesHistory_demonstratesTheBug() = runBlocking<Unit> {
        assertEquals(3, db.observationDao().countForProduct(1))
        db.productDao().upsertLegacyDoNotUse(
            Product(productId = 1, productName = "Noise-Cancelling Headphones", categoryId = 1, targetPrice = 240.00)
        )
        // No exception was thrown, yet the history is gone: REPLACE = DELETE + INSERT -> CASCADE
        assertEquals(0, db.observationDao().countForProduct(1))
    }

    // TC-11 delete store cascades to its observations
    @Test fun deleteStore_cascades() = runBlocking<Unit> {
        repo.deleteStore(1) // Amazon
        assertEquals(listOf("Best Buy"), repo.history(1).first().map { it.storeName })
    }

    // TC-12 delete category keeps products (SET NULL)
    @Test fun deleteCategory_setsNull() = runBlocking<Unit> {
        repo.deleteCategory(1)
        val p = repo.getProduct(1)!!
        assertNull(p.categoryId)
        assertEquals(3, repo.productSummaries(null).first().size)
    }

    @Test fun duplicateStoreName_isCaseInsensitive() = runBlocking<Unit> {
        val r = repo.addStore("amazon", true)
        assertTrue(r is DbResult.Error)
    }
}
