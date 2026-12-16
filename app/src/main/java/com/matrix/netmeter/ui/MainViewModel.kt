package com.matrix.netmeter.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.netmeter.NetMeterApp
import com.matrix.netmeter.core.NetworkFilter
import com.matrix.netmeter.data.LoadState
import com.matrix.netmeter.data.access.UsageAccess
import com.matrix.netmeter.data.archive.ArchiveStats
import com.matrix.netmeter.data.archive.ArchiveWorker
import com.matrix.netmeter.data.dataset.SortOrder
import com.matrix.netmeter.data.dataset.UsageDataset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val graph = (application as NetMeterApp).graph
    private val repository = graph.repository
    private val preferences = graph.preferences
    val iconLoader = graph.iconLoader

    val loadState: StateFlow<LoadState> = repository.state
    val archiveStats: StateFlow<ArchiveStats?> = repository.archiveStats

    private val _accessGranted = MutableStateFlow(UsageAccess.isGranted(application))
    val accessGranted: StateFlow<Boolean> = _accessGranted.asStateFlow()

    /** True once the user pressed "I've turned it on" and access was still off. */
    private val _accessStillOff = MutableStateFlow(false)
    val accessStillOff: StateFlow<Boolean> = _accessStillOff.asStateFlow()

    private val _range = MutableStateFlow(RangeSelection(RangePreset.LAST_30_DAYS))
    val range: StateFlow<RangeSelection> = _range.asStateFlow()

    private val _selectedTab = MutableStateFlow(NetworkFilter.ALL)
    val selectedTab: StateFlow<NetworkFilter> = _selectedTab.asStateFlow()

    private val _queries = MutableStateFlow(NetworkFilter.entries.associateWith { "" })
    val queries: StateFlow<Map<NetworkFilter, String>> = _queries.asStateFlow()

    private val _sorts = MutableStateFlow(NetworkFilter.entries.associateWith { preferences.sortOrder(it) })
    val sorts: StateFlow<Map<NetworkFilter, SortOrder>> = _sorts.asStateFlow()

    private val _includeIdle = MutableStateFlow(preferences.includeIdleApps)
    val includeIdle: StateFlow<Boolean> = _includeIdle.asStateFlow()

    private val _archiveEnabled = MutableStateFlow(preferences.archiveEnabled)
    val archiveEnabled: StateFlow<Boolean> = _archiveEnabled.asStateFlow()

    val dataset: StateFlow<UsageDataset?> = repository.state
        .map { state ->
            when (state) {
                is LoadState.Ready -> state.dataset
                is LoadState.Loading -> state.previous
                is LoadState.Failed -> state.previous
                else -> null
            }
        }
        .distinctUntilChanged { a, b -> a === b }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val tabBases: StateFlow<Map<NetworkFilter, TabBase>?> =
        combine(dataset, _range, _includeIdle) { dataset, range, idle ->
            dataset?.let { ds -> NetworkFilter.entries.associateWith { ScreenModels.tabBase(ds, range, it, idle) } }
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val tabs: StateFlow<Map<NetworkFilter, TabContent>?> =
        combine(tabBases, _queries, _sorts) { bases, queries, sorts ->
            bases?.mapValues { (filter, base) ->
                ScreenModels.tabContent(base, queries[filter].orEmpty(), sorts[filter] ?: SortOrder.HIGHEST_FIRST)
            }
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        if (_accessGranted.value) repository.refresh()
        viewModelScope.launch { repository.updateArchiveStats() }
    }

    /** Called whenever the app returns to the foreground (e.g. from the Settings screen). */
    fun onResume() {
        val granted = UsageAccess.isGranted(getApplication())
        _accessGranted.value = granted
        if (granted) {
            _accessStillOff.value = false
            repository.refreshIfStale()
        }
    }

    fun recheckAccess() {
        val granted = UsageAccess.isGranted(getApplication())
        _accessGranted.value = granted
        _accessStillOff.value = !granted
        if (granted) repository.refresh()
    }

    fun refresh() = repository.refresh()

    fun selectTab(filter: NetworkFilter) {
        _selectedTab.value = filter
    }

    fun setRange(selection: RangeSelection) {
        _range.value = selection
    }

    fun setQuery(filter: NetworkFilter, query: String) {
        _queries.update { it + (filter to query) }
    }

    fun setSort(filter: NetworkFilter, order: SortOrder) {
        preferences.setSortOrder(filter, order)
        _sorts.update { it + (filter to order) }
    }

    fun setIncludeIdle(include: Boolean) {
        preferences.includeIdleApps = include
        _includeIdle.value = include
    }

    fun setArchiveEnabled(enabled: Boolean) {
        preferences.archiveEnabled = enabled
        _archiveEnabled.value = enabled
        ArchiveWorker.schedule(getApplication(), enabled)
        if (enabled) repository.refresh()
    }

    fun clearArchive() {
        viewModelScope.launch { repository.clearArchive() }
    }
}
