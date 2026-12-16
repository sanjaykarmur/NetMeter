package com.matrix.netmeter.data.stats

import com.matrix.netmeter.core.AppState
import com.matrix.netmeter.core.Counter
import com.matrix.netmeter.core.DayMath
import com.matrix.netmeter.core.NetworkKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

/**
 * Reads the complete per-app history Android still holds, for both networks, in every state.
 *
 * Strategy (verified against the AOSP NetworkStatsService/NetworkStatsCollection sources for
 * API 28 and API 36):
 *
 * 1. `querySummary(network, null, 0, end)` lists every UID with traffic and the states it was
 *    recorded under. With a null subscriber ID, the mobile template matches every mobile network
 *    (all SIMs, including SIMs no longer inserted) on Android 9 and later.
 * 2. For each UID and state, `queryDetailsForUidTagState(..., TAG_NONE, state)` returns the
 *    stored buckets. TAG_NONE is the untagged total, so socket-tagged traffic is never counted
 *    twice, and each state is queried separately, so totals are exactly foreground + background.
 * 3. The query window starts at 0 (the earliest record Android kept) and ends one day after now.
 *    Android's history queries silently drop every bucket that sticks out of the requested
 *    window — including the bucket currently being recorded — so the window is deliberately
 *    wider and NetMeter places the bytes on days itself (see [DayBinner]).
 *
 * Nothing here estimates: a failed query is reported as such and never turns into zero.
 */
class LiveHistoryCollector(
    private val gateway: NetworkStatsGateway,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zoneProvider: () -> ZoneId = ZoneId::systemDefault,
) {

    /**
     * @throws SecurityException when Usage Access is not granted (or was revoked mid-read).
     */
    suspend fun collect(onProgress: (Float) -> Unit = {}): LiveHistory = coroutineScope {
        val now = clock()
        val zone = zoneProvider()
        val binner = DayBinner(DayMath(zone))
        val queryEnd = now + QUERY_END_PADDING_MILLIS

        val status = HashMap<NetworkKind, NetworkReadStatus>()
        val tasks = ArrayList<Task>()
        for (network in NetworkKind.entries) {
            val states = try {
                withContext(ioDispatcher) { gateway.uidStatesWithTraffic(network, QUERY_START, queryEnd) }
            } catch (e: SecurityException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status[network] = NetworkReadStatus.Failed(e.message ?: e.javaClass.simpleName)
                continue
            }
            status[network] = NetworkReadStatus.Complete
            for ((uid, uidStates) in states) {
                // A state-less record is only used when the UID has no per-state records; otherwise
                // it would overlap the foreground/background records and be counted twice.
                val effective = if (AppState.FOREGROUND in uidStates || AppState.BACKGROUND in uidStates) {
                    uidStates - AppState.UNSPECIFIED
                } else {
                    uidStates
                }
                for (state in effective) tasks += Task(network, uid, state)
            }
        }

        val perUid = HashMap<Int, HashMap<Int, LongArray>>()
        val mergeLock = Mutex()
        val done = AtomicInteger(0)
        val failures = HashMap<NetworkKind, Int>()
        val earliest = HashMap<NetworkKind, Long>()
        val bucketDurations = HashMap<Long, Int>()
        var foregroundSeen = false
        var skippedFuture = 0L

        onProgress(if (tasks.isEmpty()) 1f else 0f)

        val permits = Semaphore(PARALLELISM)
        tasks.map { task ->
            async(ioDispatcher) {
                permits.withPermit {
                    val result = runCatchingQuery { gateway.history(task.network, task.uid, task.state, QUERY_START, queryEnd) }
                    // Bin outside the lock; merge under it.
                    val local = HashMap<Int, LongArray>()
                    var localEarliest = Long.MAX_VALUE
                    var localSkipped = 0L
                    var localForeground = false
                    val localDurations = HashMap<Long, Int>()
                    if (result != null) {
                        val rxIndex = Counter.index(task.network, task.state, Counter.RX)
                        val txIndex = Counter.index(task.network, task.state, Counter.TX)
                        for (bucket in result) {
                            if (bucket.rxBytes <= 0 && bucket.txBytes <= 0) continue
                            val placed = binner.split(bucket, now) { day, rx, tx ->
                                val counters = local.getOrPut(day) { LongArray(Counter.STRIDE) }
                                counters[rxIndex] += rx
                                counters[txIndex] += tx
                            }
                            if (!placed) {
                                localSkipped += bucket.rxBytes + bucket.txBytes
                                continue
                            }
                            if (bucket.start < localEarliest) localEarliest = bucket.start
                            if (task.state == AppState.FOREGROUND) localForeground = true
                            val duration = bucket.end - bucket.start
                            localDurations[duration] = (localDurations[duration] ?: 0) + 1
                        }
                    }
                    mergeLock.withLock {
                        if (result == null) {
                            failures[task.network] = (failures[task.network] ?: 0) + 1
                        } else {
                            val target = perUid.getOrPut(task.uid) { HashMap() }
                            for ((day, counters) in local) {
                                val existing = target[day]
                                if (existing == null) {
                                    target[day] = counters
                                } else {
                                    for (i in 0 until Counter.STRIDE) existing[i] += counters[i]
                                }
                            }
                            if (localEarliest != Long.MAX_VALUE) {
                                val current = earliest[task.network]
                                if (current == null || localEarliest < current) earliest[task.network] = localEarliest
                            }
                            for ((duration, count) in localDurations) {
                                bucketDurations[duration] = (bucketDurations[duration] ?: 0) + count
                            }
                            foregroundSeen = foregroundSeen || localForeground
                            skippedFuture += localSkipped
                        }
                    }
                    onProgress(done.incrementAndGet().toFloat() / tasks.size)
                }
            }
        }.awaitAll()

        for ((network, failed) in failures) {
            val total = tasks.count { it.network == network }
            status[network] = if (failed >= total) {
                NetworkReadStatus.Failed("All $total history queries failed")
            } else {
                NetworkReadStatus.Incomplete(failed, total)
            }
        }

        LiveHistory(
            collectedAt = now,
            zone = zone,
            perUid = perUid,
            earliestRecordMillis = earliest.values.minOrNull(),
            earliestRecordPerNetwork = earliest,
            typicalBucketMillis = bucketDurations.maxByOrNull { it.value }?.key,
            status = status,
            foregroundStateSeen = foregroundSeen,
            skippedFutureBytes = skippedFuture,
        )
    }

    /** Returns null for an ordinary query failure; rethrows access and cancellation errors. */
    private inline fun <T> runCatchingQuery(block: () -> T): T? = try {
        block()
    } catch (e: SecurityException) {
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private data class Task(val network: NetworkKind, val uid: Int, val state: AppState)

    companion object {
        const val QUERY_START = 0L

        /** Must exceed Android's bucket length so the bucket being recorded now is returned. */
        const val QUERY_END_PADDING_MILLIS = 24L * 60 * 60 * 1000

        /** Concurrent binder queries; Android serialises most of the work server-side anyway. */
        private const val PARALLELISM = 4
    }
}
