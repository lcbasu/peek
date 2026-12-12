package io.github.lcbasu.peek.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Number and time formats the mocks use. English only, so Locale.US throughout. */
object Format {
    private const val THOUSAND = 1_000.0
    private const val MILLION = 1_000_000.0
    private const val BILLION = 1_000_000_000.0
    private const val ONE_DECIMAL_BELOW = 100.0
    private const val PRICE_SIGNIFICANT_DIGITS = 3
    private const val MINUS = "−"
    private val SIGNIFICANT = MathContext(PRICE_SIGNIFICANT_DIGITS, RoundingMode.HALF_UP)

    /** "$492", "$9.4k", "$212k", "$4.2M", "$1.3B"; cents only under $10. */
    fun usdCompact(usd: Double): String {
        val value = abs(usd)
        val sign = if (usd < 0) MINUS else ""
        val body =
            when {
                value >= BILLION -> scaled(value / BILLION) + "B"
                value >= MILLION -> scaled(value / MILLION) + "M"
                value >= THOUSAND -> scaled(value / THOUSAND) + "k"
                value >= TEN -> value.roundToLong().toString()
                else -> String.format(Locale.US, "%.2f", value)
            }
        return sign + "$" + body
    }

    /** "$7,994": whole dollars with grouping, for totals. */
    fun usdWhole(usd: Double): String {
        val sign = if (usd < 0) MINUS else ""
        return sign + "$" + String.format(Locale.US, "%,d", abs(usd).roundToLong())
    }

    /** "$0.000410", "$0.831", "$205.0", "$1,234": three significant digits under $1. */
    fun price(usd: Double): String =
        when {
            usd >= THOUSAND -> usdWhole(usd)
            usd >= 1.0 -> "$" + String.format(Locale.US, "%.1f", usd)
            usd <= 0.0 -> "$0"
            else -> "$" + BigDecimal(usd).round(SIGNIFICANT).toPlainString()
        }

    /** "−12.4%", "+2.1%". */
    fun change(percent: Double): String {
        val sign = if (percent < 0) MINUS else "+"
        return sign + String.format(Locale.US, "%.1f", abs(percent)) + "%"
    }

    /** "8%" from 0.0801; "0.1%" under one percent; "<0.1%" for dust; "over 99%" near total loss. */
    fun percentOf(fraction: Double): String {
        val percent = fraction * HUNDRED
        return when {
            percent >= NEAR_TOTAL -> "over 99%"
            percent >= 1.0 -> "${percent.roundToLong()}%"
            percent >= MIN_SHOWN -> String.format(Locale.US, "%.1f", percent) + "%"
            else -> "<0.1%"
        }
    }

    /** "61%" from 61.2: holder shares read best whole. */
    fun wholePercent(percent: Double): String = "${percent.roundToLong()}%"

    /**
     * "29%": what is left of [total] once [part] is taken out, from the rounded shares so the
     * figures on screen add up (60% less 31% reads 29%, not the exact 28.06%). Never below 0%.
     */
    fun wholePercentLeft(
        total: Double,
        part: Double,
    ): String = "${(total.roundToLong() - part.roundToLong()).coerceAtLeast(0)}%"

    /** "31.4797" from 31.479700000000003: an API figure for a source line, at most four decimals. */
    fun raw(value: Double): String =
        BigDecimal.valueOf(value).setScale(RAW_DECIMALS, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    /** "22.0%": one decimal, for a single holder. */
    fun onePlacePercent(percent: Double): String = String.format(Locale.US, "%.1f", percent) + "%"

    /** "1.2M", "18,400", "24.9". */
    fun quantity(amount: Double): String =
        when {
            amount >= BILLION -> scaled(amount / BILLION) + "B"
            amount >= MILLION -> scaled(amount / MILLION) + "M"
            amount >= ONE_DECIMAL_BELOW -> String.format(Locale.US, "%,d", amount.roundToLong())
            else -> String.format(Locale.US, "%.1f", amount)
        }

    /** "1,284". */
    fun count(value: Long): String = String.format(Locale.US, "%,d", value)

    /** "41 min", "3 h", "12 d", "5 mo", "2 y 3 mo". */
    fun age(millis: Long): String {
        val minutes = (millis / MILLIS_PER_MINUTE).coerceAtLeast(0)
        val hours = minutes / MINUTES_PER_HOUR
        val days = hours / HOURS_PER_DAY
        val months = days / DAYS_PER_MONTH
        val years = months / MONTHS_PER_YEAR
        return when {
            hours < 1 -> "$minutes min"
            hours < HOURS_SHOWN_UP_TO -> "$hours h"
            days < DAYS_SHOWN_UP_TO -> "$days d"
            years < 1 -> "$months mo"
            months % MONTHS_PER_YEAR == 0L -> "$years y"
            else -> "$years y ${months % MONTHS_PER_YEAR} mo"
        }
    }

    /** "12 s", "41 s", "3 min" for cache and staleness ages. */
    fun shortAge(millis: Long): String {
        val seconds = (millis / MILLIS_PER_SECOND).coerceAtLeast(0)
        return if (seconds < SECONDS_PER_MINUTE) "$seconds s" else "${seconds / SECONDS_PER_MINUTE} min"
    }

    /** "0.9 s". */
    fun seconds(millis: Long): String = String.format(Locale.US, "%.1f s", millis / MILLIS_PER_SECOND.toDouble())

    /** 9.4 → "9.4", 212.3 → "212": one decimal only while it carries information. */
    private fun scaled(value: Double): String =
        if (value < TEN) {
            String.format(Locale.US, "%.1f", value).removeSuffix(".0")
        } else {
            value.roundToLong().toString()
        }

    private const val TEN = 10.0
    private const val HUNDRED = 100.0
    private const val NEAR_TOTAL = 99.5

    /** Shown as "0.1%" once it rounds there. */
    private const val MIN_SHOWN = 0.05
    private const val RAW_DECIMALS = 4
    private const val MILLIS_PER_SECOND = 1_000L
    private const val MILLIS_PER_MINUTE = 60_000L
    private const val SECONDS_PER_MINUTE = 60L
    private const val MINUTES_PER_HOUR = 60L
    private const val HOURS_PER_DAY = 24L
    private const val DAYS_PER_MONTH = 30L
    private const val MONTHS_PER_YEAR = 12L
    private const val HOURS_SHOWN_UP_TO = 48L
    private const val DAYS_SHOWN_UP_TO = 60L
}
