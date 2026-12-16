package com.matrix.netmeter.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.matrix.netmeter.R
import com.matrix.netmeter.core.NetworkFilter
import com.matrix.netmeter.data.apps.AppSection
import com.matrix.netmeter.data.dataset.AppRow
import com.matrix.netmeter.data.dataset.SortOrder
import com.matrix.netmeter.data.dataset.SplitAvailability
import com.matrix.netmeter.data.dataset.StateSplit
import com.matrix.netmeter.data.dataset.UsageSummary
import com.matrix.netmeter.ui.charts.SplitBar
import com.matrix.netmeter.ui.charts.SplitPart
import com.matrix.netmeter.ui.components.AppIcon
import com.matrix.netmeter.ui.components.Badge
import com.matrix.netmeter.ui.components.GlassCard
import com.matrix.netmeter.ui.components.badgesFor
import com.matrix.netmeter.ui.components.glassSurface
import com.matrix.netmeter.ui.format.ByteFormat
import com.matrix.netmeter.ui.format.DayFormat
import com.matrix.netmeter.ui.theme.NetMeterTheme
import com.matrix.netmeter.ui.theme.TabularNumbers

@Composable
fun networkColor(filter: NetworkFilter): Color = when (filter) {
    NetworkFilter.MOBILE -> NetMeterTheme.colors.mobile
    NetworkFilter.WIFI -> NetMeterTheme.colors.wifi
    NetworkFilter.ALL -> NetMeterTheme.colors.accent
}

@Composable
fun SummaryCard(
    filter: NetworkFilter,
    summary: UsageSummary,
    periodText: String,
    modifier: Modifier = Modifier,
) {
    val c = NetMeterTheme.colors
    GlassCard(modifier.fillMaxWidth(), strong = false) {
        Text(stringResource(R.string.summary_total), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        Text(
            ByteFormat.format(summary.total),
            style = MaterialTheme.typography.displaySmall.merge(TabularNumbers),
            color = c.textPrimary,
        )
        Text(periodText, style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DirectionStat(Icons.Rounded.ArrowDownward, stringResource(R.string.summary_downloaded), summary.downloaded, c.download, Modifier.weight(1f))
            DirectionStat(Icons.Rounded.ArrowUpward, stringResource(R.string.summary_uploaded), summary.uploaded, c.upload, Modifier.weight(1f))
        }
        if (filter == NetworkFilter.ALL) {
            Spacer(Modifier.height(16.dp))
            SplitBar(
                listOf(
                    SplitPart(stringResource(R.string.summary_mobile), summary.mobile, c.mobile),
                    SplitPart(stringResource(R.string.summary_wifi), summary.wifi, c.wifi),
                ),
            )
        }
        Spacer(Modifier.height(16.dp))
        if (summary.splitAvailable) {
            SplitBar(
                listOf(
                    SplitPart(stringResource(R.string.summary_foreground), summary.foreground, c.foreground),
                    SplitPart(stringResource(R.string.summary_background), summary.background, c.background),
                ),
            )
            if (summary.bytesWithoutState > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.summary_split_excluded, ByteFormat.format(summary.bytesWithoutState)),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textTertiary,
                )
            }
        } else if (summary.total > 0) {
            Text(stringResource(R.string.summary_split_unavailable), style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
        }
        if (summary.appsWithUsage > 0) {
            Spacer(Modifier.height(10.dp))
            Text(
                pluralStringResource(R.plurals.summary_apps, summary.appsWithUsage, summary.appsWithUsage),
                style = MaterialTheme.typography.labelMedium,
                color = c.textSecondary,
            )
        }
    }
}

@Composable
private fun DirectionStat(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: Long, tint: Color, modifier: Modifier) {
    val c = NetMeterTheme.colors
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(tint.copy(alpha = if (c.isDark) 0.14f else 0.10f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
            Text(ByteFormat.format(value), style = MaterialTheme.typography.titleSmall.merge(TabularNumbers), color = c.textPrimary)
        }
    }
}

@Composable
fun SearchSortBar(
    query: String,
    onQuery: (String) -> Unit,
    sort: SortOrder,
    onSort: (SortOrder) -> Unit,
    includeIdle: Boolean,
    onIncludeIdle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NetMeterTheme.colors
    val focus = LocalFocusManager.current
    var menuOpen by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .height(48.dp)
                .glassSurface(RoundedCornerShape(24.dp), strong = true, elevation = 4.dp)
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyLarge, color = c.textTertiary)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.textPrimary),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQuery("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_clear_search), tint = c.textSecondary)
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Box {
            IconButton(
                onClick = { menuOpen = true },
                modifier = Modifier.size(48.dp).glassSurface(RoundedCornerShape(24.dp), strong = true, elevation = 4.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = stringResource(R.string.cd_sort), tint = c.textPrimary)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, shape = RoundedCornerShape(18.dp)) {
                listOf(
                    SortOrder.HIGHEST_FIRST to R.string.sort_highest,
                    SortOrder.LOWEST_FIRST to R.string.sort_lowest,
                    SortOrder.NAME_A_Z to R.string.sort_name,
                ).forEach { (order, label) ->
                    DropdownMenuItem(
                        text = { Text(stringResource(label)) },
                        leadingIcon = { RadioButton(selected = sort == order, onClick = null) },
                        onClick = {
                            onSort(order)
                            menuOpen = false
                        },
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.include_idle)) },
                    leadingIcon = { Checkbox(checked = includeIdle, onCheckedChange = null) },
                    onClick = { onIncludeIdle(!includeIdle) },
                )
            }
        }
    }
}

@Composable
fun SectionHeader(section: AppSection, count: Int, total: Long, modifier: Modifier = Modifier) {
    val c = NetMeterTheme.colors
    val title = when (section) {
        AppSection.INSTALLED -> R.string.section_installed
        AppSection.UNINSTALLED -> R.string.section_uninstalled
        AppSection.UNIDENTIFIED -> R.string.section_unidentified
    }
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.Bottom) {
        Text(stringResource(title).uppercase(), style = MaterialTheme.typography.labelMedium, color = c.textSecondary, modifier = Modifier.weight(1f))
        Text(
            stringResource(R.string.section_count, count, ByteFormat.format(total)),
            style = MaterialTheme.typography.labelMedium.merge(TabularNumbers),
            color = c.textTertiary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppRowItem(
    row: AppRow,
    split: StateSplit,
    maxTotal: Long,
    barColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NetMeterTheme.colors
    val identity = row.app.identity
    val badges = badgesFor(identity)
    Row(
        modifier
            .fillMaxWidth()
            .glassSurface(RoundedCornerShape(20.dp), elevation = 4.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(identity, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    identity.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (row.total > 0) ByteFormat.format(row.total) else stringResource(R.string.value_none),
                    style = MaterialTheme.typography.titleSmall.merge(TabularNumbers),
                    color = if (row.total > 0) c.textPrimary else c.textTertiary,
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "↓ ${ByteFormat.format(row.downloaded)}   ↑ ${ByteFormat.format(row.uploaded)}",
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumbers),
                    color = c.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (split.availability == SplitAvailability.AVAILABLE || split.availability == SplitAvailability.PARTIAL) {
                        stringResource(R.string.row_fg_bg, ByteFormat.format(split.foreground), ByteFormat.format(split.background))
                    } else {
                        stringResource(R.string.row_fg_bg_unavailable)
                    },
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumbers),
                    color = c.textTertiary,
                    maxLines = 1,
                )
            }
            if (badges.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    badges.forEach { Badge(it) }
                }
            }
            if (row.total > 0 && maxTotal > 0) {
                Spacer(Modifier.height(8.dp))
                val fraction = (row.total.toFloat() / maxTotal).coerceIn(0.015f, 1f)
                Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(c.gridline)) {
                    Box(Modifier.fillMaxWidth(fraction).height(3.dp).clip(RoundedCornerShape(2.dp)).background(barColor))
                }
            }
        }
    }
}

@Composable
fun HistoryLine(earliestDay: Int?, modifier: Modifier = Modifier) {
    val c = NetMeterTheme.colors
    Text(
        if (earliestDay != null) stringResource(R.string.history_available_from, DayFormat.long(earliestDay))
        else stringResource(R.string.history_unavailable),
        style = MaterialTheme.typography.labelMedium,
        color = c.textSecondary,
        modifier = modifier,
    )
}
