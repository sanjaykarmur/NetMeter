package com.matrix.netmeter.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Local-calendar day arithmetic. Days are identified by [LocalDate.toEpochDay] in a fixed zone,
 * and day boundaries are real instants, so 23- and 25-hour DST days are handled correctly.
 */
class DayMath(val zone: ZoneId) {

    fun epochDayOf(millis: Long): Int =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toEpochDay().toInt()

    fun startOfDay(epochDay: Int): Long =
        LocalDate.ofEpochDay(epochDay.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()

    fun endOfDay(epochDay: Int): Long = startOfDay(epochDay + 1)

    fun localDate(epochDay: Int): LocalDate = LocalDate.ofEpochDay(epochDay.toLong())
}
