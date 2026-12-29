package com.damir.budget.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * All money values in the app are stored as Long kopecks.
 * Interest rates are stored as basis points of the annual percent:
 * 12.5% per annum == 1250 bp.
 */
object Money {
    private val MC = MathContext.DECIMAL128
    private val HUNDRED = BigDecimal(100)
    private val RATE_DIVISOR = BigDecimal(120000) // bp -> monthly decimal rate
    private val DAY_RATE_DIVISOR = BigDecimal(3_650_000) // bp * days / 3_650_000

    fun roundHalfUp(value: BigDecimal): Long =
        value.setScale(0, RoundingMode.HALF_UP).longValueExact()

    fun ceilKopeck(value: BigDecimal): Long =
        value.setScale(0, RoundingMode.CEILING).longValueExact()

    /** Interest for one month on the outstanding principal. */
    fun monthlyInterest(balance: Long, annualRateBp: Long): Long {
        if (balance <= 0L || annualRateBp <= 0L) return 0L
        return roundHalfUp(
            BigDecimal(balance).multiply(BigDecimal(annualRateBp))
                .divide(RATE_DIVISOR, MC)
        )
    }

    /** Simple interest for the exact number of days (used for "one payment at the end"). */
    fun simpleInterest(principal: Long, annualRateBp: Long, days: Long): Long {
        if (principal <= 0L || annualRateBp <= 0L || days <= 0L) return 0L
        return roundHalfUp(
            BigDecimal(principal).multiply(BigDecimal(annualRateBp)).multiply(BigDecimal(days))
                .divide(DAY_RATE_DIVISOR, MC)
        )
    }

    /**
     * Standard annuity (equal monthly payment) for [principal], [annualRateBp], [months].
     * The payment covers interest and principal and closes the debt in exactly [months] months
     * (before the final kopeck is adjusted by the schedule simulator).
     */
    fun annuityPayment(
        principal: Long,
        annualRateBp: Long,
        months: Int,
        rounding: RoundingMode = RoundingMode.HALF_UP
    ): Long {
        require(months > 0) { "Срок должен быть больше нуля" }
        if (principal <= 0L) return 0L
        val raw = if (annualRateBp <= 0L) {
            BigDecimal(principal).divide(BigDecimal(months), MC)
        } else {
            val i = BigDecimal(annualRateBp).divide(RATE_DIVISOR, MC)
            val growth = BigDecimal.ONE.add(i).pow(months, MC)
            BigDecimal(principal).multiply(i).multiply(growth)
                .divide(growth.subtract(BigDecimal.ONE), MC)
        }
        return raw.setScale(0, rounding).longValueExact()
    }

    fun percentFromBp(annualRateBp: Long): BigDecimal =
        BigDecimal(annualRateBp).divide(HUNDRED, 2, RoundingMode.HALF_UP)

    fun bpFromPercentInput(raw: String): Long? {
        val normalized = raw.trim().replace(',', '.').replace(" ", "")
        if (normalized.isEmpty()) return null
        if (!Regex("""^\d{1,4}(\.\d{0,2})?$""").matches(normalized)) return null
        val value = normalized.toBigDecimalOrNull() ?: return null
        if (value > BigDecimal("3000")) return null
        return value.multiply(HUNDRED).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    fun formatRate(annualRateBp: Long): String {
        val bd = percentFromBp(annualRateBp).stripTrailingZeros()
        val text = bd.toPlainString().replace('.', ',')
        return "$text%"
    }

    /** Parses a user-entered ruble amount ("12 000,50") into kopecks. */
    fun parseKopecks(raw: String): Long? {
        var s = raw.trim()
            .replace('\u00A0', ' ')
            .replace(" ", "")
            .replace("₽", "")
            .replace(',', '.')
        if (s.isEmpty()) return null
        if (s.startsWith(".")) s = "0$s"
        if (!Regex("""^\d{1,12}(\.\d{0,2})?$""").matches(s)) return null
        val parts = s.split('.')
        val rub = parts[0].toLongOrNull() ?: return null
        val kop = parts.getOrNull(1)?.padEnd(2, '0')?.toLongOrNull() ?: 0L
        return rub * 100L + kop
    }

    /** Formatting for UI: 123 456 ₽ or 123 456,78 ₽. */
    fun format(kopecks: Long, withSymbol: Boolean = true, trimZeroKopecks: Boolean = true): String {
        val negative = kopecks < 0
        val abs = if (negative) -kopecks else kopecks
        val rub = abs / 100
        val kop = abs % 100
        val grouped = rub.toString().reversed().chunked(3).joinToString("\u00A0").reversed()
        val fraction = if (trimZeroKopecks && kop == 0L) "" else "," + kop.toString().padStart(2, '0')
        val sign = if (negative) "−" else ""
        return sign + grouped + fraction + if (withSymbol) "\u00A0₽" else ""
    }

    fun formatWithSign(kopecks: Long, withSymbol: Boolean = true): String =
        (if (kopecks > 0) "+" else "") + format(kopecks, withSymbol)

    /** Plain machine-friendly value for CSV/backup: -1234.50 */
    fun decimalString(kopecks: Long): String {
        val negative = kopecks < 0
        val abs = if (negative) -kopecks else kopecks
        return (if (negative) "-" else "") + (abs / 100) + "." + (abs % 100).toString().padStart(2, '0')
    }

    fun decimalToKopecks(value: String): Long? = parseKopecks(value)

    /** Input field value: 1234,50 (no grouping, no symbol). */
    fun toInput(kopecks: Long): String {
        val abs = if (kopecks < 0) -kopecks else kopecks
        val fraction = (abs % 100).toString().padStart(2, '0').trimEnd('0')
        return if (fraction.isEmpty()) (abs / 100).toString()
        else (abs / 100).toString() + "," + fraction
    }
}
