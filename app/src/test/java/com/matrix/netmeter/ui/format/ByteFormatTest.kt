package com.matrix.netmeter.ui.format

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class ByteFormatTest {

    private fun f(bytes: Long) = ByteFormat.format(bytes, Locale.US)

    @Test
    fun usesDecimalUnitsLikeAndroidSettings() {
        assertEquals("0 B", f(0))
        assertEquals("999 B", f(999))
        assertEquals("1 KB", f(1_000))
        assertEquals("1.5 MB", f(1_500_000))
        assertEquals("12.3 MB", f(12_345_678))
        assertEquals("123 MB", f(123_456_789))
        assertEquals("1.23 GB", f(1_234_567_890))
        assertEquals("2 TB", f(2_000_000_000_000))
    }

    @Test
    fun neverShowsAThousandOfASmallerUnit() {
        assertEquals("999 KB", f(999_499))
        assertEquals("1 MB", f(999_500))
        assertEquals("1 GB", f(999_999_999))
        assertEquals("1 TB", f(999_999_999_999))
    }

    @Test
    fun negativeValuesAreClampedToZero() {
        assertEquals("0 B", f(-5))
    }

    @Test
    fun followsTheLocaleDecimalSeparator() {
        assertEquals("1,5 MB", ByteFormat.format(1_500_000, Locale.GERMANY))
    }

    @Test
    fun percentShowsSmallSharesWithADecimal() {
        assertEquals("50%", ByteFormat.percent(1, 2, Locale.US))
        assertEquals("0.5%", ByteFormat.percent(5, 1_000, Locale.US))
        assertEquals("–", ByteFormat.percent(5, 0, Locale.US))
    }
}
