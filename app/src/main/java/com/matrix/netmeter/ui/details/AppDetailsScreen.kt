package com.matrix.netmeter.ui.details

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.matrix.netmeter.R
import com.matrix.netmeter.core.NetworkFilter
import com.matrix.netmeter.data.access.UsageAccess
import com.matrix.netmeter.data.apps.AppIdentity
import com.matrix.netmeter.data.apps.AppKind
import com.matrix.netmeter.data.apps.InstallStatus
import com.matrix.netmeter.data.dataset.SplitAvailability
import com.matrix.netmeter.data.dataset.UsageDataset
import com.matrix.netmeter.ui.DetailsModel
import com.matrix.netmeter.ui.MainViewModel
import com.matrix.netmeter.ui.ScreenModels
import com.matrix.netmeter.ui.charts.SplitBar
import com.matrix.netmeter.ui.charts.SplitPart
import com.matrix.netmeter.ui.charts.UsageBarChart
import com.matrix.netmeter.ui.components.AppIcon
import com.matrix.netmeter.ui.components.Badge
import com.matrix.netmeter.ui.components.CardTitle
import com.matrix.netmeter.ui.components.DetailTopBar
import com.matrix.netmeter.ui.components.EmptyState
import com.matrix.netmeter.ui.components.GlassCard
import com.matrix.netmeter.ui.components.GlassSegmentedTabs
import com.matrix.netmeter.ui.components.NoticeCard
import com.matrix.netmeter.ui.components.StatTile
import com.matrix.netmeter.ui.components.badgesFor
import com.matrix.netmeter.ui.dashboard.HistoryLine
import com.matrix.netmeter.ui.dashboard.RangeBar
import com.matrix.netmeter.ui.dashboard.chartSeries
import com.matrix.netmeter.ui.format.ByteFormat
import com.matrix.netmeter.ui.format.DayFormat
import com.matrix.netmeter.ui.theme.NetMeterTheme
import com.matrix.netmeter.ui.theme.TabularNumbers
import java.text.DateFormat
import java.util.Date

@Composable
fun AppDetailsScreen(viewModel: MainViewModel, appKey: String, onBack: () -> Unit) {
    val dataset by viewModel.dataset.collectAsStateWithLifecycle()
    val range by viewModel.range.collectAsStateWithLifecycle()
    var chartFilterIndex by rememberSaveable { mutableStateOf(0) }
    val chartFilter = NetworkFilter.entries[chartFilterIndex]

    val ds = dataset
    val model = remember(ds, appKey, range, chartFilter) {
        ds?.let { ScreenModels.details(it, appKey, range, chartFilter) }
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxSize()) {
        DetailTopBar(
            title = model?.app?.identity?.label ?: "",
            subtitle = model?.let { m ->
                val r = m.effective ?: m.requested
                DayFormat.range(r.startDay, r.endDay)
            },
            onBack = onBack,
            modifier = Modifier.statusBarsPadding(),
        )
        if (ds == null || model == null) {
            EmptyState(Icons.Rounded.SearchOff, stringResource(R.string.details_not_found), null)
            return@Column
        }
        RangeBar(range, ds, viewModel::setRange, Modifier.padding(bottom = 8.dp))
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = navBottom + 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { HeroCard(model) }
            if (model.effective != null && model.requested.startDay < model.effective.startDay) {
                item { NoticeCard(stringResource(R.string.range_clipped, DayFormat.long(model.effective.startDay))) }
            }
            item { Totals(ds, model) }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    CardTitle(stringResource(R.string.details_history_chart))
                    Spacer(Modifier.height(10.dp))
                    val position by animateFloatAsState(chartFilterIndex.toFloat(), label = "chartFilter")
                    GlassSegmentedTabs(
                        titles = listOf(stringResource(R.string.tab_all), stringResource(R.string.tab_mobile), stringResource(R.string.tab_wifi)),
                        selectedIndex = chartFilterIndex,
                        position = { position },
                        onSelect = { chartFilterIndex = it },
                    )
                    Spacer(Modifier.height(10.dp))
                    UsageBarChart(model.bins, model.binSize, chartSeries(chartFilter))
                }
            }
            item { AllHistoryCard(model) }
            item { Explanation(model) }
            item { HistoryLine(model.earliestDay, Modifier.padding(horizontal = 4.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroCard(model: DetailsModel) {
    val c = NetMeterTheme.colors
    val identity = model.app.identity
    val context = LocalContext.current
    GlassCard(Modifier.fillMaxWidth(), strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(identity, 56.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(identity.label, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                val subtitle = when {
                    identity.kind == AppKind.APP && identity.packages.isNotEmpty() -> identity.packages.first()
                    identity.uid != null -> stringResource(R.string.details_uid, identity.uid)
                    else -> null
                }
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            }
        }
        val badges = badgesFor(identity)
        if (badges.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                badges.forEach { Badge(it) }
            }
        }
        if (identity.kind == AppKind.APP && identity.uid != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.details_uid, identity.uid),
                style = MaterialTheme.typography.labelMedium,
                color = c.textTertiary,
            )
        }
        val infoPackage = identity.iconPackage?.takeIf {
            identity.status == InstallStatus.INSTALLED || identity.status == InstallStatus.UNINSTALLED_RETAINED
        }
        if (infoPackage != null && (identity.kind == AppKind.APP || identity.kind == AppKind.SHARED_UID || identity.kind == AppKind.SDK_SANDBOX)) {
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = { UsageAccess.openAppDetails(context, infoPackage) },
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                Text(stringResource(R.string.details_open_app_info))
            }
        }
    }
}

@Composable
private fun Totals(dataset: UsageDataset, model: DetailsModel) {
    val c = NetMeterTheme.colors
    val counters = model.counters
    val hasPeriod = model.effective != null
    val hasUsage = hasPeriod && counters.total(NetworkFilter.ALL) > 0
    val mobileKnown = hasPeriod && dataset.coverage.earliestDay(NetworkFilter.MOBILE) != null
    val wifiKnown = hasPeriod && dataset.coverage.earliestDay(NetworkFilter.WIFI) != null
    val split = model.split
    val splitShown = hasPeriod && (split.availability == SplitAvailability.AVAILABLE || split.availability == SplitAvailability.PARTIAL)
    val splitNote = when (split.availability) {
        SplitAvailability.NOT_RECORDED_FOR_RECORD -> stringResource(R.string.details_split_not_recorded)
        SplitAvailability.NOT_REPORTED_BY_DEVICE -> stringResource(R.string.details_split_not_reported)
        SplitAvailability.PARTIAL -> stringResource(R.string.details_split_partial)
        SplitAvailability.AVAILABLE -> null
    }

    GlassCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.details_total), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        Text(
            if (hasPeriod) ByteFormat.format(counters.total(NetworkFilter.ALL)) else stringResource(R.string.value_unavailable),
            style = MaterialTheme.typography.displaySmall.merge(TabularNumbers),
            color = if (hasPeriod) c.textPrimary else c.textTertiary,
        )
        if (hasPeriod && counters.total(NetworkFilter.ALL) == 0L) {
            Text(stringResource(R.string.value_none), style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
        }
        Spacer(Modifier.height(14.dp))
        val gap = Arrangement.spacedBy(10.dp)
        Column(verticalArrangement = gap) {
            Row(horizontalArrangement = gap) {
                StatTile(stringResource(R.string.details_mobile), if (mobileKnown) ByteFormat.format(counters.total(NetworkFilter.MOBILE)) else null, Modifier.weight(1f), swatch = c.mobile)
                StatTile(stringResource(R.string.details_wifi), if (wifiKnown) ByteFormat.format(counters.total(NetworkFilter.WIFI)) else null, Modifier.weight(1f), swatch = c.wifi)
            }
            // With usage, the split bars below carry these values (and shares); without it,
            // tiles keep every figure visible, as "Not available" where it is.
            if (!hasUsage) {
                Row(horizontalArrangement = gap) {
                    StatTile(stringResource(R.string.details_downloaded), if (hasPeriod) ByteFormat.format(counters.downloaded(NetworkFilter.ALL)) else null, Modifier.weight(1f), swatch = c.download)
                    StatTile(stringResource(R.string.details_uploaded), if (hasPeriod) ByteFormat.format(counters.uploaded(NetworkFilter.ALL)) else null, Modifier.weight(1f), swatch = c.upload)
                }
                Row(horizontalArrangement = gap) {
                    StatTile(stringResource(R.string.details_foreground), if (splitShown) ByteFormat.format(split.foreground) else null, Modifier.weight(1f), swatch = c.foreground)
                    StatTile(stringResource(R.string.details_background), if (splitShown) ByteFormat.format(split.background) else null, Modifier.weight(1f), swatch = c.background)
                }
            }
        }
        if (hasUsage) {
            Spacer(Modifier.height(16.dp))
            SplitBar(
                listOf(
                    SplitPart(stringResource(R.string.details_downloaded), counters.downloaded(NetworkFilter.ALL), c.download),
                    SplitPart(stringResource(R.string.details_uploaded), counters.uploaded(NetworkFilter.ALL), c.upload),
                ),
            )
            if (splitShown) {
                Spacer(Modifier.height(14.dp))
                SplitBar(
                    listOf(
                        SplitPart(stringResource(R.string.details_foreground), split.foreground, c.foreground),
                        SplitPart(stringResource(R.string.details_background), split.background, c.background),
                    ),
                )
            }
        }
        if (splitNote != null && hasPeriod) {
            Spacer(Modifier.height(10.dp))
            Text(splitNote, style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
        }
    }
}

@Composable
private fun AllHistoryCard(model: DetailsModel) {
    val c = NetMeterTheme.colors
    GlassCard(Modifier.fillMaxWidth()) {
        CardTitle(stringResource(R.string.details_all_history))
        Spacer(Modifier.height(6.dp))
        val first = model.firstRecordDay
        if (first == null || model.allHistory.total(NetworkFilter.ALL) == 0L) {
            Text(stringResource(R.string.details_no_records_app), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        } else {
            Text(
                stringResource(
                    R.string.details_all_history_body,
                    ByteFormat.format(model.allHistory.total(NetworkFilter.ALL)),
                    DayFormat.long(model.earliestDay ?: first),
                ),
                style = MaterialTheme.typography.titleMedium.merge(TabularNumbers),
                color = c.textPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.details_first_record, DayFormat.long(first)),
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
            )
        }
    }
}

@Composable
private fun Explanation(model: DetailsModel) {
    val c = NetMeterTheme.colors
    val identity = model.app.identity
    val paragraphs = explanationFor(identity)
    val packagesTitle = when {
        identity.kind == AppKind.SHARED_UID && identity.packages.isNotEmpty() -> stringResource(R.string.details_packages)
        identity.kind == AppKind.SDK_SANDBOX && identity.packages.isNotEmpty() -> stringResource(R.string.details_package)
        else -> null
    }
    val osUids = model.app.uidLabels.entries.sortedBy { it.key }
    if (paragraphs.isEmpty() && packagesTitle == null && osUids.isEmpty()) return

    GlassCard(Modifier.fillMaxWidth()) {
        paragraphs.forEachIndexed { index, text ->
            if (index > 0) Spacer(Modifier.height(8.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        }
        if (packagesTitle != null) {
            Spacer(Modifier.height(12.dp))
            Text(packagesTitle, style = MaterialTheme.typography.labelLarge, color = c.textPrimary)
            identity.packages.forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (osUids.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.details_os_uids), style = MaterialTheme.typography.labelLarge, color = c.textPrimary)
            osUids.forEach { (uid, label) ->
                Text("$uid · $label", style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun explanationFor(identity: AppIdentity): List<String> {
    val list = ArrayList<String>()
    when (identity.kind) {
        AppKind.REMOVED_APPS -> list += stringResource(R.string.details_explain_removed)
        AppKind.ANDROID_OS -> list += stringResource(R.string.details_explain_android_os)
        AppKind.TETHERING -> list += stringResource(R.string.details_explain_tethering)
        AppKind.SHARED_UID -> list += stringResource(R.string.details_explain_shared)
        AppKind.SDK_SANDBOX -> list += stringResource(R.string.details_explain_sdk)
        AppKind.ISOLATED_PROCESS -> list += stringResource(R.string.details_explain_isolated)
        AppKind.UNKNOWN_UID -> {
            list += stringResource(R.string.details_explain_unknown)
            val owner = identity.lastKnownOwner
            val seen = identity.lastSeenMillis
            if (owner != null && seen != null) {
                val date = remember(seen) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(seen)) }
                list += stringResource(R.string.details_explain_unknown_hint, owner, date)
            }
        }
        AppKind.APP -> Unit
    }
    when (identity.status) {
        InstallStatus.UNINSTALLED_RECORDED -> list += stringResource(R.string.details_explain_recorded)
        InstallStatus.UNINSTALLED_RETAINED -> list += stringResource(R.string.details_explain_retained)
        else -> Unit
    }
    return list
}
