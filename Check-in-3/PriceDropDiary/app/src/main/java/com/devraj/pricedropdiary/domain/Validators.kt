package com.devraj.pricedropdiary.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

/**
 * Front-end integrity layer. Pure Kotlin (no Android imports) so it is unit-tested on the JVM.
 *
 * Every form field goes through one of these functions BEFORE anything reaches Room.
 * A field either becomes a typed, clean value (Valid) or a user-facing message (Invalid).
 * The database triggers/constraints are the second line of defence, not the first.
 */
sealed interface FieldResult<out T> {
    data class Valid<T>(val value: T) : FieldResult<T>
    data class Invalid(val message: String) : FieldResult<Nothing>
}

val FieldResult<*>.errorOrNull: String?
    get() = (this as? FieldResult.Invalid)?.message

object Validators {
    const val MAX_NAME = 100
    const val MAX_STORE_NAME = 60
    const val MAX_CATEGORY_NAME = 40
    const val MAX_NOTE = 200
    val MAX_PRICE: BigDecimal = BigDecimal("100000.00")
    val EARLIEST_DATE: LocalDate = LocalDate.of(2000, 1, 1)

    // digits, optional decimal point with 1-2 digits. No minus sign, no exponent, no letters.
    private val PRICE_PATTERN = Regex("""^\d{1,6}(\.\d{1,2})?$""")
    private val DATE_PATTERN = Regex("""^\d{4}-\d{2}-\d{2}$""")
    private val STRICT_DATE: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)

    fun productName(raw: String): FieldResult<String> =
        requiredText(raw, "Product name", MAX_NAME)

    fun storeName(raw: String): FieldResult<String> =
        requiredText(raw, "Store name", MAX_STORE_NAME)

    fun categoryName(raw: String): FieldResult<String> =
        requiredText(raw, "Category name", MAX_CATEGORY_NAME)

    /** Price the user saw. Required, > 0, max 2 decimals, at most 100,000. */
    fun price(raw: String): FieldResult<Double> {
        val text = cleanMoney(raw)
        if (text.isEmpty()) return FieldResult.Invalid("Enter the price you saw")
        return parseMoney(text)
    }

    /** Target price is optional: blank means "no target" (NULL). */
    fun targetPrice(raw: String): FieldResult<Double?> {
        val text = cleanMoney(raw)
        if (text.isEmpty()) return FieldResult.Valid(null)
        return when (val r = parseMoney(text)) {
            is FieldResult.Valid -> FieldResult.Valid(r.value)
            is FieldResult.Invalid -> FieldResult.Invalid(r.message.replace("Price", "Target price"))
        }
    }

    /** ISO date, must be a real calendar day, not in the future, not before 2000. */
    fun observedDate(raw: String, today: LocalDate = LocalDate.now()): FieldResult<String> {
        val text = raw.trim()
        if (text.isEmpty()) return FieldResult.Invalid("Enter the date (YYYY-MM-DD)")
        if (!DATE_PATTERN.matches(text)) return FieldResult.Invalid("Use the format YYYY-MM-DD")
        val date = try {
            LocalDate.parse(text, STRICT_DATE)
        } catch (e: DateTimeParseException) {
            return FieldResult.Invalid("$text is not a real calendar date")
        }
        if (date.isAfter(today)) return FieldResult.Invalid("Date can't be in the future")
        if (date.isBefore(EARLIEST_DATE)) return FieldResult.Invalid("Date must be 2000-01-01 or later")
        return FieldResult.Valid(date.toString())
    }

    /** Optional note: blank -> null, otherwise trimmed and length-limited. */
    fun note(raw: String): FieldResult<String?> {
        val text = raw.trim()
        if (text.isEmpty()) return FieldResult.Valid(null)
        if (text.length > MAX_NOTE) return FieldResult.Invalid("Note must be $MAX_NOTE characters or fewer")
        return FieldResult.Valid(text)
    }

    /** A dropdown selection that must be made (store for a price log). */
    fun <T : Any> required(value: T?, label: String): FieldResult<T> =
        if (value == null) FieldResult.Invalid("Choose a $label") else FieldResult.Valid(value)

    // ---- helpers ----

    private fun requiredText(raw: String, label: String, max: Int): FieldResult<String> {
        // collapse inner whitespace so "Best   Buy" and "Best Buy" are the same store
        val text = raw.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) return FieldResult.Invalid("$label is required")
        if (text.length > max) return FieldResult.Invalid("$label must be $max characters or fewer")
        if (text.any { it.isISOControl() }) return FieldResult.Invalid("$label contains invalid characters")
        return FieldResult.Valid(text)
    }

    private fun cleanMoney(raw: String): String = raw.trim().removePrefix("$").trim()

    private fun parseMoney(text: String): FieldResult<Double> {
        if (text.startsWith("-")) return FieldResult.Invalid("Price must be greater than 0")
        if (!PRICE_PATTERN.matches(text)) {
            return FieldResult.Invalid("Price must be a number with at most 2 decimals, e.g. 249.99")
        }
        val amount = BigDecimal(text)
        if (amount.signum() <= 0) return FieldResult.Invalid("Price must be greater than 0")
        if (amount > MAX_PRICE) return FieldResult.Invalid("Price must be 100,000 or less")
        return FieldResult.Valid(amount.toDouble())
    }
}
