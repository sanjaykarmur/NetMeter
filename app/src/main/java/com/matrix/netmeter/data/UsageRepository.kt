package com.matrix.netmeter.data

import android.content.Context
import android.util.Log
import com.matrix.netmeter.data.access.UsageAccess
import com.matrix.netmeter.data.apps.AppIconLoader
import com.matrix.netmeter.data.apps.AppResolver
import com.matrix.netmeter.data.archive.ArchiveStats
import com.matrix.netmeter.data.archive.HistoryArchive
import com.matrix.netmeter.data.dataset.ArchiveSnapshot
import com.matrix.netmeter.data.dataset.DatasetBuilder
import com.matrix.netmeter.data.dataset.UsageDataset
import com.matrix.netmeter.data.stats.AndroidNetworkStatsGateway
import com.matrix.netmeter.data.stats.LiveHistory
import com.matrix.netmeter.data.stats.LiveHistoryCollector
import com.matrix.netmeter.data.stats.NetworkStatsGateway
import com.matrix.netmeter.data.stats.NetworkReadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.ZoneId

sealed interface LoadState {
    data object Idle : LoadState

    /** Reading Android's history. [previous] is still shown while a refresh runs. */
    data class Loading(val progress: Float, val previous: UsageDataset?) : LoadState

    data class Ready(val dataset: UsageDataset, val notices: List<LoadNotice>) : LoadState

    /** Usage Access is missing; [revoked] when NetMeter had access earlier in this session. */
    data class NoAccess(val revoked: Boolean) : LoadState

    data class Failed(val message: String, val previous: UsageDataset?) : LoadState
}

/** Things the user should know about the last read, shown as banners. */
sealed interface LoadNotice {
    data class NetworkUnreadable(val network: com.matrix.netmeter.core.NetworkKind, val reason: String) : LoadNotice
    data class NetworkIncomplete(val network: com.matrix.netmeter.core.NetworkKind, val failed: Int, val total: Int) : LoadNotice
    data class ArchiveUnavailable(val reason: String) : LoadNotice
}

/**
 * Owns the single in-memory [UsageDataset]. Every screen reads from [state]; reads from Android
 * run on background dispatchers, one at a time.
 */
class UsageRepository(
    private val context: Context,
    private val archive: HistoryArchive,
    private val preferences: Preferences,
    private val iconLoader: AppIconLoader,
    private val scope: CoroutineScope,
    /** Where live history comes from; replaced only by tests. */
    private val gatewayFactory: (Context) -> NetworkStatsGateway = ::AndroidNetworkStatsGateway,
) {
    private val _state = MutableStateFlow<LoadState>(LoadState.Idle)
    val state: StateFlow<LoadState> = _state.asStateFlow()

    private val _archiveStats = MutableStateFlow<ArchiveStats?>(null)
    val archiveStats: StateFlow<ArchiveStats?> = _archiveStats.asStateFlow()

    private val loadLock = Mutex()
    private var refreshJob: Job? = null
    private var hadAccess = false

    val lastDataset: UsageDataset?
        get() = when (val s = _state.value) {
            is LoadState.Ready -> s.dataset
            is LoadState.Loading -> s.previous
            is LoadState.Failed -> s.previous
            else -> null
        }

    /** Starts a refresh unless one is running. Safe to call from any thread. */
    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = scope.launch { load() }
    }

    /** Refreshes only if the data is older than [maxAgeMillis] or from another calendar day. */
    fun refreshIfStale(maxAgeMillis: Long = STALE_AFTER_MILLIS) {
        val dataset = lastDataset
        val now = System.currentTimeMillis()
        val stale = dataset == null ||
            now - dataset.generatedAt > maxAgeMillis ||
            dataset.zoneId != ZoneId.systemDefault().id ||
            com.matrix.netmeter.core.DayMath(ZoneId.systemDefault()).epochDayOf(now) != dataset.today
        if (stale || _state.value is LoadState.NoAccess || _state.value is LoadState.Failed) refresh()
    }

    private suspend fun load() = loadLock.withLock {
        if (!UsageAccess.isGranted(context)) {
            _state.value = LoadState.NoAccess(revoked = hadAccess)
            return@withLock
        }
        hadAccess = true
        val previous = lastDataset
        _state.value = LoadState.Loading(0f, previous)
        try {
            val live = readLive { progress ->
                _state.update { current -> if (current is LoadState.Loading) current.copy(progress = progress) else current }
            }
            val notices = ArrayList<LoadNotice>()
            for ((network, status) in live.status) {
                when (status) {
                    is NetworkReadStatus.Failed -> notices += LoadNotice.NetworkUnreadable(network, status.reason)
                    is NetworkReadStatus.Incomplete -> notices += LoadNotice.NetworkIncomplete(network, status.failedQueries, status.totalQueries)
                    NetworkReadStatus.Complete -> Unit
                }
            }
            val snapshot = try {
                archive.load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notices += LoadNotice.ArchiveUnavailable(e.message ?: e.javaClass.simpleName)
                ArchiveSnapshot.EMPTY
            }
            val resolver = AppResolver(context, snapshot.identities)
            val dataset = withContext(Dispatchers.Default) {
                DatasetBuilder.build(
                    live = live,
                    archive = snapshot,
                    identityForUid = resolver::resolveUid,
                    identityForArchivedKey = resolver::resolveArchivedKey,
                    idleInstalledApps = resolver.installedNetworkApps(),
                    uidLabel = resolver::osUidLabel,
                    now = live.collectedAt,
                    zone = live.zone,
                )
            }
            _state.value = LoadState.Ready(dataset, notices)
            saveToArchive(live, resolver)
        } catch (e: SecurityException) {
            Log.w(TAG, "Network history refused: usage access missing", e)
            _state.value = LoadState.NoAccess(revoked = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Reading network history failed", e)
            _state.value = LoadState.Failed(e.message ?: e.javaClass.simpleName, previous)
        }
    }

    /** Used by the daily background job: read Android's history and save settled days. */
    suspend fun archiveInBackground(): Int = loadLock.withLock {
        if (!preferences.archiveEnabled || !UsageAccess.isGranted(context)) return@withLock 0
        val live = readLive {}
        val identities = AppResolver(context, archive.load().identities)
        saveToArchive(live, identities)
    }

    suspend fun clearArchive() {
        loadLock.withLock {
            withContext(Dispatchers.IO) {
                archive.clear()
                iconLoader.deleteSavedIcons()
            }
            _archiveStats.value = archive.stats()
        }
        refresh()
    }

    suspend fun updateArchiveStats() {
        _archiveStats.value = runCatching { archive.stats() }.getOrNull()
    }

    private suspend fun readLive(onProgress: (Float) -> Unit): LiveHistory {
        val gateway = withContext(Dispatchers.IO) { gatewayFactory(context) }
        var lastReported = -1f
        return LiveHistoryCollector(gateway, Dispatchers.IO).collect { progress ->
            if (progress - lastReported >= 0.02f || progress >= 1f) {
                lastReported = progress
                onProgress(progress)
            }
        }
    }

    private suspend fun saveToArchive(live: LiveHistory, resolver: AppResolver): Int {
        if (!preferences.archiveEnabled) return 0
        return try {
            val saved = withContext(Dispatchers.IO) {
                archive.saveSettledDays(live, System.currentTimeMillis(), resolver::resolveUid) { identities ->
                    iconLoader.saveIcons(identities)
                }
            }
            _archiveStats.value = archive.stats()
            saved
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            0 // The live data is unaffected; saving is retried on the next read.
        }
    }

    companion object {
        const val STALE_AFTER_MILLIS = 5 * 60 * 1000L
        private const val TAG = "NetMeter"
    }
}
