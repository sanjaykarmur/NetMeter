package com.matrix.netmeter.data.dataset

import com.matrix.netmeter.core.AppState
import com.matrix.netmeter.core.Counter
import com.matrix.netmeter.core.DayMath
import com.matrix.netmeter.core.NetworkKind
import com.matrix.netmeter.data.apps.AppIdentity
import com.matrix.netmeter.data.stats.LiveHistory
import java.time.ZoneId

/**
 * Merges Android's live history and NetMeter's saved archive into one [UsageDataset].
 *
 * Source rule: for every (day, network) the archive is used if that day was saved, otherwise
 * Android's live history is used. A day/network is therefore counted from exactly one source.
 * The archive is preferred because it was captured while apps were still installed: once an app
 * is uninstalled Android folds its history into "Removed apps", but the saved copy still knows
 * which app it was.
 */
object DatasetBuilder {

    fun build(
        live: LiveHistory?,
        archive: ArchiveSnapshot,
        identityForUid: (Int) -> AppIdentity,
        identityForArchivedKey: (String, ArchivedIdentity?) -> AppIdentity,
        /** Installed apps with no records at all, listed only when the user asks for them. */
        idleInstalledApps: List<AppIdentity> = emptyList(),
        uidLabel: (Int) -> String = { it.toString() },
        now: Long,
        zone: ZoneId,
    ): UsageDataset {
        val dayMath = DayMath(zone)
        val today = dayMath.epochDayOf(now)

        val archivedSets = HashMap<NetworkKind, MutableSet<Int>>()
        val archivedPartial = HashMap<NetworkKind, MutableSet<Int>>()
        for (day in archive.days) {
            archivedSets.getOrPut(day.network) { HashSet() }.add(day.epochDay)
            if (day.partial) archivedPartial.getOrPut(day.network) { HashSet() }.add(day.epochDay)
        }

        val accumulators = LinkedHashMap<String, HashMap<Int, LongArray>>()
        val identities = HashMap<String, AppIdentity>()
        val uidsByKey = HashMap<String, MutableSet<Int>>()

        // 1. Live history, for every day/network that is not served by the archive.
        if (live != null) {
            for ((uid, days) in live.perUid) {
                val identity = identityForUid(uid)
                val key = identity.key
                identities.putIfAbsent(key, identity)
                uidsByKey.getOrPut(key) { HashSet() }.add(uid)
                val target = accumulators.getOrPut(key) { HashMap() }
                for ((day, counters) in days) {
                    if (day > today) continue
                    for (network in NetworkKind.entries) {
                        if (!live.isUsable(network)) continue
                        if (archivedSets[network]?.contains(day) == true) continue
                        val base = network.ordinal * 6
                        var any = false
                        for (i in base until base + 6) if (counters[i] != 0L) { any = true; break }
                        if (!any) continue
                        val into = target.getOrPut(day) { LongArray(Counter.STRIDE) }
                        for (i in base until base + 6) into[i] += counters[i]
                    }
                }
            }
        }

        // 2. Archived rows (only those whose day/network is recorded as archived).
        val archivedIdentityCache = HashMap<String, AppIdentity>()
        for (row in archive.rows) {
            if (archivedSets[row.network]?.contains(row.epochDay) != true) continue
            if (row.epochDay > today) continue
            val identity = archivedIdentityCache.getOrPut(row.appKey) {
                identityForArchivedKey(row.appKey, archive.identities[row.appKey])
            }
            val key = identity.key
            identities.putIfAbsent(key, identity)
            val target = accumulators.getOrPut(key) { HashMap() }
            val into = target.getOrPut(row.epochDay) { LongArray(Counter.STRIDE) }
            into[Counter.index(row.network, row.state, Counter.RX)] += row.rxBytes
            into[Counter.index(row.network, row.state, Counter.TX)] += row.txBytes
            identity.uid?.let { uidsByKey.getOrPut(key) { HashSet() }.add(it) }
        }

        val apps = ArrayList<AppUsage>(accumulators.size + idleInstalledApps.size)
        for ((key, days) in accumulators) {
            val nonEmpty = days.filterValues { counters -> counters.any { it != 0L } }
            if (nonEmpty.isEmpty()) continue
            val sortedDays = nonEmpty.keys.sorted().toIntArray()
            val values = LongArray(sortedDays.size * Counter.STRIDE)
            sortedDays.forEachIndexed { index, day ->
                nonEmpty.getValue(day).copyInto(values, index * Counter.STRIDE)
            }
            val uids = uidsByKey[key]?.sorted()?.toIntArray() ?: IntArray(0)
            val identity = identities.getValue(key)
            apps += AppUsage(
                identity = identity,
                series = DaySeries(sortedDays, values),
                uids = uids,
                uidLabels = if (key == AppIdentity.KEY_ANDROID_OS) uids.associateWith(uidLabel) else emptyMap(),
            )
        }
        val presentKeys = apps.mapTo(HashSet()) { it.identity.key }
        for (idle in idleInstalledApps) {
            if (presentKeys.add(idle.key)) {
                apps += AppUsage(idle, DaySeries.EMPTY, idle.uid?.let { intArrayOf(it) } ?: IntArray(0))
            }
        }

        val liveStartMillis = live?.earliestRecordMillis
        val coverage = Coverage(
            today = today,
            liveStartDay = liveStartMillis?.let(dayMath::epochDayOf),
            liveStartMillis = liveStartMillis,
            liveStatus = live?.status ?: emptyMap(),
            archivedDays = archivedSets.mapValues { (_, set) -> set.sorted().toIntArray() },
            archivedPartialDays = archivedPartial,
        )

        val archiveHasForeground = archive.rows.any { it.state == AppState.FOREGROUND && (it.rxBytes + it.txBytes) > 0 }
        return UsageDataset(
            apps = apps,
            coverage = coverage,
            generatedAt = now,
            zoneId = zone.id,
            today = today,
            foregroundStateReported = (live?.foregroundStateSeen ?: false) || archiveHasForeground,
            typicalBucketMillis = live?.typicalBucketMillis,
        )
    }
}
