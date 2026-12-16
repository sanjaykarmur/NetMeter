package com.matrix.netmeter.data

import com.matrix.netmeter.core.AppState
import com.matrix.netmeter.core.Counter
import com.matrix.netmeter.core.NetworkKind
import com.matrix.netmeter.data.apps.AppIdentity
import com.matrix.netmeter.data.apps.AppKind
import com.matrix.netmeter.data.apps.InstallStatus
import com.matrix.netmeter.data.dataset.ArchivedIdentity
import com.matrix.netmeter.data.stats.LiveHistory
import com.matrix.netmeter.data.stats.NetworkReadStatus
import java.time.LocalDate
import java.time.ZoneId

object Fixtures {
    val zone: ZoneId = ZoneId.of("UTC")
    const val HOUR = 3_600_000L
    const val DAY_MS = 24 * HOUR

    fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay().toInt()
    fun startOf(epochDay: Int) = epochDay.toLong() * DAY_MS // UTC

    fun counters(vararg entries: Pair<Triple<NetworkKind, AppState, Int>, Long>): LongArray {
        val array = LongArray(Counter.STRIDE)
        for ((k, v) in entries) array[Counter.index(k.first, k.second, k.third)] += v
        return array
    }

    fun rx(network: NetworkKind, state: AppState) = Triple(network, state, Counter.RX)
    fun tx(network: NetworkKind, state: AppState) = Triple(network, state, Counter.TX)

    fun live(
        perUid: Map<Int, Map<Int, LongArray>>,
        earliest: Long?,
        collectedAt: Long,
        status: Map<NetworkKind, NetworkReadStatus> = NetworkKind.entries.associateWith { NetworkReadStatus.Complete },
        foregroundSeen: Boolean = true,
    ) = LiveHistory(
        collectedAt = collectedAt,
        zone = zone,
        perUid = perUid,
        earliestRecordMillis = earliest,
        earliestRecordPerNetwork = emptyMap(),
        typicalBucketMillis = 2 * HOUR,
        status = status,
        foregroundStateSeen = foregroundSeen,
        skippedFutureBytes = 0,
    )

    /** A tiny stand-in for the PackageManager-backed resolver. */
    val installed = mapOf(10050 to "com.example.alpha", 10051 to "com.example.beta")

    fun identityForUid(uid: Int): AppIdentity = when {
        uid == -4 -> AppIdentity(AppIdentity.KEY_REMOVED, AppKind.REMOVED_APPS, InstallStatus.NOT_APPLICABLE, "Removed apps", emptyList(), false, null, uid)
        uid == -5 -> AppIdentity(AppIdentity.KEY_TETHERING, AppKind.TETHERING, InstallStatus.NOT_APPLICABLE, "Hotspot & tethering", emptyList(), false, null, uid)
        uid in 0..9999 -> AppIdentity(AppIdentity.KEY_ANDROID_OS, AppKind.ANDROID_OS, InstallStatus.NOT_APPLICABLE, "Android OS", emptyList(), true, null, 1000)
        installed.containsKey(uid) -> {
            val pkg = installed.getValue(uid)
            AppIdentity(AppIdentity.packageKey(pkg), AppKind.APP, InstallStatus.INSTALLED, pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }, listOf(pkg), false, pkg, uid)
        }
        else -> AppIdentity(AppIdentity.uidKey(uid), AppKind.UNKNOWN_UID, InstallStatus.NOT_APPLICABLE, "UID $uid", emptyList(), false, null, uid)
    }

    fun identityForArchivedKey(key: String, archived: ArchivedIdentity?): AppIdentity {
        val installedPkg = installed.values.firstOrNull { AppIdentity.packageKey(it) == key }
        if (installedPkg != null) return identityForUid(installed.entries.first { it.value == installedPkg }.key)
        return when (key) {
            AppIdentity.KEY_REMOVED -> identityForUid(-4)
            AppIdentity.KEY_ANDROID_OS -> identityForUid(1000)
            AppIdentity.KEY_TETHERING -> identityForUid(-5)
            else -> AppIdentity(
                key = key,
                kind = AppKind.APP,
                status = InstallStatus.UNINSTALLED_RECORDED,
                label = archived?.label ?: key,
                packages = archived?.packages ?: emptyList(),
                isSystem = false,
                iconPackage = null,
                uid = archived?.lastUid,
            )
        }
    }
}
