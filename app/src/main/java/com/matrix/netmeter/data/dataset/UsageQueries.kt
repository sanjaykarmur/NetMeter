package com.matrix.netmeter.data.dataset

import com.matrix.netmeter.core.DayRange
import com.matrix.netmeter.core.NetworkFilter
import com.matrix.netmeter.core.NetworkKind
import com.matrix.netmeter.core.UsageCounters
import com.matrix.netmeter.data.apps.AppSection
import java.text.Collator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class SortOrder { HIGHEST_FIRST, LOWEST_FIRST, NAME_A_Z }

/** Why a foreground/background split is or is not shown. */
enum class SplitAvailability {
    AVAILABLE,

    /** This device never reported foreground traffic, so the split cannot be trusted. */
    NOT_REPORTED_BY_DEVICE,

    /** Android does not keep app state for this record (removed apps, tethering). */
    NOT_RECORDED_FOR_RECORD,

    /** Some of the bytes were reported without a state. */
    PARTIAL,
}

data class StateSplit(val foreground: Long, val background: Long, val availability: SplitAvailability)

/** One app row in a tab, for the selected period. */
class AppRow(val app: AppUsage, val counters: UsageCounters, val filter: NetworkFilter) {
    val total: Long = counters.total(filter)
    val downloaded: Long = counters.downloaded(filter)
    val uploaded: Long = counters.uploaded(filter)
    val section: AppSection get() = app.identity.section
}

data class UsageSummary(
    val total: Long,
    val downloaded: Long,
    val uploaded: Long,
    val mobile: Long,
    val wifi: Long,
    val foreground: Long,
    val background: Long,
    /** Bytes left out of the foreground/background figures (records without a meaningful state). */
    val bytesWithoutState: Long,
    val splitAvailable: Boolean,
    val appsWithUsage: Int,
)

data class DailyPoint(val day: Int, val counters: UsageCounters, val status: DayStatus)

/** A chart bar: one day, or a week/month when the period is long. */
data class ChartBin(
    val startDay: Int,
    val endDay: Int,
    val counters: UsageCounters,
    val status: DayStatus,
)

enum class BinSize { DAY, WEEK, MONTH }

object UsageQueries {

    fun rows(
        dataset: UsageDataset,
        range: DayRange?,
        filter: NetworkFilter,
        includeIdle: Boolean,
    ): List<AppRow> {
        val result = ArrayList<AppRow>()
        for (app in dataset.apps) {
            val counters = if (range == null) UsageCounters() else app.series.sum(range)
            val row = AppRow(app, counters, filter)
            val keep = row.total > 0 ||
                (includeIdle && app.identity.section == AppSection.INSTALLED && app.identity.iconPackage != null)
            if (keep) result += row
        }
        return result
    }

    fun filterAndSort(
        rows: List<AppRow>,
        query: String,
        sort: SortOrder,
        locale: Locale = Locale.getDefault(),
    ): List<AppRow> {
        val needle = query.trim().lowercase(locale)
        val filtered = if (needle.isEmpty()) rows else rows.filter { row ->
            row.app.identity.label.lowercase(locale).contains(needle) ||
                row.app.identity.packages.any { it.lowercase(locale).contains(needle) }
        }
        val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
        val byName = Comparator<AppRow> { a, b -> collator.compare(a.app.identity.label, b.app.identity.label) }
        val comparator = when (sort) {
            SortOrder.HIGHEST_FIRST -> compareByDescending<AppRow> { it.total }.then(byName)
            SortOrder.LOWEST_FIRST -> compareBy<AppRow> { it.total }.then(byName)
            SortOrder.NAME_A_Z -> byName.thenByDescending { it.total }
        }
        return filtered.sortedWith(comparator)
    }

    fun stateSplit(dataset: UsageDataset, row: AppRow): StateSplit =
        stateSplit(dataset, row.app, row.counters, row.filter)

    fun stateSplit(dataset: UsageDataset, app: AppUsage, counters: UsageCounters, filter: NetworkFilter): StateSplit {
        val fg = counters.foreground(filter)
        val bg = counters.background(filter)
        val availability = when {
            !app.identity.stateSplitMeaningful -> SplitAvailability.NOT_RECORDED_FOR_RECORD
            !dataset.foregroundStateReported -> SplitAvailability.NOT_REPORTED_BY_DEVICE
            counters.unspecifiedState(filter) > 0 -> SplitAvailability.PARTIAL
            else -> SplitAvailability.AVAILABLE
        }
        return StateSplit(fg, bg, availability)
    }

    fun summary(dataset: UsageDataset, rows: List<AppRow>, filter: NetworkFilter): UsageSummary {
        var total = 0L
        var down = 0L
        var up = 0L
        var mobile = 0L
        var wifi = 0L
        var fg = 0L
        var bg = 0L
        var withoutState = 0L
        var count = 0
        for (row in rows) {
            if (row.total <= 0) continue
            count++
            total += row.total
            down += row.downloaded
            up += row.uploaded
            mobile += row.counters.total(NetworkFilter.MOBILE).takeIf { NetworkKind.MOBILE in filter.networks } ?: 0
            wifi += row.counters.total(NetworkFilter.WIFI).takeIf { NetworkKind.WIFI in filter.networks } ?: 0
            if (row.app.identity.stateSplitMeaningful) {
                fg += row.counters.foreground(filter)
                bg += row.counters.background(filter)
                withoutState += row.counters.unspecifiedState(filter)
            } else {
                withoutState += row.total
            }
        }
        return UsageSummary(
            total = total,
            downloaded = down,
            uploaded = up,
            mobile = mobile,
            wifi = wifi,
            foreground = fg,
            background = bg,
            bytesWithoutState = withoutState,
            splitAvailable = dataset.foregroundStateReported && (fg + bg) > 0,
            appsWithUsage = count,
        )
    }

    /**
     * Daily totals over all apps (or [only] one app), with each day's record status.
     * With [withStateOnly], records Android keeps without an app state (removed apps,
     * tethering) are left out, matching the foreground/background split in [summary].
     */
    fun daily(
        dataset: UsageDataset,
        range: DayRange,
        filter: NetworkFilter,
        only: AppUsage? = null,
        withStateOnly: Boolean = false,
    ): List<DailyPoint> {
        val perDay = Array(range.dayCount) { UsageCounters() }
        val apps = if (only != null) listOf(only) else dataset.apps
        for (app in apps) {
            if (withStateOnly && !app.identity.stateSplitMeaningful) continue
            app.series.forEachDay(range) { day, offset ->
                perDay[day - range.startDay].add(app.series.values, offset)
            }
        }
        return List(range.dayCount) { index ->
            val day = range.startDay + index
            DailyPoint(day, perDay[index], dataset.coverage.status(filter, day))
        }
    }

    fun binSizeFor(dayCount: Int): BinSize = when {
        dayCount <= 62 -> BinSize.DAY
        dayCount <= 400 -> BinSize.WEEK
        else -> BinSize.MONTH
    }

    /** Groups daily points into chart bars; a bar is COMPLETE only if every day in it is. */
    fun bin(points: List<DailyPoint>, size: BinSize = binSizeFor(points.size)): List<ChartBin> {
        if (points.isEmpty()) return emptyList()
        if (size == BinSize.DAY) {
            return points.map { ChartBin(it.day, it.day, it.counters, it.status) }
        }
        val bins = ArrayList<ChartBin>()
        var currentKey: LocalDate? = null
        var start = 0
        var end = 0
        var counters = UsageCounters()
        val statuses = ArrayList<DayStatus>()
        fun flush() {
            if (currentKey != null) bins += ChartBin(start, end, counters, combine(statuses))
        }
        for (point in points) {
            val date = LocalDate.ofEpochDay(point.day.toLong())
            val key = when (size) {
                BinSize.WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                else -> date.withDayOfMonth(1)
            }
            if (key != currentKey) {
                flush()
                currentKey = key
                start = point.day
                counters = UsageCounters()
                statuses.clear()
            }
            end = point.day
            counters.add(point.counters)
            statuses += point.status
        }
        flush()
        return bins
    }

    private fun combine(statuses: List<DayStatus>): DayStatus = when {
        statuses.all { it == DayStatus.COMPLETE } -> DayStatus.COMPLETE
        statuses.all { it == DayStatus.UNAVAILABLE } -> DayStatus.UNAVAILABLE
        else -> DayStatus.PARTIAL
    }

    /** Highest-usage rows for the analytics chart. */
    fun topApps(rows: List<AppRow>, limit: Int): List<AppRow> =
        rows.filter { it.total > 0 }.sortedByDescending { it.total }.take(limit)
}
