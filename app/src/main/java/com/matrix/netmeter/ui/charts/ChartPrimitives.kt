package com.matrix.netmeter.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.matrix.netmeter.R
import com.matrix.netmeter.core.UsageCounters
import com.matrix.netmeter.data.dataset.BinSize
import com.matrix.netmeter.data.dataset.ChartBin
import com.matrix.netmeter.ui.format.ByteFormat
import com.matrix.netmeter.ui.format.DayFormat
import com.matrix.netmeter.ui.theme.NetMeterTheme
import com.matrix.netmeter.ui.theme.TabularNumbers

/** One stacked series of a chart. Color follows the entity (e.g. Wi-Fi is always the same blue). */
class ChartSeries(val label: String, val color: Color, val value: (UsageCounters) -> Long)

/** A "nice" axis maximum (1, 2, 2.5, 5 x 10^n bytes) at or above [value]. */
internal fun niceCeil(value: Long): Long {
    if (value <= 0) return 1_000
    var magnitude = 1L
    while (magnitude <= value / 10) magnitude *= 10
    for (step in longArrayOf(1, 2, 3, 4, 5, 6, 8, 10)) {
        val candidate = step * magnitude
        if (candidate >= value) return candidate
    }
    return 10 * magnitude
}

/** Diagonal (45°) hatching that marks days without records: absence of data, not zero. */
internal fun DrawScope.hatch(rect: Rect, color: Color) {
    val spacing = 5.dp.toPx()
    val stroke = 1.dp.toPx()
    clipRect(rect.left, rect.top, rect.right, rect.bottom) {
        var x = rect.left - rect.height
        while (x < rect.right) {
            drawLine(color, Offset(x, rect.bottom), Offset(x + rect.height, rect.top), strokeWidth = stroke)
            x += spacing
        }
    }
}

internal fun DrawScope.partialMarker(center: Offset, color: Color) {
    drawCircle(color, radius = 2.5.dp.toPx(), center = center, style = Stroke(width = 1.5.dp.toPx()))
}

fun binLabel(bin: ChartBin, size: BinSize, longForm: Boolean): String = when (size) {
    BinSize.DAY -> if (longForm) DayFormat.weekdayShort(bin.startDay) else DayFormat.short(bin.startDay)
    BinSize.WEEK -> DayFormat.short(bin.startDay)
    BinSize.MONTH -> DayFormat.month(bin.startDay)
}

class LegendEntry(val label: String, val color: Color, val value: String?)

/** Legend with values as text (series colors alone never carry the information). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChartLegend(
    entries: List<LegendEntry>,
    showNoData: Boolean,
    showPartial: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = NetMeterTheme.colors
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (entry in entries) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(entry.color))
                Spacer(Modifier.width(6.dp))
                Text(entry.label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                if (entry.value != null) {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        entry.value,
                        style = MaterialTheme.typography.labelMedium.merge(TabularNumbers),
                        color = c.textPrimary,
                    )
                }
            }
        }
        if (showNoData) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(9.dp)) { hatch(Rect(Offset.Zero, size), c.textTertiary) }
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.chart_legend_no_data), style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
            }
        }
        if (showPartial) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(9.dp)) { partialMarker(center, c.textSecondary) }
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.chart_legend_partial), style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
            }
        }
    }
}

class SplitPart(val label: String, val value: Long, val color: Color)

/**
 * Part-to-whole as one segmented bar with the numbers spelled out underneath
 * (a 2-slice pie is harder to read than this).
 */
@Composable
fun SplitBar(parts: List<SplitPart>, modifier: Modifier = Modifier) {
    val c = NetMeterTheme.colors
    val total = parts.sumOf { it.value }
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            val radius = size.height / 2
            if (total <= 0) {
                drawRoundRect(c.gridline, cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius))
                return@Canvas
            }
            val gap = 2.dp.toPx()
            val visible = parts.filter { it.value > 0 }
            val available = size.width - gap * (visible.size - 1)
            var x = 0f
            visible.forEachIndexed { index, part ->
                val w = (available * part.value / total).coerceAtLeast(1f)
                val rect = Rect(x, 0f, (x + w).coerceAtMost(size.width), size.height)
                val path = androidx.compose.ui.graphics.Path().apply {
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            rect,
                            topLeft = if (index == 0) androidx.compose.ui.geometry.CornerRadius(radius) else androidx.compose.ui.geometry.CornerRadius.Zero,
                            bottomLeft = if (index == 0) androidx.compose.ui.geometry.CornerRadius(radius) else androidx.compose.ui.geometry.CornerRadius.Zero,
                            topRight = if (index == visible.lastIndex) androidx.compose.ui.geometry.CornerRadius(radius) else androidx.compose.ui.geometry.CornerRadius.Zero,
                            bottomRight = if (index == visible.lastIndex) androidx.compose.ui.geometry.CornerRadius(radius) else androidx.compose.ui.geometry.CornerRadius.Zero,
                        ),
                    )
                }
                drawPath(path, part.color)
                x += w + gap
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (part in parts) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(part.color))
                        Spacer(Modifier.width(6.dp))
                        Text(part.label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary, maxLines = 1)
                    }
                    Text(
                        ByteFormat.format(part.value),
                        style = MaterialTheme.typography.titleSmall.merge(TabularNumbers),
                        color = c.textPrimary,
                    )
                    Text(
                        ByteFormat.percent(part.value, total),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textTertiary,
                    )
                }
            }
        }
    }
}
