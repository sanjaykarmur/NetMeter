package com.matrix.netmeter.data.stats

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import com.matrix.netmeter.core.AppState
import com.matrix.netmeter.core.NetworkKind

/**
 * [NetworkStatsGateway] backed by [NetworkStatsManager] (API 23+, used here from API 28).
 *
 * - The subscriber ID is always null. On Android 9+ the framework then builds the "all mobile
 *   networks" template, so every SIM's history (including removed SIMs) is included and no phone
 *   permission is needed. Android 10+ would refuse to give a third-party app the subscriber ID anyway.
 * - Each [NetworkStats] holds a binder session and is always closed.
 */
class AndroidNetworkStatsGateway(context: Context) : NetworkStatsGateway {

    private val manager: NetworkStatsManager =
        context.getSystemService(NetworkStatsManager::class.java)
            ?: throw StatsQueryException("NetworkStatsManager is not available on this device")

    @Suppress("DEPRECATION") // The TYPE_* constants are still the documented arguments of these methods.
    private fun NetworkKind.connectivityType(): Int = when (this) {
        NetworkKind.MOBILE -> ConnectivityManager.TYPE_MOBILE
        NetworkKind.WIFI -> ConnectivityManager.TYPE_WIFI
    }

    override fun uidStatesWithTraffic(network: NetworkKind, start: Long, end: Long): Map<Int, Set<AppState>> {
        val stats = wrap { manager.querySummary(network.connectivityType(), null, start, end) }
            ?: throw StatsQueryException("querySummary returned no result for $network")
        val result = HashMap<Int, MutableSet<AppState>>()
        try {
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                if (!stats.getNextBucket(bucket)) break
                if (bucket.rxBytes <= 0L && bucket.txBytes <= 0L) continue
                result.getOrPut(bucket.uid) { HashSet(2) }.add(bucket.state.toAppState())
            }
        } finally {
            stats.close()
        }
        return result
    }

    override fun history(network: NetworkKind, uid: Int, state: AppState, start: Long, end: Long): List<RawBucket> {
        val androidState = when (state) {
            AppState.FOREGROUND -> NetworkStats.Bucket.STATE_FOREGROUND
            AppState.BACKGROUND -> NetworkStats.Bucket.STATE_DEFAULT
            AppState.UNSPECIFIED -> NetworkStats.Bucket.STATE_ALL
        }
        val stats = wrap {
            manager.queryDetailsForUidTagState(
                network.connectivityType(), null, start, end, uid, NetworkStats.Bucket.TAG_NONE, androidState,
            )
        } ?: throw StatsQueryException("History query returned no result for uid $uid")
        val buckets = ArrayList<RawBucket>()
        try {
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                if (!stats.getNextBucket(bucket)) break
                buckets += RawBucket(bucket.startTimeStamp, bucket.endTimeStamp, bucket.rxBytes, bucket.txBytes)
            }
        } finally {
            stats.close()
        }
        return buckets
    }

    private fun Int.toAppState(): AppState = when (this) {
        NetworkStats.Bucket.STATE_FOREGROUND -> AppState.FOREGROUND
        NetworkStats.Bucket.STATE_DEFAULT -> AppState.BACKGROUND
        else -> AppState.UNSPECIFIED
    }

    /** Keeps SecurityException (missing Usage Access) distinct from every other failure. */
    private inline fun <T> wrap(block: () -> T): T = try {
        block()
    } catch (e: SecurityException) {
        throw e
    } catch (e: RuntimeException) {
        throw StatsQueryException(e.message ?: e.javaClass.simpleName, e)
    } catch (e: android.os.RemoteException) {
        throw StatsQueryException("Network statistics service did not respond", e)
    }
}
