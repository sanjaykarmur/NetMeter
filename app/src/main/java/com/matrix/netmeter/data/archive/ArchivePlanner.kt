package com.matrix.netmeter.data.archive

import com.matrix.netmeter.core.AppState
import com.matrix.netmeter.core.Counter
import com.matrix.netmeter.core.DayMath
import com.matrix.netmeter.core.NetworkKind
import com.matrix.netmeter.data.apps.AppIdentity
import com.matrix.netmeter.data.dataset.ArchivedDay
import com.matrix.netmeter.data.dataset.ArchivedRow
import com.matrix.netmeter.data.stats.LiveHistory
import com.matrix.netmeter.data.stats.NetworkReadStatus

/**
 * Decides which days of Android's live history can be frozen into NetMeter's on-device archive.
 *
 * A day is saved only when
 *  - the network was read completely (no failed queries), and
 *  - at least [SETTLE_MILLIS] have passed since the day ended. Android records traffic when it
 *    polls the kernel counters and can spread a late poll over the preceding interval, so the
 *    last hours of a day may still change shortly after midnight.
 *
 * Every saved day is a copy of genuine Android records; nothing is estimated. Days are saved once
 * and never rewritten, which is what preserves app identities after those apps are uninstalled.
 */
object ArchivePlanner {

    const val SETTLE_MILLIS = 24L * 60 * 60 * 1000

    fun plan(
        live: LiveHistory,
        alreadyArchived: Map<NetworkKind, Set<Int>>,
        now: Long,
    ): List<ArchivedDay> {
        val earliest = live.earliestRecordMillis ?: return emptyList()
        val dayMath = DayMath(live.zone)
        val firstDay = dayMath.epochDayOf(earliest)
        val firstDayPartial = earliest > dayMath.startOfDay(firstDay)
        val result = ArrayList<ArchivedDay>()
        for (network in NetworkKind.entries) {
            if (live.status[network] != NetworkReadStatus.Complete) continue
            val done = alreadyArchived[network].orEmpty()
            var day = firstDay
            while (dayMath.endOfDay(day) + SETTLE_MILLIS <= now) {
                if (day !in done) {
                    result += ArchivedDay(day, network, partial = day == firstDay && firstDayPartial)
                }
                day++
            }
        }
        return result
    }

    /** The rows to save for [days], summed per app key. */
    fun rows(
        live: LiveHistory,
        days: List<ArchivedDay>,
        identityForUid: (Int) -> AppIdentity,
    ): List<ArchivedRow> {
        if (days.isEmpty()) return emptyList()
        val wanted = days.groupBy({ it.epochDay }, { it.network })
        data class Key(val day: Int, val network: NetworkKind, val appKey: String, val state: AppState)
        val sums = LinkedHashMap<Key, LongArray>()
        for ((uid, perDay) in live.perUid) {
            var appKey: String? = null
            for ((day, counters) in perDay) {
                val networks = wanted[day] ?: continue
                for (network in networks) {
                    for (state in AppState.entries) {
                        val rx = counters[Counter.index(network, state, Counter.RX)]
                        val tx = counters[Counter.index(network, state, Counter.TX)]
                        if (rx == 0L && tx == 0L) continue
                        val key = appKey ?: identityForUid(uid).key.also { appKey = it }
                        val sum = sums.getOrPut(Key(day, network, key, state)) { LongArray(2) }
                        sum[0] += rx
                        sum[1] += tx
                    }
                }
            }
        }
        return sums.map { (key, sum) ->
            ArchivedRow(key.day, key.network, key.appKey, key.state, sum[0], sum[1])
        }
    }
}
