package com.matrix.netmeter.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import com.matrix.netmeter.core.NetworkFilter
import com.matrix.netmeter.data.dataset.UsageDataset
import com.matrix.netmeter.ui.RangePreset
import com.matrix.netmeter.ui.RangeSelection

/** The shared date-range chips plus the custom-range dialog they open. */
@Composable
fun RangeBar(
    selection: RangeSelection,
    dataset: UsageDataset?,
    onChange: (RangeSelection) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }
    Box(modifier) {
        RangeChips(
            selection = selection,
            onPreset = { onChange(RangeSelection(it)) },
            onCustom = { if (dataset != null) showPicker = true },
        )
    }
    if (showPicker && dataset != null) {
        CustomRangeDialog(
            earliestDay = dataset.coverage.earliestDay(NetworkFilter.ALL) ?: dataset.today,
            today = dataset.today,
            initialStart = selection.customStart,
            initialEnd = selection.customEnd,
            onDismiss = { showPicker = false },
            onConfirm = { start, end ->
                onChange(RangeSelection(RangePreset.CUSTOM, start, end))
                showPicker = false
            },
        )
    }
}
