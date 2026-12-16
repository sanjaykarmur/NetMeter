package com.matrix.netmeter.data

import com.matrix.netmeter.core.AppState
import com.matrix.netmeter.core.Counter
import com.matrix.netmeter.core.NetworkKind
import com.matrix.netmeter.data.Fixtures.HOUR
import com.matrix.netmeter.data.Fixtures.day
import com.matrix.netmeter.data.Fixtures.startOf
import com.matrix.netmeter.data.stats.LiveHistoryCollector
import com.matrix.netmeter.data.stats.NetworkReadStatus
import com.matrix.netmeter.data.stats.NetworkStatsGateway
import com.matrix.netmeter.data.stats.RawBucket
import com.matrix.netmeter.data.stats.StatsQueryException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LiveHistoryCollectorTest {

    private val today = day(2026, 12, 16)
    private val now = startOf(today) + 12 * HOUR

    private class FakeGateway(
        val buckets: Map<Triple<NetworkKind, Int, AppState>, List<RawBucket>>,
        val failSummary: Set<NetworkKind> = emptySet(),
        val failHistory: Set<Pair<NetworkKind, Int>> = emptySet(),
        val denyAccess: Boolean = false,
        val extraStates: Map<Pair<NetworkKind, Int>, Set<AppState>> = emptyMap(),
    ) : NetworkStatsGateway {
        val windows = mutableListOf<Pair<Long, Long>>()
        val historyCalls = mutableListOf<Triple<NetworkKind, Int, AppState>>()

        override fun uidStatesWithTraffic(network: NetworkKind, start: Long, end: Long): Map<Int, Set<AppState>> {
            if (denyAccess) throw SecurityException("no usage access")
            if (network in failSummary) throw StatsQueryException("service unavailable")
            windows += start to end
            val result = HashMap<Int, MutableSet<AppState>>()
            for ((key, list) in buckets) if (key.first == network && list.isNotEmpty()) {
                result.getOrPut(key.second) { HashSet() }.add(key.third)
            }
            for ((key, states) in extraStates) if (key.first == network) {
                result.getOrPut(key.second) { HashSet() }.addAll(states)
            }
            return result
        }

        override fun history(network: NetworkKind, uid: Int, state: AppState, start: Long, end: Long): List<RawBucket> {
            synchronized(historyCalls) { historyCalls += Triple(network, uid, state) }
            if ((network to uid) in failHistory) throw StatsQueryException("binder failure")
            return buckets[Triple(network, uid, state)].orEmpty()
        }
    }

    private fun collector(gateway: NetworkStatsGateway) =
        LiveHistoryCollector(gateway, Dispatchers.Unconfined, clock = { now }, zoneProvider = { Fixtures.zone })

    private fun bucketOn(epochDay: Int, hourOfDay: Int, rx: Long, tx: Long): RawBucket {
        val start = startOf(epochDay) + hourOfDay * HOUR
        return RawBucket(start, start + 2 * HOUR, rx, tx)
    }

    @Test
    fun collectsEveryUidStateAndNetworkIntoDays() = runTest {
        val gateway = FakeGateway(
            mapOf(
                Triple(NetworkKind.MOBILE, 10050, AppState.FOREGROUND) to listOf(bucketOn(today - 3, 8, 100, 10), bucketOn(today, 6, 5, 5)),
                Triple(NetworkKind.MOBILE, 10050, AppState.BACKGROUND) to listOf(bucketOn(today - 3, 10, 40, 4)),
                Triple(NetworkKind.WIFI, 10050, AppState.FOREGROUND) to listOf(bucketOn(today - 1, 20, 1_000, 100)),
                Triple(NetworkKind.WIFI, -4, AppState.BACKGROUND) to listOf(bucketOn(today - 80, 0, 7, 3)),
            ),
        )
        val live = collector(gateway).collect()

        val alpha = live.perUid.getValue(10050)
        val d3 = alpha.getValue(today - 3)
        assertEquals(100L, d3[Counter.index(NetworkKind.MOBILE, AppState.FOREGROUND, Counter.RX)])
        assertEquals(40L, d3[Counter.index(NetworkKind.MOBILE, AppState.BACKGROUND, Counter.RX)])
        assertEquals(4L, d3[Counter.index(NetworkKind.MOBILE, AppState.BACKGROUND, Counter.TX)])
        assertEquals(1_000L, alpha.getValue(today - 1)[Counter.index(NetworkKind.WIFI, AppState.FOREGROUND, Counter.RX)])
        assertEquals(7L, live.perUid.getValue(-4).getValue(today - 80)[Counter.index(NetworkKind.WIFI, AppState.BACKGROUND, Counter.RX)])

        assertEquals(startOf(today - 80), live.earliestRecordMillis)
        assertEquals(2 * HOUR, live.typicalBucketMillis)
        assertTrue(live.foregroundStateSeen)
        assertEquals(NetworkReadStatus.Complete, live.status[NetworkKind.MOBILE])
        assertEquals(NetworkReadStatus.Complete, live.status[NetworkKind.WIFI])
    }

    @Test
    fun queriesFromTheBeginningAndPastNowSoTheCurrentBucketIsIncluded() = runTest {
        val gateway = FakeGateway(mapOf(Triple(NetworkKind.WIFI, 10050, AppState.FOREGROUND) to listOf(bucketOn(today, 11, 1, 1))))
        collector(gateway).collect()
        assertTrue(gateway.windows.all { it.first == 0L && it.second >= now + 2 * HOUR })
    }

    @Test
    fun aFailedUidQueryMarksTheNetworkIncompleteInsteadOfZero() = runTest {
        val gateway = FakeGateway(
            mapOf(
                Triple(NetworkKind.MOBILE, 10050, AppState.FOREGROUND) to listOf(bucketOn(today - 1, 8, 100, 10)),
                Triple(NetworkKind.MOBILE, 10051, AppState.FOREGROUND) to listOf(bucketOn(today - 1, 8, 100, 10)),
            ),
            failHistory = setOf(NetworkKind.MOBILE to 10051),
        )
        val live = collector(gateway).collect()
        assertEquals(NetworkReadStatus.Incomplete(1, 2), live.status[NetworkKind.MOBILE])
        assertNull(live.perUid[10051])
    }

    @Test
    fun aFailedNetworkIsReportedAndTheOtherStillLoads() = runTest {
        val gateway = FakeGateway(
            mapOf(Triple(NetworkKind.WIFI, 10050, AppState.BACKGROUND) to listOf(bucketOn(today - 1, 8, 100, 10))),
            failSummary = setOf(NetworkKind.MOBILE),
        )
        val live = collector(gateway).collect()
        assertTrue(live.status[NetworkKind.MOBILE] is NetworkReadStatus.Failed)
        assertFalse(live.isUsable(NetworkKind.MOBILE))
        assertEquals(NetworkReadStatus.Complete, live.status[NetworkKind.WIFI])
        assertFalse(live.foregroundStateSeen)
    }

    @Test
    fun missingUsageAccessIsNotSwallowed() = runTest {
        try {
            collector(FakeGateway(emptyMap(), denyAccess = true)).collect()
            fail("Expected SecurityException")
        } catch (expected: SecurityException) {
            // ok
        }
    }

    @Test
    fun stateLessRecordsAreNotQueriedWhenPerStateRecordsExist() = runTest {
        val gateway = FakeGateway(
            mapOf(Triple(NetworkKind.WIFI, 10050, AppState.FOREGROUND) to listOf(bucketOn(today - 1, 8, 100, 10))),
            extraStates = mapOf((NetworkKind.WIFI to 10050) to setOf(AppState.UNSPECIFIED)),
        )
        collector(gateway).collect()
        assertEquals(listOf(Triple(NetworkKind.WIFI, 10050, AppState.FOREGROUND)), gateway.historyCalls)
    }
}
