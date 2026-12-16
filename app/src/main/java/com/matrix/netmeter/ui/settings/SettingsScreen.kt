package com.matrix.netmeter.ui.settings

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.matrix.netmeter.BuildConfig
import com.matrix.netmeter.R
import com.matrix.netmeter.data.access.UsageAccess
import com.matrix.netmeter.ui.MainViewModel
import com.matrix.netmeter.ui.components.CardTitle
import com.matrix.netmeter.ui.components.DetailTopBar
import com.matrix.netmeter.ui.components.GlassCard
import com.matrix.netmeter.ui.components.NoticeCard
import com.matrix.netmeter.ui.components.NoticeKind
import com.matrix.netmeter.ui.format.DayFormat
import com.matrix.netmeter.ui.theme.NetMeterTheme
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val c = NetMeterTheme.colors
    val context = LocalContext.current
    val dataset by viewModel.dataset.collectAsStateWithLifecycle()
    val granted by viewModel.accessGranted.collectAsStateWithLifecycle()
    val archiveEnabled by viewModel.archiveEnabled.collectAsStateWithLifecycle()
    val stats by viewModel.archiveStats.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var settingsFailed by remember { mutableStateOf(false) }
    var showLicense by rememberSaveable { mutableStateOf(false) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxSize()) {
        DetailTopBar(stringResource(R.string.settings_title), null, onBack, Modifier.statusBarsPadding())
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navBottom + 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    CardTitle(stringResource(R.string.settings_access))
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_usage_access), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                            Text(
                                stringResource(if (granted) R.string.settings_granted else R.string.settings_not_granted),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (granted) c.positive else c.warning,
                            )
                        }
                        FilledTonalButton(
                            onClick = { settingsFailed = !UsageAccess.openSettings(context) },
                            shape = RoundedCornerShape(14.dp),
                        ) { Text(stringResource(R.string.settings_manage)) }
                    }
                    if (settingsFailed) {
                        Spacer(Modifier.height(8.dp))
                        NoticeCard(stringResource(R.string.settings_unavailable), kind = NoticeKind.WARNING)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.settings_package_visibility), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                    Text(stringResource(R.string.settings_package_visibility_body), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    CardTitle(stringResource(R.string.settings_coverage))
                    Spacer(Modifier.height(8.dp))
                    val ds = dataset
                    val liveStart = ds?.coverage?.liveStartDay
                    InfoRow(
                        stringResource(R.string.settings_android_history),
                        liveStart?.let { DayFormat.long(it) } ?: stringResource(R.string.history_unavailable),
                    )
                    ds?.typicalBucketMillis?.let { InfoRow(stringResource(R.string.settings_bucket), duration(it)) }
                    ds?.generatedAt?.let { at ->
                        val text = remember(at) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at)) }
                        InfoRow(stringResource(R.string.settings_last_read), text)
                    }
                    val s = stats
                    InfoRow(
                        stringResource(R.string.settings_archive_days),
                        if (s == null || s.days == 0 || s.firstDay == null || s.lastDay == null) {
                            stringResource(R.string.settings_archive_none)
                        } else {
                            "${s.days} · " + stringResource(R.string.settings_archive_range, DayFormat.medium(s.firstDay), DayFormat.medium(s.lastDay))
                        },
                    )
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.settings_archive_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = c.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = archiveEnabled,
                            onCheckedChange = viewModel::setArchiveEnabled,
                            colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.settings_archive_body), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    if ((stats?.days ?: 0) > 0) {
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = { confirmDelete = true }, shape = RoundedCornerShape(14.dp)) {
                            Text(stringResource(R.string.settings_archive_delete), color = c.warning)
                        }
                    }
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    CardTitle(stringResource(R.string.settings_privacy))
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.settings_privacy_body), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    CardTitle(stringResource(R.string.settings_how))
                    listOf(R.string.settings_how_source, R.string.settings_how_days, R.string.settings_how_state, R.string.settings_how_limits).forEach {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    CardTitle(stringResource(R.string.settings_about))
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                    Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    Text(stringResource(R.string.tagline), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.settings_font_license), style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                    TextButton(onClick = { showLicense = true }, contentPadding = PaddingValues(0.dp)) {
                        Text(stringResource(R.string.settings_view_license), color = c.accent)
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.settings_archive_delete_confirm_title)) },
            text = { Text(stringResource(R.string.settings_archive_delete_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.clearArchive()
                }) { Text(stringResource(R.string.settings_delete), color = c.warning) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (showLicense) {
        val text = remember {
            runCatching { context.assets.open("licenses/inter_ofl.txt").bufferedReader().use { it.readText() } }
                .getOrDefault("")
        }
        AlertDialog(
            onDismissRequest = { showLicense = false },
            title = { Text("Inter — SIL Open Font License 1.1") },
            text = {
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicense = false }) { Text(stringResource(R.string.action_close)) }
            },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val c = NetMeterTheme.colors
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
    }
}

@Composable
private fun duration(millis: Long): String {
    val minutes = millis / 60_000L
    return if (minutes >= 60 && minutes % 60 == 0L) {
        stringResource(R.string.duration_hours, (minutes / 60).toInt())
    } else {
        stringResource(R.string.duration_minutes, minutes.toInt())
    }
}
