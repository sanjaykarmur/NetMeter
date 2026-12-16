package com.matrix.netmeter.core

/** The two network families NetMeter reports. They never overlap: Android records them as different network identities. */
enum class NetworkKind { MOBILE, WIFI }

/**
 * The app state a byte was recorded under.
 *
 * Android records per-app traffic in two "sets": foreground and default (= background).
 * [UNSPECIFIED] is used only if a device reports traffic without a state, which stock Android
 * does not do; such bytes count towards totals but never towards foreground/background.
 */
enum class AppState { FOREGROUND, BACKGROUND, UNSPECIFIED }

/** The ALL / MOBILE DATA / WIFI tabs. */
enum class NetworkFilter(val networks: List<NetworkKind>) {
    ALL(listOf(NetworkKind.MOBILE, NetworkKind.WIFI)),
    MOBILE(listOf(NetworkKind.MOBILE)),
    WIFI(listOf(NetworkKind.WIFI)),
}

/**
 * Layout of the per-day counter block used everywhere in the engine:
 * 2 networks x 3 states x 2 directions = 12 longs.
 */
object Counter {
    const val STRIDE = 12
    const val RX = 0
    const val TX = 1

    fun index(network: NetworkKind, state: AppState, direction: Int): Int =
        network.ordinal * 6 + state.ordinal * 2 + direction
}

/**
 * Byte counters summed over some period, in the [Counter] layout.
 * All accessors take a [NetworkFilter] so the same value object serves every tab.
 */
class UsageCounters(val values: LongArray = LongArray(Counter.STRIDE)) {

    fun add(other: LongArray, offset: Int = 0) {
        for (i in 0 until Counter.STRIDE) values[i] += other[offset + i]
    }

    fun add(other: UsageCounters) = add(other.values, 0)

    private inline fun sum(filter: NetworkFilter, states: Array<AppState>, directions: IntArray): Long {
        var total = 0L
        for (network in filter.networks) {
            for (state in states) {
                for (direction in directions) total += values[Counter.index(network, state, direction)]
            }
        }
        return total
    }

    fun downloaded(filter: NetworkFilter): Long = sum(filter, ALL_STATES, RX_ONLY)
    fun uploaded(filter: NetworkFilter): Long = sum(filter, ALL_STATES, TX_ONLY)
    fun total(filter: NetworkFilter): Long = sum(filter, ALL_STATES, BOTH)
    fun foreground(filter: NetworkFilter): Long = sum(filter, FG_ONLY, BOTH)
    fun background(filter: NetworkFilter): Long = sum(filter, BG_ONLY, BOTH)
    fun unspecifiedState(filter: NetworkFilter): Long = sum(filter, UNSPEC_ONLY, BOTH)

    fun isZero(): Boolean = values.all { it == 0L }

    companion object {
        private val ALL_STATES = AppState.entries.toTypedArray()
        private val FG_ONLY = arrayOf(AppState.FOREGROUND)
        private val BG_ONLY = arrayOf(AppState.BACKGROUND)
        private val UNSPEC_ONLY = arrayOf(AppState.UNSPECIFIED)
        private val RX_ONLY = intArrayOf(Counter.RX)
        private val TX_ONLY = intArrayOf(Counter.TX)
        private val BOTH = intArrayOf(Counter.RX, Counter.TX)
    }
}

/** An inclusive range of local calendar days, expressed as epoch days. */
data class DayRange(val startDay: Int, val endDay: Int) {
    init {
        require(startDay <= endDay) { "startDay $startDay is after endDay $endDay" }
    }

    val dayCount: Int get() = endDay - startDay + 1
    operator fun contains(day: Int): Boolean = day in startDay..endDay
}
