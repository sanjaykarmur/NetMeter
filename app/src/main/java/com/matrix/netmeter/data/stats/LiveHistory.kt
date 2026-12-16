package com.matrix.netmeter.data.stats

import com.matrix.netmeter.core.NetworkKind
import java.time.ZoneId

/** Outcome of reading one network's history from Android. */
sealed interface NetworkReadStatus {
    /** Every query succeeded. */
    data object Complete : NetworkReadStatus

    /** The UID list was read, but [failedQueries] of [totalQueries] per-UID queries failed. */
    data class Incomplete(val failedQueries: Int, val totalQueries: Int) : NetworkReadStatus

    /** Nothing could be read for this network. Its usage is unknown, not zero. */
    data class Failed(val reason: String) : NetworkReadStatus
}

/**
 * Everything Android returned in one pass, already binned into local days.
 *
 * @property perUid uid -> (epochDay -> counters in [com.matrix.netmeter.core.Counter] layout)
 * @property earliestRecordMillis start of the oldest bucket with traffic across both networks.
 *   Android rotates per-UID history as a whole, so this is the start of the usable window.
 */
class LiveHistory(
    val collectedAt: Long,
    val zone: ZoneId,
    val perUid: Map<Int, Map<Int, LongArray>>,
    val earliestRecordMillis: Long?,
    val earliestRecordPerNetwork: Map<NetworkKind, Long>,
    val typicalBucketMillis: Long?,
    val status: Map<NetworkKind, NetworkReadStatus>,
    /** True when at least one byte was recorded as foreground traffic. */
    val foregroundStateSeen: Boolean,
    /** Bytes in buckets that start after the collection time (clock changes); not shown anywhere. */
    val skippedFutureBytes: Long,
) {
    fun isUsable(network: NetworkKind): Boolean = status[network] !is NetworkReadStatus.Failed
}
