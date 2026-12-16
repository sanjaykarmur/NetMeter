package com.matrix.netmeter.data.stats

import com.matrix.netmeter.core.AppState
import com.matrix.netmeter.core.NetworkKind

/** One stored Android history bucket for a single UID / state / network. */
data class RawBucket(val start: Long, val end: Long, val rxBytes: Long, val txBytes: Long)

/**
 * The only boundary between NetMeter and Android's network statistics service.
 * The Android implementation wraps [android.app.usage.NetworkStatsManager]; tests use a fake.
 *
 * Implementations must throw [SecurityException] when Usage Access is missing, and
 * [StatsQueryException] for any other failure, so that callers never mistake a failed
 * query for zero usage.
 */
interface NetworkStatsGateway {

    /**
     * UIDs that have any recorded traffic on [network] between [start] and [end], with the
     * app states they were recorded under.
     */
    fun uidStatesWithTraffic(network: NetworkKind, start: Long, end: Long): Map<Int, Set<AppState>>

    /** The stored history buckets of one UID in one state. */
    fun history(network: NetworkKind, uid: Int, state: AppState, start: Long, end: Long): List<RawBucket>
}

class StatsQueryException(message: String, cause: Throwable? = null) : Exception(message, cause)
