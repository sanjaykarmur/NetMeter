package com.matrix.netmeter.data.archive

import com.matrix.netmeter.core.AppState
import com.matrix.netmeter.core.NetworkKind
import com.matrix.netmeter.data.apps.AppIdentity
import com.matrix.netmeter.data.dataset.ArchiveSnapshot
import com.matrix.netmeter.data.dataset.ArchivedDay
import com.matrix.netmeter.data.dataset.ArchivedIdentity
import com.matrix.netmeter.data.dataset.ArchivedRow
import com.matrix.netmeter.data.stats.LiveHistory

/** NetMeter's private, on-device copy of settled days of Android's history. */
class HistoryArchive(private val dao: ArchiveDao) {

    suspend fun load(): ArchiveSnapshot {
        val days = dao.days().mapNotNull { entity ->
            val network = NetworkKind.entries.getOrNull(entity.network) ?: return@mapNotNull null
            ArchivedDay(entity.epochDay, network, entity.partial)
        }
        val rows = dao.usage().mapNotNull { entity ->
            val network = NetworkKind.entries.getOrNull(entity.network) ?: return@mapNotNull null
            val state = AppState.entries.getOrNull(entity.state) ?: return@mapNotNull null
            ArchivedRow(entity.epochDay, network, entity.appKey, state, entity.rxBytes, entity.txBytes)
        }
        val identities = dao.identities().associate { it.appKey to it.toModel() }
        return ArchiveSnapshot(days, rows, identities)
    }

    suspend fun stats(): ArchiveStats = dao.stats()

    /**
     * Saves every settled day that is not saved yet.
     * @return the number of day/network entries written.
     */
    suspend fun saveSettledDays(
        live: LiveHistory,
        now: Long,
        identityForUid: (Int) -> AppIdentity,
        onIdentitiesSaved: suspend (List<AppIdentity>) -> Unit = {},
    ): Int {
        val already = dao.days().groupBy(
            { NetworkKind.entries.getOrNull(it.network) },
            { it.epochDay },
        ).filterKeys { it != null }.mapKeys { it.key!! }.mapValues { it.value.toSet() }
        val plan = ArchivePlanner.plan(live, already, now)
        if (plan.isEmpty()) return 0

        val rows = ArchivePlanner.rows(live, plan, identityForUid)
        val rowsByDay = rows.groupBy { it.epochDay to it.network }
        var saved = 0
        for (day in plan) {
            val entities = rowsByDay[day.epochDay to day.network].orEmpty().map {
                ArchivedUsageEntity(it.epochDay, it.network.ordinal, it.appKey, it.state.ordinal, it.rxBytes, it.txBytes)
            }
            val ok = dao.saveDay(
                ArchivedDayEntity(day.epochDay, day.network.ordinal, day.partial, now, live.zone.id),
                entities,
            )
            if (ok) saved++
        }

        // Remember who each saved key belonged to, so it can be named after an uninstall.
        val keys = rows.mapTo(LinkedHashSet()) { it.appKey }
        val identities = HashMap<String, AppIdentity>()
        for (uid in live.perUid.keys) {
            val identity = identityForUid(uid)
            if (identity.key in keys) identities.putIfAbsent(identity.key, identity)
        }
        val existing = dao.identities(identities.keys.toList()).associateBy { it.appKey }
        dao.upsertIdentities(
            identities.values.map { identity ->
                AppIdentityEntity(
                    appKey = identity.key,
                    kind = identity.kind.name,
                    label = identity.label,
                    packages = identity.packages.joinToString("\n"),
                    isSystem = identity.isSystem,
                    lastUid = identity.uid ?: -1,
                    firstSeen = existing[identity.key]?.firstSeen ?: now,
                    lastSeen = now,
                )
            },
        )
        onIdentitiesSaved(identities.values.toList())
        return saved
    }

    suspend fun clear() = dao.clearAll()

    private fun AppIdentityEntity.toModel() = ArchivedIdentity(
        appKey = appKey,
        kindName = kind,
        label = label,
        packages = packages.split('\n').filter { it.isNotBlank() },
        isSystem = isSystem,
        lastUid = lastUid,
        lastSeenMillis = lastSeen,
    )
}
