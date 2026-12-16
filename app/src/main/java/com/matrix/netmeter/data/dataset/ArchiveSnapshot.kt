package com.matrix.netmeter.data.dataset

import com.matrix.netmeter.core.AppState
import com.matrix.netmeter.core.NetworkKind

/** A day/network NetMeter has saved. All its rows were captured together, from one live read. */
data class ArchivedDay(val epochDay: Int, val network: NetworkKind, val partial: Boolean)

/** Saved usage of one app on one day, network and state (already summed over the app's UIDs). */
data class ArchivedRow(
    val epochDay: Int,
    val network: NetworkKind,
    val appKey: String,
    val state: AppState,
    val rxBytes: Long,
    val txBytes: Long,
)

/** What NetMeter knew about an app when it saved its usage. */
data class ArchivedIdentity(
    val appKey: String,
    val kindName: String,
    val label: String,
    val packages: List<String>,
    val isSystem: Boolean,
    val lastUid: Int,
    val lastSeenMillis: Long,
)

class ArchiveSnapshot(
    val days: List<ArchivedDay>,
    val rows: List<ArchivedRow>,
    val identities: Map<String, ArchivedIdentity>,
) {
    companion object {
        val EMPTY = ArchiveSnapshot(emptyList(), emptyList(), emptyMap())
    }
}
