package com.matrix.netmeter.data

import com.matrix.netmeter.core.DayMath
import com.matrix.netmeter.data.stats.DayBinner
import com.matrix.netmeter.data.stats.RawBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class DayBinnerTest {

    private val hour = 3_600_000L
    private fun utc(y: Int, m: Int, d: Int, h: Int, min: Int = 0) =
        LocalDateTime.of(y, m, d, h, min).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay().toInt()

    private fun split(zone: String, bucket: RawBucket, now: Long): Pair<Boolean, Map<Int, Pair<Long, Long>>> {
        val binner = DayBinner(DayMath(ZoneId.of(zone)))
        val out = LinkedHashMap<Int, Pair<Long, Long>>()
        val placed = binner.split(bucket, now) { d, rx, tx ->
            val prev = out[d] ?: (0L to 0L)
            out[d] = (prev.first + rx) to (prev.second + tx)
        }
        return placed to out
    }

    @Test
    fun bucketInsideOneDayGoesEntirelyToThatDay() {
        val start = utc(2026, 9, 15, 10)
        val (placed, out) = split("UTC", RawBucket(start, start + 2 * hour, 1_000, 500), start + 10 * hour)
        assertTrue(placed)
        assertEquals(mapOf(day(2026, 9, 15) to (1_000L to 500L)), out)
    }

    @Test
    fun bucketCrossingLocalMidnightIsSplitByTimeAndConservesBytes() {
        // 18:00-20:00 UTC is 23:30-01:30 in India (UTC+5:30): a quarter before midnight.
        val start = utc(2026, 9, 15, 18)
        val (_, out) = split("Asia/Kolkata", RawBucket(start, start + 2 * hour, 7, 4_000), start + 48 * hour)
        assertEquals(1L, out.getValue(day(2026, 9, 15)).first) // floor(7 / 4)
        assertEquals(6L, out.getValue(day(2026, 9, 16)).first) // remainder, nothing lost
        assertEquals(1_000L, out.getValue(day(2026, 9, 15)).second)
        assertEquals(3_000L, out.getValue(day(2026, 9, 16)).second)
    }

    @Test
    fun bucketBeingRecordedIsSpreadOnlyOverElapsedTime() {
        // Bucket 23:00-01:00 local, now = 00:00 local: everything recorded so far is from day 1.
        val zone = "UTC"
        val start = utc(2026, 9, 15, 23)
        val now = utc(2026, 9, 16, 0)
        val (_, out) = split(zone, RawBucket(start, start + 2 * hour, 600, 60), now)
        assertEquals(mapOf(day(2026, 9, 15) to (600L to 60L)), out)

        val later = utc(2026, 9, 16, 0, 30)
        val (_, out2) = split(zone, RawBucket(start, start + 2 * hour, 600, 60), later)
        assertEquals(400L, out2.getValue(day(2026, 9, 15)).first)
        assertEquals(200L, out2.getValue(day(2026, 9, 16)).first)
    }

    @Test
    fun bucketStartingInTheFutureIsSkippedNotGuessed() {
        val now = utc(2026, 9, 15, 12)
        val (placed, out) = split("UTC", RawBucket(now + hour, now + 3 * hour, 100, 100), now)
        assertFalse(placed)
        assertTrue(out.isEmpty())
    }

    @Test
    fun shortDstDayUsesRealMidnights() {
        // Europe/Berlin springs forward on 29 March 2026 (a 23-hour day).
        // A bucket from 22:00 to 24:00 UTC on 29 March is 00:00-02:00 local on 30 March: no split.
        val start = utc(2026, 3, 29, 22)
        val (_, out) = split("Europe/Berlin", RawBucket(start, start + 2 * hour, 100, 0), start + 72 * hour)
        assertEquals(mapOf(day(2026, 3, 30) to (100L to 0L)), out)

        // 21:00-23:00 UTC is 23:00-01:00 local: split evenly across the short day's real midnight.
        val earlier = utc(2026, 3, 29, 21)
        val (_, out2) = split("Europe/Berlin", RawBucket(earlier, earlier + 2 * hour, 100, 0), earlier + 72 * hour)
        assertEquals(50L, out2.getValue(day(2026, 3, 29)).first)
        assertEquals(50L, out2.getValue(day(2026, 3, 30)).first)
    }

    @Test
    fun proportionDoesNotOverflow() {
        val big = Long.MAX_VALUE / 2
        assertEquals(big / 4 * 3 + (big % 4) * 3 / 4, DayBinner.proportion(big, 3, 4))
        assertEquals(0L, DayBinner.proportion(0, 3, 4))
        assertEquals(10L, DayBinner.proportion(10, 5, 5))
    }
}
