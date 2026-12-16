package com.matrix.netmeter.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.matrix.netmeter.ui.theme.NetMeterTheme
import androidx.compose.material3.MaterialTheme

/**
 * Glass segmented control whose indicator follows [position] continuously (pass the pager's
 * current page + offset fraction so it slides with the swipe).
 */
@Composable
fun GlassSegmentedTabs(
    titles: List<String>,
    selectedIndex: Int,
    /** Indicator position in tabs (fractional while swiping); read during layout only. */
    position: () -> Float,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NetMeterTheme.colors
    val shape = RoundedCornerShape(50)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(46.dp)
            .glassSurface(RoundedCornerShape(23.dp), elevation = 6.dp)
            .padding(4.dp),
    ) {
        val segment = maxWidth / titles.size
        Box(
            Modifier
                .offset {
                    val p = position().coerceIn(0f, (titles.size - 1).toFloat())
                    IntOffset((segment.toPx() * p).roundToInt(), 0)
                }
                .width(segment)
                .fillMaxHeight()
                .shadow(6.dp, shape, ambientColor = c.accent, spotColor = c.accent)
                .clip(shape)
                .background(c.accent),
        )
        Row(Modifier.fillMaxSize().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            titles.forEachIndexed { index, title ->
                val selected = index == selectedIndex
                val color by animateColorAsState(if (selected) c.onAccent else c.textSecondary, label = "tabText")
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
    }
}
