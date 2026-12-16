package com.matrix.netmeter.data.stats

import com.matrix.netmeter.core.DayMath

/**
 * Splits Android history buckets into local calendar days.
 *
 * Android stores per-app history in fixed buckets (commonly 2 hours) aligned to UTC. When a
 * bucket crosses local midnight, Android's own summary queries divide its bytes between the
 * two sides in proportion to time; NetMeter applies exactly the same rule, but keeps the
 * division exact so that no byte is lost or duplicated by rounding.
 *
 * The bucket that is still being recorded is spread only over its elapsed part (up to `now`).
 * Buckets that start in the future (device clock moved backwards) cannot be placed on a real
 * calendar day and are reported as skipped rather than guessed.
 */
class DayBinner(private val dayMath: DayMath) {

    /**
     * @return false when the bucket was skipped because it starts at or after [now].
     */
    inline fun split(
        bucket: RawBucket,
        now: Long,
        sink: (epochDay: Int, rxBytes: Long, txBytes: Long) -> Unit,
    ): Boolean {
        if (bucket.start >= now) return false
        val effectiveEnd = minOf(bucket.end, now).coerceAtLeast(bucket.start + 1)
        val duration = effectiveEnd - bucket.start
        var day = epochDayOf(bucket.start)
        var segmentStart = bucket.start
        var remainingRx = bucket.rxBytes
        var remainingTx = bucket.txBytes
        while (true) {
            val nextDayStart = startOfDay(day + 1)
            if (effectiveEnd <= nextDayStart) {
                sink(day, remainingRx, remainingTx)
                return true
            }
            val overlap = nextDayStart - segmentStart
            val partRx = proportion(bucket.rxBytes, overlap, duration)
            val partTx = proportion(bucket.txBytes, overlap, duration)
            sink(day, partRx, partTx)
            remainingRx -= partRx
            remainingTx -= partTx
            segmentStart = nextDayStart
            day++
        }
    }

    fun epochDayOf(millis: Long): Int = dayMath.epochDayOf(millis)
    fun startOfDay(epochDay: Int): Long = dayMath.startOfDay(epochDay)

    companion object {
        /** value * part / whole, rounded down, without overflowing for very large byte counts. */
        fun proportion(value: Long, part: Long, whole: Long): Long {
            if (value == 0L || part <= 0L) return 0L
            if (part >= whole) return value
            return if (value <= Long.MAX_VALUE / part) {
                value * part / whole
            } else {
                java.math.BigInteger.valueOf(value)
                    .multiply(java.math.BigInteger.valueOf(part))
                    .divide(java.math.BigInteger.valueOf(whole))
                    .toLong()
            }
        }
    }
}
