package com.matrix.netmeter.ui.format

import android.text.format.DateFormat
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Byte formatting in decimal (SI) units — 1 KB = 1,000 bytes, 1 MB = 1,000,000 bytes — the
 * convention Android Settings uses for data usage, so NetMeter's numbers match it.
 */
object ByteFormat {

    fun format(bytes: Long, locale: Locale = Locale.getDefault()): String {
        val value = bytes.coerceAtLeast(0)
        return when {
            // Thresholds sit at x99.5 of the smaller unit so that rounding never shows "1,000 KB".
            value < 1_000L -> "${number(value.toDouble(), 0, locale)} B"
            value < 999_500L -> scaled(value / 1e3, "KB", locale)
            value < 999_500_000L -> scaled(value / 1e6, "MB", locale)
            value < 999_500_000_000L -> scaled(value / 1e9, "GB", locale, maxDecimals = 2)
            else -> scaled(value / 1e12, "TB", locale, maxDecimals = 2)
        }
    }

    /** A compact axis label, e.g. "1.5 GB" or "200 MB". */
    fun axis(bytes: Long, locale: Locale = Locale.getDefault()): String = format(bytes, locale)

    private fun scaled(value: Double, unit: String, locale: Locale, maxDecimals: Int = 1): String {
        val decimals = when {
            value >= 100 -> 0
            value >= 10 -> minOf(1, maxDecimals)
            else -> maxDecimals
        }
        return "${number(value, decimals, locale)} $unit"
    }

    private fun number(value: Double, decimals: Int, locale: Locale): String {
        val format = NumberFormat.getNumberInstance(locale)
        format.minimumFractionDigits = 0
        format.maximumFractionDigits = decimals
        return format.format(value)
    }

    fun percent(part: Long, whole: Long, locale: Locale = Locale.getDefault()): String {
        if (whole <= 0) return "–"
        val format = NumberFormat.getPercentInstance(locale)
        val ratio = part.toDouble() / whole
        format.maximumFractionDigits = if (ratio in 0.0..0.01 && part > 0) 1 else 0
        return format.format(ratio)
    }
}

object DayFormat {

    fun date(epochDay: Int): LocalDate = LocalDate.ofEpochDay(epochDay.toLong())

    /** "15 September 2026" in the user's locale. */
    fun long(epochDay: Int, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(date(epochDay))

    /** "15 Sep 2026". */
    fun medium(epochDay: Int, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date(epochDay))

    /** "15 Sep" (localized order). */
    fun short(epochDay: Int, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale).format(date(epochDay))

    /** "Tue 15 Sep". */
    fun weekdayShort(epochDay: Int, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale).format(date(epochDay))

    /** "Sep 2026". */
    fun month(epochDay: Int, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMyyyy"), locale).format(date(epochDay))

    fun range(startDay: Int, endDay: Int, locale: Locale = Locale.getDefault()): String =
        if (startDay == endDay) medium(startDay, locale) else "${short(startDay, locale)} – ${medium(endDay, locale)}"
}
