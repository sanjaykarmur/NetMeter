package com.matrix.netmeter.data

import com.matrix.netmeter.core.AppState
import com.matrix.netmeter.core.DayRange
import com.matrix.netmeter.core.NetworkFilter
import com.matrix.netmeter.core.NetworkKind
import com.matrix.netmeter.data.Fixtures.HOUR
import com.matrix.netmeter.data.Fixtures.counters
import com.matrix.netmeter.data.Fixtures.day
import com.matrix.netmeter.data.Fixtures.rx
import com.matrix.netmeter.data.Fixtures.startOf
import com.matrix.netmeter.data.Fixtures.tx
import com.matrix.netmeter.data.apps.AppIdentity
import com.matrix.netmeter.data.apps.AppKind
import com.matrix.netmeter.data.apps.InstallStatus
import com.matrix.netmeter.data.dataset.ArchiveSnapshot
import com.matrix.netmeter.data.dataset.BinSize
import com.matrix.netmeter.data.dataset.DatasetBuilder
import com.matrix.netmeter.data.dataset.DayStatus
import com.matrix.netmeter.data.dataset.SortOrder
import com.matrix.netmeter.data.dataset.SplitAvailability
import com.matrix.netmeter.data.dataset.UsageDataset
import com.matrix.netmeter.data.dataset.UsageQueries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class UsageQueriesTest {

    private val today = day(2026, 12, 16)
    private val now = startOf(today) + 15 * HOUR
    private val week = DayRange(today - 6, today)

    private fun dataset(foregroundSeen: Boolean = true, idle: List<AppIdentity> = emptyList()): UsageDataset {
        val live = Fixtures.live(
            perUid = mapOf(
                10050 to mapOf(
                    today - 1 to counters(
                        rx(NetworkKind.MOBILE, AppState.FOREGROUND) to 600,
                        tx(NetworkKind.MOBILE, AppState.BACKGROUND) to 100,
                        rx(NetworkKind.WIFI, AppState.FOREGROUND) to 50,
                    ),
                ),
                10051 to mapOf(today to counters(rx(NetworkKind.WIFI, AppState.BACKGROUND) to 2_000)),
                -4 to mapOf(today - 2 to counters(rx(NetworkKind.MOBILE, AppState.BACKGROUND) to 300)),
            ),
            earliest = startOf(today - 3) + 2 * HOUR,
            collectedAt = now,
            foregroundSeen = foregroundSeen,
        )
        return DatasetBuilder.build(
            live, ArchiveSnapshot.EMPTY, Fixtures::identityForUid, Fixtures::identityForArchivedKey,
            idleInstalledApps = idle, now = now, zone = Fixtures.zone,
        )
    }

    @Test
    fun eachTabListsOnlyAppsWithUsageOnThatNetwork() {
        val ds = dataset()
        val mobile = UsageQueries.rows(ds, week, NetworkFilter.MOBILE, includeIdle = false).map { it.app.identity.key }.toSet()
        val wifi = UsageQueries.rows(ds, week, NetworkFilter.WIFI, includeIdle = false).map { it.app.identity.key }.toSet()
        assertEquals(setOf("pkg:com.example.alpha", AppIdentity.KEY_REMOVED), mobile)
        assertEquals(setOf("pkg:com.example.alpha", "pkg:com.example.beta"), wifi)
    }

    @Test
    fun idleInstalledAppsAppearOnlyWhenAskedFor() {
        val idle = AppIdentity("pkg:com.example.idle", AppKind.APP, InstallStatus.INSTALLED, "Idle", listOf("com.example.idle"), false, "com.example.idle", 10099)
        val ds = dataset(idle = listOf(idle))
        assertFalse(UsageQueries.rows(ds, week, NetworkFilter.ALL, false).any { it.app.identity.key == idle.key })
        val withIdle = UsageQueries.rows(ds, week, NetworkFilter.ALL, true).first { it.app.identity.key == idle.key }
        assertEquals(0L, withIdle.total)
    }

    @Test
    fun sortingAndSearchingAreIndependentOfEachOther() {
        val ds = dataset()
        val rows = UsageQueries.rows(ds, week, NetworkFilter.ALL, false)
        assertEquals(
            listOf("pkg:com.example.beta", "pkg:com.example.alpha", AppIdentity.KEY_REMOVED),
            UsageQueries.filterAndSort(rows, "", SortOrder.HIGHEST_FIRST).map { it.app.identity.key },
        )
        assertEquals(
            listOf(AppIdentity.KEY_REMOVED, "pkg:com.example.alpha", "pkg:com.example.beta"),
            UsageQueries.filterAndSort(rows, "", SortOrder.LOWEST_FIRST).map { it.app.identity.key },
        )
        assertEquals(
            listOf("Alpha", "Beta", "Removed apps"),
            UsageQueries.filterAndSort(rows, "", SortOrder.NAME_A_Z, Locale.ENGLISH).map { it.app.identity.label },
        )
        assertEquals(listOf("Beta"), UsageQueries.filterAndSort(rows, "  bEt ", SortOrder.HIGHEST_FIRST).map { it.app.identity.label })
        assertEquals(listOf("Alpha"), UsageQueries.filterAndSort(rows, "example.alpha", SortOrder.HIGHEST_FIRST).map { it.app.identity.label })
        assertTrue(UsageQueries.filterAndSort(rows, "zzz", SortOrder.HIGHEST_FIRST).isEmpty())
    }

    @Test
    fun summaryKeepsRecordsWithoutAppStateOutOfTheForegroundBackgroundSplit() {
        val ds = dataset()
        val rows = UsageQueries.rows(ds, week, NetworkFilter.ALL, false)
        val summary = UsageQueries.summary(ds, rows, NetworkFilter.ALL)
        assertEquals(3_050L, summary.total)
        assertEquals(2_950L, summary.downloaded)
        assertEquals(100L, summary.uploaded)
        assertEquals(1_000L, summary.mobile)
        assertEquals(2_050L, summary.wifi)
        assertEquals(650L, summary.foreground)
        assertEquals(2_100L, summary.background)
        assertEquals(300L, summary.bytesWithoutState) // removed apps
        assertTrue(summary.splitAvailable)
    }

    @Test
    fun splitAvailabilityExplainsWhyItIsMissing() {
        val ds = dataset()
        val rows = UsageQueries.rows(ds, week, NetworkFilter.ALL, false).associateBy { it.app.identity.key }
        assertEquals(SplitAvailability.AVAILABLE, UsageQueries.stateSplit(ds, rows.getValue("pkg:com.example.alpha")).availability)
        assertEquals(SplitAvailability.NOT_RECORDED_FOR_RECORD, UsageQueries.stateSplit(ds, rows.getValue(AppIdentity.KEY_REMOVED)).availability)

        val noFg = dataset(foregroundSeen = false)
        val row = UsageQueries.rows(noFg, week, NetworkFilter.ALL, false).first { it.app.identity.key == "pkg:com.example.beta" }
        assertEquals(SplitAvailability.NOT_REPORTED_BY_DEVICE, UsageQueries.stateSplit(noFg, row).availability)
    }

    @Test
    fun dailySeriesMarksDaysBeforeHistoryAsUnavailableNotZero() {
        val ds = dataset()
        val points = UsageQueries.daily(ds, week, NetworkFilter.ALL)
        assertEquals(7, points.size)
        assertEquals(DayStatus.UNAVAILABLE, points.first { it.day == today - 4 }.status)
        assertEquals(DayStatus.PARTIAL, points.first { it.day == today - 3 }.status)
        assertEquals(DayStatus.COMPLETE, points.first { it.day == today - 2 }.status)
        assertEquals(750L, points.first { it.day == today - 1 }.counters.total(NetworkFilter.ALL))
        assertEquals(points.sumOf { it.counters.total(NetworkFilter.ALL) }, 3_050L)
    }

    @Test
    fun longPeriodsAreGroupedIntoWeeksWithoutLosingBytes() {
        val ds = dataset()
        val range = DayRange(today - 99, today)
        val points = UsageQueries.daily(ds, range, NetworkFilter.ALL)
        assertEquals(BinSize.WEEK, UsageQueries.binSizeFor(points.size))
        val bins = UsageQueries.bin(points)
        assertEquals(3_050L, bins.sumOf { it.counters.total(NetworkFilter.ALL) })
        assertEquals(DayStatus.UNAVAILABLE, bins.first().status)
        assertEquals(today, bins.last().endDay)
    }

    @Test
    fun stateOnlyDailyTotalsMatchTheForegroundBackgroundSplit() {
        val ds = dataset()
        val rows = UsageQueries.rows(ds, week, NetworkFilter.ALL, includeIdle = false)
        val summary = UsageQueries.summary(ds, rows, NetworkFilter.ALL)
        val all = UsageQueries.daily(ds, week, NetworkFilter.ALL)
        val stateOnly = UsageQueries.daily(ds, week, NetworkFilter.ALL, withStateOnly = true)

        // Removed apps (300 B, stored without a state) count in totals but not in the split.
        assertEquals(summary.background + 300, all.sumOf { it.counters.background(NetworkFilter.ALL) })
        assertEquals(summary.background, stateOnly.sumOf { it.counters.background(NetworkFilter.ALL) })
        assertEquals(summary.foreground, stateOnly.sumOf { it.counters.foreground(NetworkFilter.ALL) })
        assertEquals(300L, summary.bytesWithoutState)
    }
}
