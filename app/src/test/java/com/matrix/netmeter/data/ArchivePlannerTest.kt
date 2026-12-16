package com.matrix.netmeter.data

import com.matrix.netmeter.core.AppState
import com.matrix.netmeter.core.NetworkKind
import com.matrix.netmeter.data.Fixtures.HOUR
import com.matrix.netmeter.data.Fixtures.counters
import com.matrix.netmeter.data.Fixtures.day
import com.matrix.netmeter.data.Fixtures.rx
import com.matrix.netmeter.data.Fixtures.startOf
import com.matrix.netmeter.data.Fixtures.tx
import com.matrix.netmeter.data.apps.AppIdentity
import com.matrix.netmeter.data.archive.ArchivePlanner
import com.matrix.netmeter.data.dataset.ArchivedDay
import com.matrix.netmeter.data.dataset.ArchivedRow
import com.matrix.netmeter.data.stats.NetworkReadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchivePlannerTest {

    private val today = day(2026, 12, 16)

    @Test
    fun onlySettledDaysOfCompletelyReadNetworksAreSaved() {
        val now = startOf(today) + 10 * HOUR
        val live = Fixtures.live(
            perUid = emptyMap(),
            earliest = startOf(today - 4) + 5 * HOUR,
            collectedAt = now,
            status = mapOf(NetworkKind.MOBILE to NetworkReadStatus.Complete, NetworkKind.WIFI to NetworkReadStatus.Incomplete(1, 3)),
        )
        val plan = ArchivePlanner.plan(live, alreadyArchived = mapOf(NetworkKind.MOBILE to setOf(today - 3)), now = now)
        // Yesterday ended less than 24 h ago, so it is not settled yet; today - 2 ended 34 h ago.
        assertEquals(
            listOf(
                ArchivedDay(today - 4, NetworkKind.MOBILE, partial = true),
                ArchivedDay(today - 2, NetworkKind.MOBILE, partial = false),
            ),
            plan,
        )
    }

    @Test
    fun nothingIsPlannedWithoutAnyRecords() {
        val now = startOf(today)
        assertTrue(ArchivePlanner.plan(Fixtures.live(emptyMap(), null, now), emptyMap(), now).isEmpty())
    }

    @Test
    fun rowsAreSummedPerAppKeyAndOnlyForPlannedDaysAndNetworks() {
        val d = today - 2
        val live = Fixtures.live(
            perUid = mapOf(
                1000 to mapOf(d to counters(rx(NetworkKind.WIFI, AppState.BACKGROUND) to 10)),
                1013 to mapOf(d to counters(rx(NetworkKind.WIFI, AppState.BACKGROUND) to 5, tx(NetworkKind.WIFI, AppState.BACKGROUND) to 1)),
                10050 to mapOf(
                    d to counters(rx(NetworkKind.MOBILE, AppState.FOREGROUND) to 99, rx(NetworkKind.WIFI, AppState.FOREGROUND) to 7),
                    d + 1 to counters(rx(NetworkKind.WIFI, AppState.FOREGROUND) to 1_000),
                ),
            ),
            earliest = startOf(d),
            collectedAt = startOf(today),
        )
        val rows = ArchivePlanner.rows(live, listOf(ArchivedDay(d, NetworkKind.WIFI, false)), Fixtures::identityForUid)
            .sortedBy { it.appKey }
        assertEquals(
            listOf(
                ArchivedRow(d, NetworkKind.WIFI, "pkg:com.example.alpha", AppState.FOREGROUND, 7, 0),
                ArchivedRow(d, NetworkKind.WIFI, AppIdentity.KEY_ANDROID_OS, AppState.BACKGROUND, 15, 1),
            ),
            rows,
        )
    }
}
