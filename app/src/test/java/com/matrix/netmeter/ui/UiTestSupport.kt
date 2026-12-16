package com.matrix.netmeter.ui

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import com.matrix.netmeter.AppGraph
import com.matrix.netmeter.NetMeterApp
import com.matrix.netmeter.core.AppState
import com.matrix.netmeter.core.NetworkKind
import com.matrix.netmeter.data.stats.NetworkStatsGateway
import com.matrix.netmeter.data.stats.RawBucket
import org.robolectric.Shadows.shadowOf

/**
 * Test-only stand-in for Android's NetworkStatsManager: a fixed set of 2-hour buckets per UID,
 * generated from a seeded formula so every run sees the same history. Nothing here ships in
 * the app.
 */
class FakeHistoryGateway(private val historyDays: Int = 40) : NetworkStatsGateway {

    private class Source(val uid: Int, val network: NetworkKind, val state: AppState, val rxPerBucket: Long, val txRatio: Double)

    private val sources = listOf(
        Source(UID_VIDEO, NetworkKind.WIFI, AppState.FOREGROUND, 42_000_000, 0.03),
        Source(UID_VIDEO, NetworkKind.MOBILE, AppState.FOREGROUND, 6_000_000, 0.03),
        Source(UID_VIDEO, NetworkKind.WIFI, AppState.BACKGROUND, 2_000_000, 0.05),
        Source(UID_CHAT, NetworkKind.WIFI, AppState.FOREGROUND, 3_000_000, 0.35),
        Source(UID_CHAT, NetworkKind.MOBILE, AppState.BACKGROUND, 1_200_000, 0.40),
        Source(UID_MAPS, NetworkKind.MOBILE, AppState.FOREGROUND, 4_500_000, 0.10),
        Source(UID_SHARED, NetworkKind.WIFI, AppState.BACKGROUND, 900_000, 0.20),
        Source(1000, NetworkKind.WIFI, AppState.BACKGROUND, 1_500_000, 0.15),
        Source(1000, NetworkKind.MOBILE, AppState.BACKGROUND, 400_000, 0.15),
        Source(-4, NetworkKind.WIFI, AppState.BACKGROUND, 2_500_000, 0.08),
        Source(-5, NetworkKind.MOBILE, AppState.BACKGROUND, 3_000_000, 0.12),
        Source(UID_UNKNOWN, NetworkKind.WIFI, AppState.BACKGROUND, 300_000, 0.50),
    )

    private val bucket = 2 * 3_600_000L

    override fun uidStatesWithTraffic(network: NetworkKind, start: Long, end: Long): Map<Int, Set<AppState>> {
        if (accessRevoked) throw SecurityException("Usage access revoked")
        return sources.filter { it.network == network }.groupBy { it.uid }.mapValues { (_, list) -> list.map { it.state }.toSet() }
    }

    override fun history(network: NetworkKind, uid: Int, state: AppState, start: Long, end: Long): List<RawBucket> {
        if (accessRevoked) throw SecurityException("Usage access revoked")
        val source = sources.firstOrNull { it.uid == uid && it.network == network && it.state == state } ?: return emptyList()
        val now = System.currentTimeMillis()
        val first = (now - historyDays * 86_400_000L) / bucket * bucket
        val result = ArrayList<RawBucket>()
        var t = first
        var i = 0
        while (t <= now) {
            // Deterministic variation: quiet nights, busier evenings, some idle buckets.
            val hour = ((t / 3_600_000L) % 24).toInt()
            val weight = when (hour) { in 0..5 -> 0.1; in 18..22 -> 1.6; else -> 0.8 }
            val wobble = ((i * 7919 + uid * 31) % 17) / 10.0
            val rx = if ((i + uid) % 5 == 0) 0L else (source.rxPerBucket * weight * wobble).toLong()
            if (rx > 0) result += RawBucket(t, t + bucket, rx, (rx * source.txRatio).toLong())
            t += bucket
            i++
        }
        return result
    }

    companion object {
        /** Makes every query fail as Android does once Usage Access is turned off. */
        @Volatile
        var accessRevoked = false

        const val UID_VIDEO = 10_050
        const val UID_CHAT = 10_051
        const val UID_MAPS = 10_052
        const val UID_SHARED = 10_060
        const val UID_UNKNOWN = 10_099
    }
}

/** Application used by Robolectric UI tests: real graph, fake history source, no WorkManager. */
class UiTestApp : NetMeterApp() {
    override fun createGraph(): AppGraph {
        installFakePackages(this)
        return AppGraph(this) { FakeHistoryGateway() }
    }

    override fun scheduleBackgroundWork() = Unit
}

private fun installFakePackages(context: Context) {
    val pm = shadowOf(context.packageManager)
    fun install(pkg: String, label: String, uid: Int, sharedUserId: String? = null) {
        val app = ApplicationInfo().apply {
            packageName = pkg
            this.uid = uid
            nonLocalizedLabel = label
            enabled = true
        }
        val info = PackageInfo().apply {
            packageName = pkg
            applicationInfo = app
            requestedPermissions = arrayOf(Manifest.permission.INTERNET)
            @Suppress("DEPRECATION")
            this.sharedUserId = sharedUserId
        }
        pm.installPackage(info)
    }
    install("com.example.streamly", "Streamly", FakeHistoryGateway.UID_VIDEO)
    install("com.example.chatter", "Chatter", FakeHistoryGateway.UID_CHAT)
    install("com.example.waypoint", "Waypoint Maps", FakeHistoryGateway.UID_MAPS)
    install("com.example.suite.mail", "Suite Mail", FakeHistoryGateway.UID_SHARED, "com.example.suite")
    install("com.example.suite.calendar", "Suite Calendar", FakeHistoryGateway.UID_SHARED, "com.example.suite")
    install("com.example.notes", "Quiet Notes", 10_070)
    pm.setPackagesForUid(FakeHistoryGateway.UID_VIDEO, "com.example.streamly")
    pm.setPackagesForUid(FakeHistoryGateway.UID_CHAT, "com.example.chatter")
    pm.setPackagesForUid(FakeHistoryGateway.UID_MAPS, "com.example.waypoint")
    pm.setPackagesForUid(FakeHistoryGateway.UID_SHARED, "com.example.suite.mail", "com.example.suite.calendar")
    pm.setPackagesForUid(10_070, "com.example.notes")
}
