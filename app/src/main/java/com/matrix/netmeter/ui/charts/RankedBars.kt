package com.matrix.netmeter.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.matrix.netmeter.data.dataset.AppRow
import com.matrix.netmeter.ui.components.AppIcon
import com.matrix.netmeter.ui.format.ByteFormat
import com.matrix.netmeter.ui.theme.NetMeterTheme
import com.matrix.netmeter.ui.theme.TabularNumbers

/** Ranked horizontal bars of the highest-consuming apps, stacked by [series]. */
@Composable
fun RankedBars(
    rows: List<AppRow>,
    series: List<ChartSeries>,
    onClick: (AppRow) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NetMeterTheme.colors
    val max = rows.maxOfOrNull { it.total }?.coerceAtLeast(1) ?: 1
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (row in rows) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { onClick(row) }
                    .padding(vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(row.app.identity, 26.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        row.app.identity.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        ByteFormat.format(row.total),
                        style = MaterialTheme.typography.labelLarge.merge(TabularNumbers),
                        color = c.textPrimary,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Canvas(Modifier.fillMaxWidth().height(8.dp).padding(start = 36.dp)) {
                    val gap = 2.dp.toPx()
                    var x = 0f
                    val values = series.map { it.value(row.counters) }
                    val last = values.indexOfLast { it > 0 }
                    values.forEachIndexed { i, v ->
                        if (v <= 0) return@forEachIndexed
                        val w = (size.width * v / max).coerceAtLeast(2f)
                        drawRoundRect(
                            color = series[i].color,
                            topLeft = Offset(x, 0f),
                            size = Size(w, size.height),
                            cornerRadius = CornerRadius(if (i == last) 4.dp.toPx() else 1.dp.toPx()),
                        )
                        x += w + gap
                    }
                }
            }
        }
    }
}
