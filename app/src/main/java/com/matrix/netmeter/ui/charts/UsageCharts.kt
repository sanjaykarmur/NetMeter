package com.matrix.netmeter.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.matrix.netmeter.R
import com.matrix.netmeter.data.dataset.BinSize
import com.matrix.netmeter.data.dataset.ChartBin
import com.matrix.netmeter.data.dataset.DayStatus
import com.matrix.netmeter.ui.format.ByteFormat
import com.matrix.netmeter.ui.format.DayFormat
import com.matrix.netmeter.ui.theme.NetMeterTheme
import com.matrix.netmeter.ui.theme.TabularNumbers

private class PlotArea(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
}

/** Computes the plot rectangle and draws the recessive y-grid with byte labels. */
private fun DrawScope.drawGrid(
    scaleMax: Long,
    measurer: TextMeasurer,
    labelStyle: TextStyle,
    gridColor: Color,
    baselineColor: Color,
): PlotArea {
    val labels = listOf(scaleMax, scaleMax / 2).map { ByteFormat.axis(it) }
    val labelWidth = labels.maxOf { measurer.measure(it, labelStyle).size.width }.toFloat()
    val plot = PlotArea(
        left = labelWidth + 8.dp.toPx(),
        top = 8.dp.toPx(),
        right = size.width,
        bottom = size.height - 20.dp.toPx(),
    )
    listOf(1f to labels[0], 0.5f to labels[1]).forEach { (fraction, label) ->
        val y = plot.bottom - plot.height * fraction
        drawLine(gridColor, Offset(plot.left, y), Offset(plot.right, y), strokeWidth = 1.dp.toPx())
        val layout = measurer.measure(label, labelStyle)
        drawText(layout, topLeft = Offset(plot.left - 8.dp.toPx() - layout.size.width, y - layout.size.height / 2f))
    }
    drawLine(baselineColor, Offset(plot.left, plot.bottom), Offset(plot.right, plot.bottom), strokeWidth = 1.dp.toPx())
    return plot
}

/** X labels for the first, middle and last bins, kept inside the canvas. */
private fun DrawScope.drawXLabels(
    bins: List<ChartBin>,
    binSize: BinSize,
    plot: PlotArea,
    slot: Float,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val indices = when {
        bins.size == 1 -> listOf(0)
        bins.size < 5 -> listOf(0, bins.lastIndex)
        else -> listOf(0, bins.lastIndex / 2, bins.lastIndex)
    }
    for (index in indices) {
        val layout = measurer.measure(binLabel(bins[index], binSize, longForm = false), style)
        val center = plot.left + slot * (index + 0.5f)
        val x = (center - layout.size.width / 2f).coerceIn(plot.left, size.width - layout.size.width)
        drawText(layout, topLeft = Offset(x, plot.bottom + 5.dp.toPx()))
    }
}

/**
 * Readout line above a chart: what the tapped bar/point contains, or a hint.
 * (A touch screen has no hover; this replaces the floating tooltip.)
 */
@Composable
private fun Readout(
    bin: ChartBin?,
    binSize: BinSize,
    series: List<ChartSeries>,
) {
    val c = NetMeterTheme.colors
    val text = when {
        bin == null -> stringResource(R.string.chart_tap_hint)
        else -> {
            val label = when (binSize) {
                BinSize.WEEK -> stringResource(R.string.chart_week_of, DayFormat.short(bin.startDay))
                else -> binLabel(bin, binSize, longForm = true)
            }
            val body = when {
                bin.status == DayStatus.UNAVAILABLE -> stringResource(R.string.chart_tooltip_no_records)
                series.sumOf { it.value(bin.counters) } == 0L -> stringResource(R.string.chart_tooltip_zero)
                series.size == 1 -> ByteFormat.format(series[0].value(bin.counters))
                else -> ByteFormat.format(series.sumOf { it.value(bin.counters) }) + "  ·  " +
                    series.joinToString("  ·  ") { "${it.label} ${ByteFormat.format(it.value(bin.counters))}" }
            }
            val partial = if (bin.status == DayStatus.PARTIAL) "  ·  " + stringResource(R.string.chart_partial) else ""
            "$label  —  $body$partial"
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.merge(TabularNumbers),
        color = if (bin == null) c.textTertiary else c.textPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().height(34.dp),
    )
}

private fun Modifier.selectBins(count: Int, leftInset: () -> Float, onSelect: (Int?) -> Unit): Modifier = this
    .pointerInput(count) {
        detectTapGestures { offset ->
            val left = leftInset()
            val slot = (size.width - left) / count
            onSelect(if (offset.x < left) null else ((offset.x - left) / slot).toInt().coerceIn(0, count - 1))
        }
    }
    .pointerInput(count) {
        detectHorizontalDragGestures { change, _ ->
            val left = leftInset()
            val slot = (size.width - left) / count
            onSelect(((change.position.x - left) / slot).toInt().coerceIn(0, count - 1))
        }
    }

/**
 * Daily (or weekly/monthly) bars, stacked by [series]. Days without records are hatched,
 * incomplete days carry a ring marker, and zero-usage days are an empty slot on the baseline.
 */
@Composable
fun UsageBarChart(
    bins: List<ChartBin>,
    binSize: BinSize,
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    height: Dp = 168.dp,
    showLegend: Boolean = true,
) {
    val c = NetMeterTheme.colors
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = c.textTertiary)
    var selected by remember(bins) { mutableStateOf<Int?>(null) }
    val leftInset = remember { FloatArray(1) }
    val maxValue = remember(bins, series) { bins.maxOfOrNull { bin -> series.sumOf { it.value(bin.counters) } } ?: 0L }
    val scaleMax = niceCeil(maxValue)
    val totalText = ByteFormat.format(bins.sumOf { bin -> series.sumOf { it.value(bin.counters) } })

    Column(modifier) {
        Readout(selected?.let { bins.getOrNull(it) }, binSize, series)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .semantics { contentDescription = "Bar chart, ${bins.size} bars, total $totalText" }
                .selectBins(bins.size, { leftInset[0] }) { selected = it },
        ) {
            if (bins.isEmpty()) return@Canvas
            val plot = drawGrid(scaleMax, measurer, labelStyle, c.gridline, c.baseline)
            leftInset[0] = plot.left
            val slot = plot.width / bins.size
            val barWidth = minOf(24.dp.toPx(), slot * 0.72f).coerceAtLeast(1f)
            val gap = if (barWidth >= 3.dp.toPx()) 2.dp.toPx() else 0f
            val corner = minOf(4.dp.toPx(), barWidth / 2)

            bins.forEachIndexed { index, bin ->
                val centerX = plot.left + slot * (index + 0.5f)
                val left = centerX - barWidth / 2
                if (index == selected) {
                    drawRect(c.gridline, Offset(plot.left + slot * index, plot.top), Size(slot, plot.height))
                }
                if (bin.status == DayStatus.UNAVAILABLE) {
                    hatch(Rect(left, plot.top + plot.height * 0.35f, left + barWidth, plot.bottom), c.noDataInk)
                    return@forEachIndexed
                }
                var cursor = plot.bottom
                val values = series.map { it.value(bin.counters) }
                val topIndex = values.indexOfLast { it > 0 }
                values.forEachIndexed { s, value ->
                    if (value <= 0) return@forEachIndexed
                    val h = (plot.height * value / scaleMax).coerceAtLeast(1.5.dp.toPx())
                    val top = cursor - h
                    val rect = Rect(left, top, left + barWidth, cursor)
                    if (s == topIndex) {
                        val path = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    rect,
                                    topLeft = CornerRadius(corner),
                                    topRight = CornerRadius(corner),
                                    bottomLeft = CornerRadius.Zero,
                                    bottomRight = CornerRadius.Zero,
                                ),
                            )
                        }
                        drawPath(path, series[s].color)
                    } else {
                        drawRect(series[s].color, rect.topLeft, rect.size)
                    }
                    cursor = top - gap
                }
                if (bin.status == DayStatus.PARTIAL) {
                    partialMarker(Offset(centerX, cursor - 6.dp.toPx()), c.textSecondary)
                }
            }
            drawXLabels(bins, binSize, plot, slot, measurer, labelStyle)
        }
        if (showLegend) {
            Spacer(Modifier.height(10.dp))
            ChartLegend(
                entries = series.map { s -> LegendEntry(s.label, s.color, ByteFormat.format(bins.sumOf { s.value(it.counters) })) },
                showNoData = bins.any { it.status == DayStatus.UNAVAILABLE },
                showPartial = bins.any { it.status == DayStatus.PARTIAL },
            )
        }
    }
}

/**
 * Area/line trend of one series. The line breaks at days without records instead of
 * dropping to zero.
 */
@Composable
fun TrendAreaChart(
    bins: List<ChartBin>,
    binSize: BinSize,
    series: ChartSeries,
    modifier: Modifier = Modifier,
    height: Dp = 168.dp,
) {
    val c = NetMeterTheme.colors
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = c.textTertiary)
    var selected by remember(bins) { mutableStateOf<Int?>(null) }
    val leftInset = remember { FloatArray(1) }
    val maxValue = remember(bins, series) { bins.maxOfOrNull { series.value(it.counters) } ?: 0L }
    val scaleMax = niceCeil(maxValue)

    Column(modifier) {
        Readout(selected?.let { bins.getOrNull(it) }, binSize, listOf(series))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .semantics { contentDescription = "Trend chart of ${series.label}" }
                .selectBins(bins.size, { leftInset[0] }) { selected = it },
        ) {
            if (bins.isEmpty()) return@Canvas
            val plot = drawGrid(scaleMax, measurer, labelStyle, c.gridline, c.baseline)
            leftInset[0] = plot.left
            val slot = plot.width / bins.size
            fun x(i: Int) = plot.left + slot * (i + 0.5f)
            fun y(v: Long) = plot.bottom - plot.height * v / scaleMax

            // Contiguous runs of days that have records.
            val runs = ArrayList<IntRange>()
            var start = -1
            bins.forEachIndexed { i, bin ->
                if (bin.status == DayStatus.UNAVAILABLE) {
                    hatch(Rect(plot.left + slot * i, plot.top + plot.height * 0.35f, plot.left + slot * (i + 1), plot.bottom), c.noDataInk)
                    if (start >= 0) { runs += start until i; start = -1 }
                } else if (start < 0) {
                    start = i
                }
            }
            if (start >= 0) runs += start until bins.size

            for (run in runs) {
                if (run.first == run.last) {
                    drawCircle(series.color, 3.dp.toPx(), Offset(x(run.first), y(series.value(bins[run.first].counters))))
                    continue
                }
                val line = Path()
                val area = Path()
                run.forEachIndexed { k, i ->
                    val p = Offset(x(i), y(series.value(bins[i].counters)))
                    if (k == 0) {
                        line.moveTo(p.x, p.y)
                        area.moveTo(p.x, plot.bottom)
                        area.lineTo(p.x, p.y)
                    } else {
                        line.lineTo(p.x, p.y)
                        area.lineTo(p.x, p.y)
                    }
                }
                area.lineTo(x(run.last), plot.bottom)
                area.close()
                drawPath(
                    area,
                    Brush.verticalGradient(
                        listOf(series.color.copy(alpha = 0.32f), series.color.copy(alpha = 0.02f)),
                        startY = plot.top,
                        endY = plot.bottom,
                    ),
                )
                drawPath(line, series.color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            bins.forEachIndexed { i, bin ->
                if (bin.status == DayStatus.PARTIAL) {
                    partialMarker(Offset(x(i), y(series.value(bin.counters)) - 8.dp.toPx()), c.textSecondary)
                }
            }
            selected?.let { i ->
                val bin = bins.getOrNull(i) ?: return@let
                drawLine(c.baseline, Offset(x(i), plot.top), Offset(x(i), plot.bottom), strokeWidth = 1.dp.toPx())
                if (bin.status != DayStatus.UNAVAILABLE) {
                    val p = Offset(x(i), y(series.value(bin.counters)))
                    drawCircle(c.glassFillStrong, 6.dp.toPx(), p)
                    drawCircle(series.color, 4.dp.toPx(), p)
                }
            }
            drawXLabels(bins, binSize, plot, slot, measurer, labelStyle)
        }
        Spacer(Modifier.height(10.dp))
        ChartLegend(
            entries = listOf(LegendEntry(series.label, series.color, ByteFormat.format(bins.sumOf { series.value(it.counters) }))),
            showNoData = bins.any { it.status == DayStatus.UNAVAILABLE },
            showPartial = bins.any { it.status == DayStatus.PARTIAL },
        )
    }
}
