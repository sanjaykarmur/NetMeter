package com.matrix.netmeter.data.dataset

import com.matrix.netmeter.core.Counter
import com.matrix.netmeter.core.DayRange
import com.matrix.netmeter.core.NetworkFilter
import com.matrix.netmeter.core.NetworkKind
import com.matrix.netmeter.core.UsageCounters
import com.matrix.netmeter.data.apps.AppIdentity
import com.matrix.netmeter.data.stats.NetworkReadStatus

/** Per-day counters of one app, sorted by day, [Counter.STRIDE] longs per day. */
class DaySeries(val days: IntArray, val values: LongArray) {

    init {
        require(values.size == days.size * Counter.STRIDE)
    }

    val isEmpty: Boolean get() = days.isEmpty()
    val firstDay: Int? get() = days.firstOrNull()

    /** Index of the first stored day >= [day]. */
    fun lowerBound(day: Int): Int {
        var low = 0
        var high = days.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (days[mid] < day) low = mid + 1 else high = mid
        }
        return low
    }

    fun sum(range: DayRange, into: UsageCounters = UsageCounters()): UsageCounters {
        var i = lowerBound(range.startDay)
        while (i < days.size && days[i] <= range.endDay) {
            into.add(values, i * Counter.STRIDE)
            i++
        }
        return into
    }

    inline fun forEachDay(range: DayRange, action: (day: Int, offset: Int) -> Unit) {
        var i = lowerBound(range.startDay)
        while (i < days.size && days[i] <= range.endDay) {
            action(days[i], i * Counter.STRIDE)
            i++
        }
    }

    companion object {
        val EMPTY = DaySeries(IntArray(0), LongArray(0))
    }
}

class AppUsage(
    val identity: AppIdentity,
    val series: DaySeries,
    /** Android UIDs whose records make up this entry (several for Android OS). */
    val uids: IntArray,
    /** Per-UID labels for the Android OS entry, e.g. "1000 · android.uid.system". */
    val uidLabels: Map<Int, String> = emptyMap(),
)

enum class DayStatus { COMPLETE, PARTIAL, UNAVAILABLE }

/**
 * Which days have genuine records, per network, and where they come from.
 *
 * A day/network is served either from NetMeter's saved archive or from Android's live history,
 * never both, so nothing is double counted.
 */
class Coverage(
    val today: Int,
    /** First day with any live per-app record (may be incomplete), or null if Android returned none. */
    val liveStartDay: Int?,
    val liveStartMillis: Long?,
    val liveStatus: Map<NetworkKind, NetworkReadStatus>,
    private val archivedDays: Map<NetworkKind, IntArray>,
    private val archivedPartialDays: Map<NetworkKind, Set<Int>>,
) {
    fun isArchived(network: NetworkKind, day: Int): Boolean =
        archivedDays[network]?.let { java.util.Arrays.binarySearch(it, day) >= 0 } ?: false

    fun liveCovers(network: NetworkKind, day: Int): Boolean {
        val start = liveStartDay ?: return false
        val status = liveStatus[network] ?: return false
        return status !is NetworkReadStatus.Failed && day in start..today
    }

    fun status(network: NetworkKind, day: Int): DayStatus {
        if (day > today) return DayStatus.UNAVAILABLE
        if (isArchived(network, day)) {
            return if (archivedPartialDays[network]?.contains(day) == true) DayStatus.PARTIAL else DayStatus.COMPLETE
        }
        if (!liveCovers(network, day)) return DayStatus.UNAVAILABLE
        if (liveStatus[network] is NetworkReadStatus.Incomplete) return DayStatus.PARTIAL
        // The first day of Android's window usually starts mid-day: older buckets were deleted.
        return if (day == liveStartDay) DayStatus.PARTIAL else DayStatus.COMPLETE
    }

    fun status(filter: NetworkFilter, day: Int): DayStatus {
        val statuses = filter.networks.map { status(it, day) }
        return when {
            statuses.all { it == DayStatus.COMPLETE } -> DayStatus.COMPLETE
            statuses.all { it == DayStatus.UNAVAILABLE } -> DayStatus.UNAVAILABLE
            else -> DayStatus.PARTIAL
        }
    }

    fun archivedDayCount(network: NetworkKind): Int = archivedDays[network]?.size ?: 0

    fun earliestArchivedDay(): Int? = archivedDays.values.mapNotNull { it.firstOrNull() }.minOrNull()

    /** The earliest day for which any genuine per-app record exists, from either source. */
    fun earliestDay(filter: NetworkFilter = NetworkFilter.ALL): Int? {
        val candidates = ArrayList<Int>()
        for (network in filter.networks) {
            archivedDays[network]?.firstOrNull()?.let(candidates::add)
            if (liveStartDay != null && liveStatus[network] !is NetworkReadStatus.Failed && liveStatus[network] != null) {
                candidates += liveStartDay
            }
        }
        return candidates.minOrNull()
    }
}

class UsageDataset(
    val apps: List<AppUsage>,
    val coverage: Coverage,
    val generatedAt: Long,
    val zoneId: String,
    val today: Int,
    /** False when the device reported no foreground traffic at all: the split is then not trustworthy. */
    val foregroundStateReported: Boolean,
    val typicalBucketMillis: Long?,
) {
    private val byKey: Map<String, AppUsage> = apps.associateBy { it.identity.key }

    fun app(key: String): AppUsage? = byKey[key]

    val isEmpty: Boolean get() = apps.none { !it.series.isEmpty }

    /** Clips [requested] to days that can have records; null if nothing in it can. */
    fun effectiveRange(requested: DayRange, filter: NetworkFilter): DayRange? {
        val earliest = coverage.earliestDay(filter) ?: return null
        val start = maxOf(requested.startDay, earliest)
        val end = minOf(requested.endDay, today)
        return if (start > end) null else DayRange(start, end)
    }
}
