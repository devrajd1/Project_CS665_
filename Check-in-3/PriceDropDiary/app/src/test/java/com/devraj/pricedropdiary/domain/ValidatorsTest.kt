package com.devraj.pricedropdiary.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** JVM unit tests for the front-end validation layer (run with: ./gradlew test). */
class ValidatorsTest {
    private val today = LocalDate.of(2026, 12, 6)

    private fun <T> valid(r: FieldResult<T>): T {
        assertTrue("expected Valid but was $r", r is FieldResult.Valid)
        return (r as FieldResult.Valid).value
    }

    private fun invalid(r: FieldResult<*>, contains: String) {
        assertTrue("expected Invalid but was $r", r is FieldResult.Invalid)
        val msg = (r as FieldResult.Invalid).message
        assertTrue("'$msg' should contain '$contains'", msg.contains(contains))
    }

    // ---- product / store names ----
    @Test fun productName_trimsAndCollapsesSpaces() =
        assertEquals("Running Shoes", valid(Validators.productName("  Running    Shoes ")))

    @Test fun productName_blankRejected() = invalid(Validators.productName("   "), "required")

    @Test fun productName_tooLongRejected() = invalid(Validators.productName("x".repeat(101)), "100 characters")

    @Test fun storeName_blankRejected() = invalid(Validators.storeName(""), "Store name is required")

    // ---- prices ----
    @Test fun price_acceptsNormalValues() {
        assertEquals(249.99, valid(Validators.price("249.99")), 0.0)
        assertEquals(90.0, valid(Validators.price("90")), 0.0)
        assertEquals(89.9, valid(Validators.price("$89.9")), 0.0)
    }

    @Test fun price_emptyRejected() = invalid(Validators.price(""), "Enter the price")
    @Test fun price_zeroRejected() = invalid(Validators.price("0.00"), "greater than 0")
    @Test fun price_negativeRejected() = invalid(Validators.price("-5"), "greater than 0")
    @Test fun price_lettersRejected() = invalid(Validators.price("abc"), "at most 2 decimals")
    @Test fun price_threeDecimalsRejected() = invalid(Validators.price("12.345"), "at most 2 decimals")
    @Test fun price_exponentRejected() = invalid(Validators.price("1e3"), "at most 2 decimals")
    @Test fun price_tooLargeRejected() = invalid(Validators.price("100000.01"), "100,000")

    @Test fun targetPrice_blankMeansNoTarget() = assertEquals(null, valid(Validators.targetPrice("  ")))
    @Test fun targetPrice_negativeRejected() = invalid(Validators.targetPrice("-1"), "Target price must be greater than 0")

    // ---- dates ----
    @Test fun date_validIso() = assertEquals("2026-10-02", valid(Validators.observedDate("2026-10-02", today)))
    @Test fun date_leapDayOk() = assertEquals("2024-02-29", valid(Validators.observedDate("2024-02-29", today)))
    @Test fun date_impossibleDayRejected() = invalid(Validators.observedDate("2026-02-30", today), "not a real calendar date")
    @Test fun date_month13Rejected() = invalid(Validators.observedDate("2026-13-01", today), "not a real calendar date")
    @Test fun date_wrongFormatRejected() = invalid(Validators.observedDate("10/02/2026", today), "YYYY-MM-DD")
    @Test fun date_futureRejected() = invalid(Validators.observedDate("2026-12-07", today), "future")
    @Test fun date_tooOldRejected() = invalid(Validators.observedDate("1999-12-31", today), "2000-01-01")

    // ---- note / required ----
    @Test fun note_blankBecomesNull() = assertEquals(null, valid(Validators.note("   ")))
    @Test fun note_tooLongRejected() = invalid(Validators.note("n".repeat(201)), "200 characters")
    @Test fun required_nullRejected() = invalid(Validators.required(null as Long?, "store"), "Choose a store")
}
