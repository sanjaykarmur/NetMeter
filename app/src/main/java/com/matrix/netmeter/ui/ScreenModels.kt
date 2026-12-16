package com.matrix.netmeter.ui

import com.matrix.netmeter.core.DayRange
import com.matrix.netmeter.core.NetworkFilter
import com.matrix.netmeter.core.UsageCounters
import com.matrix.netmeter.data.apps.AppSection
import com.matrix.netmeter.data.dataset.AppRow
import com.matrix.netmeter.data.dataset.AppUsage
import com.matrix.netmeter.data.dataset.BinSize
import com.matrix.netmeter.data.dataset.ChartBin
import com.matrix.netmeter.data.dataset.DayStatus
import com.matrix.netmeter.data.dataset.SortOrder
import com.matrix.netmeter.data.dataset.StateSplit
import com.matrix.netmeter.data.dataset.UsageDataset
import com.matrix.netmeter.data.dataset.UsageQueries
import com.matrix.netmeter.data.dataset.UsageSummary

enum class RangePreset { TODAY, YESTERDAY, LAST_7_DAYS, LAST_30_DAYS, ALL_HISTORY, CUSTOM }

data class RangeSelection(
    val preset: RangePreset,
    val customStart: Int? = null,
    val customEnd: Int? = null,
) {
    /** The period the user asked for, never extending past today. */
    fun resolve(today: Int, earliest: Int?): DayRange = when (preset) {
        RangePreset.TODAY -> DayRange(today, today)
        RangePreset.YESTERDAY -> DayRange(today - 1, today - 1)
        RangePreset.LAST_7_DAYS -> DayRange(today - 6, today)
        RangePreset.LAST_30_DAYS -> DayRange(today - 29, today)
        RangePreset.ALL_HISTORY -> DayRange(minOf(earliest ?: today, today), today)
        RangePreset.CUSTOM -> {
            val start = (customStart ?: today).coerceAtMost(today)
            val end = (customEnd ?: start).coerceIn(start, today)
            DayRange(start, end)
        }
    }
}

/** Everything about a tab that does not depend on its search text or sort order. */
class TabBase(
    val filter: NetworkFilter,
    val requested: DayRange,
    /** [requested] clipped to days that can have records; null if none can. */
    val effective: DayRange?,
    val earliestDay: Int?,
    val rows: List<AppRow>,
    val summary: UsageSummary,
    val bins: List<ChartBin>,
    val binSize: BinSize,
    val hasGaps: Boolean,
)

class SectionModel(val section: AppSection, val rows: List<AppRow>, val total: Long)

class TabContent(
    val base: TabBase,
    val query: String,
    val sort: SortOrder,
    val sections: List<SectionModel>,
    val maxTotal: Long,
) {
    val visibleCount: Int get() = sections.sumOf { it.rows.size }
}

class DetailsModel(
    val app: AppUsage,
    val requested: DayRange,
    val effective: DayRange?,
    val counters: UsageCounters,
    val split: StateSplit,
    val bins: List<ChartBin>,
    val binSize: BinSize,
    val allHistory: UsageCounters,
    val firstRecordDay: Int?,
    val earliestDay: Int?,
)

class AnalyticsModel(
    val filter: NetworkFilter,
    val requested: DayRange,
    val effective: DayRange?,
    val summary: UsageSummary,
    val bins: List<ChartBin>,
    val binSize: BinSize,
    /** Daily bins without records that have no app state, for the foreground/background chart. */
    val stateBins: List<ChartBin>,
    val topRows: List<AppRow>,
    val daysWithRecords: Int,
    val busiest: ChartBin?,
)

object ScreenModels {

    fun requestedRange(dataset: UsageDataset, selection: RangeSelection): DayRange =
        selection.resolve(dataset.today, dataset.coverage.earliestDay(NetworkFilter.ALL))

    fun tabBase(dataset: UsageDataset, selection: RangeSelection, filter: NetworkFilter, includeIdle: Boolean): TabBase {
        val requested = requestedRange(dataset, selection)
        val effective = dataset.effectiveRange(requested, filter)
        val rows = UsageQueries.rows(dataset, effective, filter, includeIdle)
        val points = UsageQueries.daily(dataset, requested, filter)
        val binSize = UsageQueries.binSizeFor(points.size)
        val effectivePoints = effective?.let { r -> points.filter { it.day in r } }.orEmpty()
        return TabBase(
            filter = filter,
            requested = requested,
            effective = effective,
            earliestDay = dataset.coverage.earliestDay(filter),
            rows = rows,
            summary = UsageQueries.summary(dataset, rows, filter),
            bins = UsageQueries.bin(points, binSize),
            binSize = binSize,
            hasGaps = effectivePoints.any { it.status != DayStatus.COMPLETE },
        )
    }

    fun tabContent(base: TabBase, query: String, sort: SortOrder): TabContent {
        val sorted = UsageQueries.filterAndSort(base.rows, query, sort)
        val sections = AppSection.entries.mapNotNull { section ->
            val rows = sorted.filter { it.section == section }
            if (rows.isEmpty()) null else SectionModel(section, rows, rows.sumOf { it.total })
        }
        return TabContent(base, query, sort, sections, base.rows.maxOfOrNull { it.total } ?: 0L)
    }

    fun details(dataset: UsageDataset, key: String, selection: RangeSelection, filter: NetworkFilter): DetailsModel? {
        val app = dataset.app(key) ?: return null
        val requested = requestedRange(dataset, selection)
        val effective = dataset.effectiveRange(requested, NetworkFilter.ALL)
        val counters = effective?.let { app.series.sum(it) } ?: UsageCounters()
        val points = UsageQueries.daily(dataset, requested, filter, only = app)
        val binSize = UsageQueries.binSizeFor(points.size)
        val everything = DayRange(Int.MIN_VALUE / 2, dataset.today)
        return DetailsModel(
            app = app,
            requested = requested,
            effective = effective,
            counters = counters,
            split = UsageQueries.stateSplit(dataset, app, counters, NetworkFilter.ALL),
            bins = UsageQueries.bin(points, binSize),
            binSize = binSize,
            allHistory = app.series.sum(everything),
            firstRecordDay = app.series.firstDay,
            earliestDay = dataset.coverage.earliestDay(NetworkFilter.ALL),
        )
    }

    fun analytics(dataset: UsageDataset, selection: RangeSelection, filter: NetworkFilter): AnalyticsModel {
        val requested = requestedRange(dataset, selection)
        val effective = dataset.effectiveRange(requested, filter)
        val rows = UsageQueries.rows(dataset, effective, filter, includeIdle = false)
        val points = UsageQueries.daily(dataset, requested, filter)
        val binSize = UsageQueries.binSizeFor(points.size)
        val bins = UsageQueries.bin(points, binSize)
        return AnalyticsModel(
            filter = filter,
            requested = requested,
            effective = effective,
            summary = UsageQueries.summary(dataset, rows, filter),
            bins = bins,
            binSize = binSize,
            stateBins = UsageQueries.bin(UsageQueries.daily(dataset, requested, filter, withStateOnly = true), binSize),
            topRows = UsageQueries.topApps(rows, 8),
            daysWithRecords = points.count { it.status != DayStatus.UNAVAILABLE },
            busiest = bins.filter { it.status != DayStatus.UNAVAILABLE }
                .maxByOrNull { it.counters.total(filter) }
                ?.takeIf { it.counters.total(filter) > 0 },
        )
    }
}
