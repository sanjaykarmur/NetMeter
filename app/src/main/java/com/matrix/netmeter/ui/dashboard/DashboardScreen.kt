package com.matrix.netmeter.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.matrix.netmeter.R
import com.matrix.netmeter.core.NetworkFilter
import com.matrix.netmeter.core.NetworkKind
import com.matrix.netmeter.data.LoadNotice
import com.matrix.netmeter.data.LoadState
import com.matrix.netmeter.data.dataset.UsageDataset
import com.matrix.netmeter.data.dataset.UsageQueries
import com.matrix.netmeter.ui.MainViewModel
import com.matrix.netmeter.ui.TabContent
import com.matrix.netmeter.ui.charts.ChartSeries
import com.matrix.netmeter.ui.charts.UsageBarChart
import com.matrix.netmeter.ui.components.CardTitle
import com.matrix.netmeter.ui.components.EmptyState
import com.matrix.netmeter.ui.components.GlassCard
import com.matrix.netmeter.ui.components.GlassIconButton
import com.matrix.netmeter.ui.components.GlassSegmentedTabs
import com.matrix.netmeter.ui.components.NoticeCard
import com.matrix.netmeter.ui.components.NoticeKind
import com.matrix.netmeter.ui.format.DayFormat
import com.matrix.netmeter.ui.theme.NetMeterTheme
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    onOpenApp: (String) -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val loadState by viewModel.loadState.collectAsStateWithLifecycle()
    val dataset by viewModel.dataset.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val range by viewModel.range.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val includeIdle by viewModel.includeIdle.collectAsStateWithLifecycle()

    val filters = NetworkFilter.entries
    val pagerState = rememberPagerState(initialPage = filters.indexOf(selectedTab)) { filters.size }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pagerState.currentPage) { viewModel.selectTab(filters[pagerState.currentPage]) }

    Column(Modifier.fillMaxSize()) {
        // Header
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.app_short_name), style = MaterialTheme.typography.headlineLarge, color = NetMeterTheme.colors.textPrimary)
                    Text(stringResource(R.string.tagline), style = MaterialTheme.typography.labelMedium, color = NetMeterTheme.colors.textSecondary)
                }
                GlassIconButton(Icons.Rounded.Refresh, stringResource(R.string.cd_refresh), viewModel::refresh)
                Spacer(Modifier.width(10.dp))
                GlassIconButton(Icons.Rounded.Insights, stringResource(R.string.cd_analytics), onOpenAnalytics)
                Spacer(Modifier.width(10.dp))
                GlassIconButton(Icons.Rounded.Tune, stringResource(R.string.cd_settings), onOpenSettings)
            }
            RangeBar(selection = range, dataset = dataset, onChange = viewModel::setRange)
            Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(
                    Icons.Rounded.History,
                    contentDescription = null,
                    tint = NetMeterTheme.colors.textSecondary,
                    modifier = Modifier.padding(end = 6.dp).height(16.dp),
                )
                HistoryLine(dataset?.coverage?.earliestDay(NetworkFilter.ALL))
            }
            GlassSegmentedTabs(
                titles = listOf(stringResource(R.string.tab_all), stringResource(R.string.tab_mobile), stringResource(R.string.tab_wifi)),
                selectedIndex = pagerState.currentPage,
                position = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                onSelect = { scope.launch { pagerState.animateScrollToPage(it) } },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            )
            val loading = loadState as? LoadState.Loading
            AnimatedVisibility(visible = loading != null && loading.previous != null) {
                LinearProgressIndicator(
                    progress = { loading?.progress ?: 0f },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(2.dp),
                    color = NetMeterTheme.colors.accent,
                    trackColor = NetMeterTheme.colors.gridline,
                )
            }
        }

        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f), beyondViewportPageCount = 1) { page ->
            val filter = filters[page]
            // Neighbouring pages stay composed for smooth swipes; keep keyboard/D-pad focus
            // (including initial focus) out of them, or focusing their search field would
            // scroll the pager to another tab.
            Box(
                Modifier
                    .fillMaxSize()
                    .focusProperties { onEnter = { if (page != pagerState.currentPage) cancelFocusChange() } }
                    .focusGroup(),
            ) {
            TabPage(
                filter = filter,
                content = tabs?.get(filter),
                dataset = dataset,
                loadState = loadState,
                includeIdle = includeIdle,
                onRefresh = viewModel::refresh,
                onQuery = { viewModel.setQuery(filter, it) },
                onSort = { viewModel.setSort(filter, it) },
                onIncludeIdle = viewModel::setIncludeIdle,
                onOpenApp = onOpenApp,
            )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun TabPage(
    filter: NetworkFilter,
    content: TabContent?,
    dataset: UsageDataset?,
    loadState: LoadState,
    includeIdle: Boolean,
    onRefresh: () -> Unit,
    onQuery: (String) -> Unit,
    onSort: (com.matrix.netmeter.data.dataset.SortOrder) -> Unit,
    onIncludeIdle: (Boolean) -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val c = NetMeterTheme.colors
    if (content == null || dataset == null) {
        FirstLoad(loadState, onRefresh)
        return
    }
    val base = content.base
    val color = networkColor(filter)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val series = chartSeries(filter)

    PullToRefreshBox(
        isRefreshing = loadState is LoadState.Loading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        val listState = rememberLazyListState()
        // Index of the search header below: notices, summary, chart, then search.
        val pinned by remember { derivedStateOf { listState.firstVisibleItemIndex >= 3 } }
        val backdropAlpha by animateFloatAsState(if (pinned) 1f else 0f, label = "searchBackdrop")
        val backdrop = lerp(c.backgroundTop, c.backgroundBottom, 0.3f)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navBottom + 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "notices") {
                Notices(loadState, base.requested, base.effective, base.earliestDay, base.hasGaps)
            }
            item(key = "summary") {
                val period = base.effective?.let { DayFormat.range(it.startDay, it.endDay) }
                    ?: DayFormat.range(base.requested.startDay, base.requested.endDay)
                SummaryCard(filter, base.summary, period)
            }
            item(key = "chart") {
                GlassCard(Modifier.fillMaxWidth()) {
                    CardTitle(stringResource(R.string.chart_daily_title))
                    Spacer(Modifier.height(6.dp))
                    UsageBarChart(bins = base.bins, binSize = base.binSize, series = series)
                }
            }
            stickyHeader(key = "search") {
                // Once pinned, rows scroll under the bar: give it an opaque backdrop so their
                // text never shows through the glass.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            // Span the list's side padding too, so the backdrop reaches the screen edges.
                            val extra = 16.dp.roundToPx()
                            val wide = constraints.copy(
                                minWidth = constraints.minWidth + 2 * extra,
                                maxWidth = constraints.maxWidth + 2 * extra,
                            )
                            val placeable = measurable.measure(wide)
                            layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
                        }
                        .drawBehind {
                            if (backdropAlpha > 0f) {
                                drawRect(
                                    Brush.verticalGradient(
                                        0f to backdrop.copy(alpha = 0f),
                                        0.12f to backdrop.copy(alpha = backdropAlpha),
                                        0.8f to backdrop.copy(alpha = backdropAlpha),
                                        1f to backdrop.copy(alpha = 0f),
                                    ),
                                )
                            }
                        },
                ) {
                SearchSortBar(
                    query = content.query,
                    onQuery = onQuery,
                    sort = content.sort,
                    onSort = onSort,
                    includeIdle = includeIdle,
                    onIncludeIdle = onIncludeIdle,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
                )
                }
            }
            if (content.sections.isEmpty()) {
                item(key = "empty") {
                    when {
                        content.query.isNotBlank() && base.rows.isNotEmpty() -> EmptyState(
                            Icons.Rounded.SearchOff,
                            stringResource(R.string.empty_search_title, content.query.trim()),
                            stringResource(R.string.empty_search_body),
                        ) {
                            TextButton(onClick = { onQuery("") }) { Text(stringResource(R.string.cd_clear_search)) }
                        }
                        base.effective == null -> EmptyState(
                            Icons.Rounded.History,
                            stringResource(R.string.empty_no_history_title),
                            base.earliestDay?.let { stringResource(R.string.range_no_records, DayFormat.long(it)) },
                        )
                        else -> EmptyState(
                            Icons.Rounded.CloudOff,
                            stringResource(R.string.empty_period_title),
                            stringResource(R.string.empty_period_body),
                        )
                    }
                }
            }
            for (section in content.sections) {
                item(key = "section-${section.section}") {
                    SectionHeader(section.section, section.rows.size, section.total)
                }
                items(section.rows, key = { "row-${it.app.identity.key}" }) { row ->
                    AppRowItem(
                        row = row,
                        split = UsageQueries.stateSplit(dataset, row),
                        maxTotal = content.maxTotal,
                        barColor = color,
                        onClick = { onOpenApp(row.app.identity.key) },
                    )
                }
            }
        }
    }
}

@Composable
fun chartSeries(filter: NetworkFilter): List<ChartSeries> {
    val c = NetMeterTheme.colors
    val mobile = ChartSeries(stringResource(R.string.summary_mobile), c.mobile) { it.total(NetworkFilter.MOBILE) }
    val wifi = ChartSeries(stringResource(R.string.summary_wifi), c.wifi) { it.total(NetworkFilter.WIFI) }
    return when (filter) {
        NetworkFilter.ALL -> listOf(mobile, wifi)
        NetworkFilter.MOBILE -> listOf(mobile)
        NetworkFilter.WIFI -> listOf(wifi)
    }
}

@Composable
private fun Notices(
    loadState: LoadState,
    requested: com.matrix.netmeter.core.DayRange,
    effective: com.matrix.netmeter.core.DayRange?,
    earliestDay: Int?,
    hasGaps: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (loadState is LoadState.Ready) {
            for (notice in loadState.notices) {
                val text = when (notice) {
                    is LoadNotice.NetworkUnreadable -> stringResource(R.string.notice_network_failed, networkName(notice.network), notice.reason)
                    is LoadNotice.NetworkIncomplete -> stringResource(R.string.notice_network_incomplete, notice.failed, notice.total, networkName(notice.network))
                    is LoadNotice.ArchiveUnavailable -> stringResource(R.string.notice_archive_failed, notice.reason)
                }
                NoticeCard(text, kind = NoticeKind.WARNING)
            }
        }
        if (loadState is LoadState.Failed) {
            NoticeCard(stringResource(R.string.error_title) + ": " + loadState.message, kind = NoticeKind.WARNING)
        }
        if (effective != null && earliestDay != null && requested.startDay < effective.startDay) {
            NoticeCard(stringResource(R.string.range_clipped, DayFormat.long(effective.startDay)))
        } else if (effective != null && hasGaps) {
            NoticeCard(stringResource(R.string.range_has_gaps))
        }
    }
}

@Composable
private fun networkName(network: NetworkKind): String = when (network) {
    NetworkKind.MOBILE -> stringResource(R.string.network_mobile)
    NetworkKind.WIFI -> stringResource(R.string.network_wifi)
}

@Composable
private fun FirstLoad(loadState: LoadState, onRetry: () -> Unit) {
    val c = NetMeterTheme.colors
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
        GlassCard(Modifier.fillMaxWidth().padding(top = 24.dp)) {
            when (loadState) {
                is LoadState.Failed -> {
                    Text(stringResource(R.string.error_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(loadState.message, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onRetry, shape = RoundedCornerShape(16.dp)) { Text(stringResource(R.string.action_retry)) }
                }
                else -> {
                    val progress = (loadState as? LoadState.Loading)?.progress ?: 0f
                    Text(stringResource(R.string.loading_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.loading_body), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = c.accent,
                        trackColor = c.gridline,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.loading_percent, (progress * 100).toInt()),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textTertiary,
                    )
                }
            }
        }
    }
}
