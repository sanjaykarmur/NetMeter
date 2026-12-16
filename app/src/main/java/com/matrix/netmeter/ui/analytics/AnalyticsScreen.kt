package com.matrix.netmeter.ui.analytics

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.matrix.netmeter.R
import com.matrix.netmeter.core.NetworkFilter
import com.matrix.netmeter.ui.AnalyticsModel
import com.matrix.netmeter.ui.MainViewModel
import com.matrix.netmeter.ui.ScreenModels
import com.matrix.netmeter.ui.charts.ChartSeries
import com.matrix.netmeter.ui.charts.RankedBars
import com.matrix.netmeter.ui.charts.SplitBar
import com.matrix.netmeter.ui.charts.SplitPart
import com.matrix.netmeter.ui.charts.TrendAreaChart
import com.matrix.netmeter.ui.charts.UsageBarChart
import com.matrix.netmeter.data.dataset.BinSize
import com.matrix.netmeter.data.dataset.ChartBin
import com.matrix.netmeter.ui.components.CardTitle
import com.matrix.netmeter.ui.components.DetailTopBar
import com.matrix.netmeter.ui.components.EmptyState
import com.matrix.netmeter.ui.components.GlassCard
import com.matrix.netmeter.ui.components.GlassSegmentedTabs
import com.matrix.netmeter.ui.components.NoticeCard
import com.matrix.netmeter.ui.dashboard.HistoryLine
import com.matrix.netmeter.ui.dashboard.RangeBar
import com.matrix.netmeter.ui.dashboard.chartSeries
import com.matrix.netmeter.ui.format.ByteFormat
import com.matrix.netmeter.ui.format.DayFormat
import com.matrix.netmeter.ui.theme.NetMeterTheme
import com.matrix.netmeter.ui.theme.TabularNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AnalyticsScreen(viewModel: MainViewModel, onBack: () -> Unit, onOpenApp: (String) -> Unit) {
    val dataset by viewModel.dataset.collectAsStateWithLifecycle()
    val range by viewModel.range.collectAsStateWithLifecycle()
    var filterIndex by rememberSaveable { mutableStateOf(0) }
    val filter = NetworkFilter.entries[filterIndex]
    val ds = dataset

    val model by produceState<AnalyticsModel?>(null, ds, range, filter) {
        value = ds?.let { withContext(Dispatchers.Default) { ScreenModels.analytics(it, range, filter) } }
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxSize()) {
        DetailTopBar(
            title = stringResource(R.string.analytics_title),
            subtitle = model?.let { m -> (m.effective ?: m.requested).let { DayFormat.range(it.startDay, it.endDay) } },
            onBack = onBack,
            modifier = Modifier.statusBarsPadding(),
        )
        RangeBar(range, ds, viewModel::setRange, Modifier.padding(bottom = 8.dp))
        val position by animateFloatAsState(filterIndex.toFloat(), label = "analyticsFilter")
        GlassSegmentedTabs(
            titles = listOf(stringResource(R.string.tab_all), stringResource(R.string.tab_mobile), stringResource(R.string.tab_wifi)),
            selectedIndex = filterIndex,
            position = { position },
            onSelect = { filterIndex = it },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        val m = model
        if (ds == null || m == null) return@Column
        if (m.effective == null) {
            EmptyState(
                Icons.Rounded.History,
                stringResource(R.string.empty_no_history_title),
                ds.coverage.earliestDay(filter)?.let { stringResource(R.string.range_no_records, DayFormat.long(it)) },
            )
            return@Column
        }
        AnalyticsContent(m, ds.coverage.earliestDay(filter), navBottom.value, onOpenApp)
    }
}

@Composable
private fun AnalyticsContent(m: AnalyticsModel, earliestDay: Int?, navBottomDp: Float, onOpenApp: (String) -> Unit) {
    val c = NetMeterTheme.colors
    val filter = m.filter
    val summary = m.summary
    val clipped = m.effective != null && m.requested.startDay < m.effective.startDay

    val totalSeries = ChartSeries(
        stringResource(
            when (filter) {
                NetworkFilter.ALL -> R.string.summary_total
                NetworkFilter.MOBILE -> R.string.summary_mobile
                NetworkFilter.WIFI -> R.string.summary_wifi
            },
        ),
        when (filter) {
            NetworkFilter.ALL -> c.accent
            NetworkFilter.MOBILE -> c.mobile
            NetworkFilter.WIFI -> c.wifi
        },
    ) { it.total(filter) }
    val downUp = listOf(
        ChartSeries(stringResource(R.string.summary_downloaded), c.download) { it.downloaded(filter) },
        ChartSeries(stringResource(R.string.summary_uploaded), c.upload) { it.uploaded(filter) },
    )
    val fgBg = listOf(
        ChartSeries(stringResource(R.string.summary_foreground), c.foreground) { it.foreground(filter) },
        ChartSeries(stringResource(R.string.summary_background), c.background) { it.background(filter) },
    )

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navBottomDp.dp + 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (clipped) {
            item { NoticeCard(stringResource(R.string.range_clipped, DayFormat.long(m.effective!!.startDay))) }
        }
        item {
            GlassCard(Modifier.fillMaxWidth(), strong = true) {
                CardTitle(
                    stringResource(
                        when (filter) {
                            NetworkFilter.ALL -> R.string.analytics_overall
                            NetworkFilter.MOBILE -> R.string.analytics_mobile
                            NetworkFilter.WIFI -> R.string.analytics_wifi
                        },
                    ),
                )
                Text(
                    ByteFormat.format(summary.total),
                    style = MaterialTheme.typography.displaySmall.merge(TabularNumbers),
                    color = c.textPrimary,
                )
                if (m.daysWithRecords > 0) {
                    Text(
                        pluralStringResource(R.plurals.analytics_daily_average, m.daysWithRecords, ByteFormat.format(summary.total / m.daysWithRecords), m.daysWithRecords),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textSecondary,
                    )
                }
                m.busiest?.let { bin ->
                    Text(
                        stringResource(R.string.analytics_peak_day, peakLabel(bin, m.binSize), ByteFormat.format(bin.counters.total(filter))),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textSecondary,
                    )
                }
                Spacer(Modifier.height(10.dp))
                TrendAreaChart(m.bins, m.binSize, totalSeries)
            }
        }
        if (filter == NetworkFilter.ALL) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    CardTitle(stringResource(R.string.analytics_mobile_wifi))
                    Spacer(Modifier.height(10.dp))
                    SplitBar(
                        listOf(
                            SplitPart(stringResource(R.string.summary_mobile), summary.mobile, c.mobile),
                            SplitPart(stringResource(R.string.summary_wifi), summary.wifi, c.wifi),
                        ),
                    )
                    Spacer(Modifier.height(12.dp))
                    UsageBarChart(m.bins, m.binSize, chartSeries(NetworkFilter.ALL))
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    CardTitle(stringResource(R.string.analytics_mobile), subtitle = ByteFormat.format(summary.mobile))
                    Spacer(Modifier.height(6.dp))
                    UsageBarChart(m.bins, m.binSize, chartSeries(NetworkFilter.MOBILE), height = 128.dp)
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    CardTitle(stringResource(R.string.analytics_wifi), subtitle = ByteFormat.format(summary.wifi))
                    Spacer(Modifier.height(6.dp))
                    UsageBarChart(m.bins, m.binSize, chartSeries(NetworkFilter.WIFI), height = 128.dp)
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                CardTitle(stringResource(R.string.analytics_daily_breakdown), subtitle = stringResource(R.string.analytics_daily_breakdown_sub))
                Spacer(Modifier.height(6.dp))
                UsageBarChart(m.bins, m.binSize, downUp)
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                CardTitle(stringResource(R.string.analytics_down_up))
                Spacer(Modifier.height(10.dp))
                SplitBar(
                    listOf(
                        SplitPart(stringResource(R.string.summary_downloaded), summary.downloaded, c.download),
                        SplitPart(stringResource(R.string.summary_uploaded), summary.uploaded, c.upload),
                    ),
                )
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                CardTitle(stringResource(R.string.analytics_fg_bg))
                Spacer(Modifier.height(10.dp))
                if (summary.splitAvailable) {
                    SplitBar(
                        listOf(
                            SplitPart(stringResource(R.string.summary_foreground), summary.foreground, c.foreground),
                            SplitPart(stringResource(R.string.summary_background), summary.background, c.background),
                        ),
                    )
                    Spacer(Modifier.height(12.dp))
                    UsageBarChart(m.stateBins, m.binSize, fgBg)
                    if (summary.bytesWithoutState > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.summary_split_excluded, ByteFormat.format(summary.bytesWithoutState)),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textTertiary,
                        )
                    }
                } else {
                    Text(stringResource(R.string.summary_split_unavailable), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                CardTitle(stringResource(R.string.analytics_top_apps))
                Spacer(Modifier.height(8.dp))
                if (m.topRows.isEmpty()) {
                    Text(stringResource(R.string.chart_empty), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                } else {
                    RankedBars(m.topRows, chartSeries(filter), onClick = { onOpenApp(it.app.identity.key) })
                }
            }
        }
        item { HistoryLine(earliestDay, Modifier.padding(horizontal = 4.dp)) }
    }
}

@Composable
private fun peakLabel(bin: ChartBin, size: BinSize): String = when (size) {
    BinSize.DAY -> DayFormat.medium(bin.startDay)
    BinSize.WEEK -> stringResource(R.string.chart_week_of, DayFormat.medium(bin.startDay))
    BinSize.MONTH -> DayFormat.month(bin.startDay)
}
