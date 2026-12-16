package com.matrix.netmeter.ui.dashboard

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.matrix.netmeter.R
import com.matrix.netmeter.ui.RangePreset
import com.matrix.netmeter.ui.RangeSelection
import com.matrix.netmeter.ui.components.glassPill
import com.matrix.netmeter.ui.format.DayFormat
import com.matrix.netmeter.ui.theme.NetMeterTheme
import java.time.LocalDate

private const val DAY_MILLIS = 86_400_000L

@Composable
fun RangeChips(
    selection: RangeSelection,
    onPreset: (RangePreset) -> Unit,
    onCustom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val presets = listOf(
            RangePreset.TODAY to R.string.range_today,
            RangePreset.YESTERDAY to R.string.range_yesterday,
            RangePreset.LAST_7_DAYS to R.string.range_last_7,
            RangePreset.LAST_30_DAYS to R.string.range_last_30,
            RangePreset.ALL_HISTORY to R.string.range_all,
        )
        for ((preset, label) in presets) {
            RangeChip(stringResource(label), selection.preset == preset, onClick = { onPreset(preset) })
        }
        val customLabel = if (selection.preset == RangePreset.CUSTOM && selection.customStart != null) {
            DayFormat.range(selection.customStart, selection.customEnd ?: selection.customStart)
        } else {
            stringResource(R.string.range_custom)
        }
        RangeChip(customLabel, selection.preset == RangePreset.CUSTOM, onClick = onCustom, leadingCalendar = true)
    }
}

@Composable
private fun RangeChip(label: String, selected: Boolean, onClick: () -> Unit, leadingCalendar: Boolean = false) {
    val c = NetMeterTheme.colors
    Row(
        Modifier
            .height(36.dp)
            .glassPill(selected)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingCalendar) {
            Icon(
                Icons.Rounded.CalendarMonth,
                contentDescription = null,
                tint = if (selected) c.onAccent else c.textSecondary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) c.onAccent else c.textPrimary,
            maxLines = 1,
        )
    }
}

/**
 * Custom period picker. Only days between the earliest record on this device and today can be
 * chosen, so a period can neither be in the future nor before the history that exists.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomRangeDialog(
    earliestDay: Int,
    today: Int,
    initialStart: Int?,
    initialEnd: Int?,
    onDismiss: () -> Unit,
    onConfirm: (start: Int, end: Int) -> Unit,
) {
    val selectable = remember(earliestDay, today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                Math.floorDiv(utcTimeMillis, DAY_MILLIS).toInt() in earliestDay..today

            override fun isSelectableYear(year: Int): Boolean =
                year in LocalDate.ofEpochDay(earliestDay.toLong()).year..LocalDate.ofEpochDay(today.toLong()).year
        }
    }
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStart?.coerceIn(earliestDay, today)?.let { it * DAY_MILLIS },
        initialSelectedEndDateMillis = initialEnd?.coerceIn(earliestDay, today)?.let { it * DAY_MILLIS },
        initialDisplayedMonthMillis = (initialEnd ?: today) * DAY_MILLIS,
        yearRange = LocalDate.ofEpochDay(earliestDay.toLong()).year..LocalDate.ofEpochDay(today.toLong()).year,
        selectableDates = selectable,
    )
    val canApply by remember { derivedStateOf { state.selectedStartDateMillis != null } }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = canApply,
                onClick = {
                    val start = Math.floorDiv(state.selectedStartDateMillis ?: return@TextButton, DAY_MILLIS).toInt()
                    val end = state.selectedEndDateMillis?.let { Math.floorDiv(it, DAY_MILLIS).toInt() } ?: start
                    onConfirm(minOf(start, end).coerceIn(earliestDay, today), maxOf(start, end).coerceIn(earliestDay, today))
                },
            ) { Text(stringResource(R.string.action_apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(
                    stringResource(R.string.range_pick_title),
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                )
            },
            showModeToggle = false,
            modifier = Modifier.height(520.dp),
        )
        Text(
            stringResource(R.string.range_pick_hint),
            style = MaterialTheme.typography.bodySmall,
            color = NetMeterTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
    }
}
