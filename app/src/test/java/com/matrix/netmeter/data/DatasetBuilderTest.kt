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
import com.matrix.netmeter.data.apps.AppSection
import com.matrix.netmeter.data.apps.InstallStatus
import com.matrix.netmeter.data.dataset.ArchiveSnapshot
import com.matrix.netmeter.data.dataset.ArchivedDay
import com.matrix.netmeter.data.dataset.ArchivedIdentity
import com.matrix.netmeter.data.dataset.ArchivedRow
import com.matrix.netmeter.data.dataset.DatasetBuilder
import com.matrix.netmeter.data.dataset.DayStatus
import com.matrix.netmeter.data.dataset.UsageDataset
import com.matrix.netmeter.data.stats.LiveHistory
import com.matrix.netmeter.data.stats.NetworkReadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DatasetBuilderTest {

    private val today = day(2026, 12, 16)
    private val now = startOf(today) + 15 * HOUR

    private fun build(live: LiveHistory?, archive: ArchiveSnapshot = ArchiveSnapshot.EMPTY): UsageDataset =
        DatasetBuilder.build(
            live = live,
            archive = archive,
            identityForUid = Fixtures::identityForUid,
            identityForArchivedKey = Fixtures::identityForArchivedKey,
            now = now,
            zone = Fixtures.zone,
        )

    private fun total(dataset: UsageDataset, key: String, range: DayRange, filter: NetworkFilter = NetworkFilter.ALL) =
        dataset.app(key)?.series?.sum(range)?.total(filter) ?: 0L

    @Test
    fun liveRecordsBecomePerAppDailySeries() {
        val live = Fixtures.live(
            perUid = mapOf(
                10050 to mapOf(
                    today - 2 to counters(rx(NetworkKind.MOBILE, AppState.FOREGROUND) to 100, tx(NetworkKind.WIFI, AppState.BACKGROUND) to 50),
                ),
                1000 to mapOf(today to counters(rx(NetworkKind.WIFI, AppState.BACKGROUND) to 9)),
                1013 to mapOf(today to counters(rx(NetworkKind.WIFI, AppState.BACKGROUND) to 1)),
            ),
            earliest = startOf(today - 2) + 6 * HOUR,
            collectedAt = now,
        )
        val dataset = build(live)
        val week = DayRange(today - 6, today)
        assertEquals(150L, total(dataset, "pkg:com.example.alpha", week))
        assertEquals(100L, total(dataset, "pkg:com.example.alpha", week, NetworkFilter.MOBILE))
        assertEquals(50L, total(dataset, "pkg:com.example.alpha", week, NetworkFilter.WIFI))
        // System UIDs are folded into one Android OS entry, each byte once.
        assertEquals(10L, total(dataset, AppIdentity.KEY_ANDROID_OS, week))
        assertEquals(listOf(1000, 1013), dataset.app(AppIdentity.KEY_ANDROID_OS)!!.uids.toList())
    }

    @Test
    fun archivedDayIsUsedInsteadOfLiveSoUninstalledAppsKeepTheirNameAndNothingIsCountedTwice() {
        // Day D: the app "gamma" was installed and NetMeter saved its usage. It has since been
        // uninstalled, so Android now reports the same bytes under UID_REMOVED (-4).
        val d = today - 5
        val live = Fixtures.live(
            perUid = mapOf(
                -4 to mapOf(d to counters(rx(NetworkKind.MOBILE, AppState.BACKGROUND) to 300)),
                // Wi-Fi of day D was not archived: live must be used for it.
                10050 to mapOf(d to counters(rx(NetworkKind.WIFI, AppState.FOREGROUND) to 70)),
            ),
            earliest = startOf(today - 30),
            collectedAt = now,
        )
        val archive = ArchiveSnapshot(
            days = listOf(ArchivedDay(d, NetworkKind.MOBILE, partial = false)),
            rows = listOf(ArchivedRow(d, NetworkKind.MOBILE, "pkg:com.example.gamma", AppState.FOREGROUND, 300, 0)),
            identities = mapOf(
                "pkg:com.example.gamma" to ArchivedIdentity("pkg:com.example.gamma", "APP", "Gamma", listOf("com.example.gamma"), false, 10060, startOf(d)),
            ),
        )
        val dataset = build(live, archive)
        val range = DayRange(d, d)

        assertEquals(300L, total(dataset, "pkg:com.example.gamma", range))
        assertEquals(0L, total(dataset, AppIdentity.KEY_REMOVED, range))
        assertEquals(70L, total(dataset, "pkg:com.example.alpha", range))
        val gamma = dataset.app("pkg:com.example.gamma")!!.identity
        assertEquals("Gamma", gamma.label)
        assertEquals(InstallStatus.UNINSTALLED_RECORDED, gamma.status)
        assertEquals(AppSection.UNINSTALLED, gamma.section)
        val everything = dataset.apps.sumOf { it.series.sum(range).total(NetworkFilter.ALL) }
        assertEquals(370L, everything)
    }

    @Test
    fun archivedRowsWithoutAnArchivedDayAreIgnored() {
        val archive = ArchiveSnapshot(
            days = emptyList(),
            rows = listOf(ArchivedRow(today - 3, NetworkKind.WIFI, "pkg:com.example.alpha", AppState.FOREGROUND, 5, 5)),
            identities = emptyMap(),
        )
        val dataset = build(null, archive)
        assertNull(dataset.app("pkg:com.example.alpha"))
    }

    @Test
    fun archiveAndLiveRecordsOfTheSameInstalledAppAreMerged() {
        val live = Fixtures.live(
            perUid = mapOf(10050 to mapOf(today - 1 to counters(rx(NetworkKind.WIFI, AppState.FOREGROUND) to 10))),
            earliest = startOf(today - 20),
            collectedAt = now,
        )
        val archive = ArchiveSnapshot(
            days = listOf(ArchivedDay(today - 200, NetworkKind.WIFI, partial = false)),
            rows = listOf(ArchivedRow(today - 200, NetworkKind.WIFI, "pkg:com.example.alpha", AppState.BACKGROUND, 1, 1)),
            identities = emptyMap(),
        )
        val dataset = build(live, archive)
        assertEquals(1, dataset.apps.count { it.identity.key == "pkg:com.example.alpha" })
        assertEquals(12L, total(dataset, "pkg:com.example.alpha", DayRange(today - 365, today)))
    }

    @Test
    fun coverageDistinguishesCompletePartialAndUnavailableDays() {
        val live = Fixtures.live(
            perUid = mapOf(10050 to mapOf(today - 10 to counters(rx(NetworkKind.WIFI, AppState.FOREGROUND) to 10))),
            earliest = startOf(today - 10) + 9 * HOUR,
            collectedAt = now,
            status = mapOf(NetworkKind.MOBILE to NetworkReadStatus.Complete, NetworkKind.WIFI to NetworkReadStatus.Incomplete(1, 9)),
        )
        val archive = ArchiveSnapshot(
            days = listOf(
                ArchivedDay(today - 40, NetworkKind.MOBILE, partial = true),
                ArchivedDay(today - 39, NetworkKind.MOBILE, partial = false),
            ),
            rows = emptyList(),
            identities = emptyMap(),
        )
        val coverage = build(live, archive).coverage
        assertEquals(DayStatus.UNAVAILABLE, coverage.status(NetworkKind.MOBILE, today - 11))
        assertEquals(DayStatus.PARTIAL, coverage.status(NetworkKind.MOBILE, today - 10))
        assertEquals(DayStatus.COMPLETE, coverage.status(NetworkKind.MOBILE, today - 9))
        assertEquals(DayStatus.PARTIAL, coverage.status(NetworkKind.WIFI, today - 9)) // incomplete read
        assertEquals(DayStatus.PARTIAL, coverage.status(NetworkKind.MOBILE, today - 40))
        assertEquals(DayStatus.COMPLETE, coverage.status(NetworkKind.MOBILE, today - 39))
        assertEquals(DayStatus.UNAVAILABLE, coverage.status(NetworkKind.WIFI, today - 39))
        assertEquals(DayStatus.PARTIAL, coverage.status(NetworkFilter.ALL, today - 39))
        assertEquals(DayStatus.UNAVAILABLE, coverage.status(NetworkKind.MOBILE, today + 1))
        assertEquals(today - 40, coverage.earliestDay(NetworkFilter.ALL))
        assertEquals(today - 10, coverage.earliestDay(NetworkFilter.WIFI))
    }

    @Test
    fun aFailedNetworkContributesNothingAndHasNoCoverage() {
        val live = Fixtures.live(
            perUid = mapOf(10050 to mapOf(today - 1 to counters(rx(NetworkKind.MOBILE, AppState.FOREGROUND) to 10, rx(NetworkKind.WIFI, AppState.FOREGROUND) to 5))),
            earliest = startOf(today - 10),
            collectedAt = now,
            status = mapOf(NetworkKind.MOBILE to NetworkReadStatus.Failed("x"), NetworkKind.WIFI to NetworkReadStatus.Complete),
        )
        val dataset = build(live)
        assertEquals(5L, total(dataset, "pkg:com.example.alpha", DayRange(today - 1, today)))
        assertEquals(DayStatus.UNAVAILABLE, dataset.coverage.status(NetworkKind.MOBILE, today - 1))
        assertNull(dataset.coverage.earliestDay(NetworkFilter.MOBILE))
    }

    @Test
    fun effectiveRangeNeverExtendsBeforeRecordsOrIntoTheFuture() {
        val live = Fixtures.live(
            perUid = mapOf(10050 to mapOf(today - 3 to counters(rx(NetworkKind.WIFI, AppState.FOREGROUND) to 10))),
            earliest = startOf(today - 3),
            collectedAt = now,
        )
        val dataset = build(live)
        assertEquals(DayRange(today - 3, today), dataset.effectiveRange(DayRange(today - 30, today + 5), NetworkFilter.ALL))
        assertNull(dataset.effectiveRange(DayRange(today - 30, today - 20), NetworkFilter.ALL))
    }
}
