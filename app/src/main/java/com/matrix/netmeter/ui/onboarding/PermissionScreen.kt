package com.matrix.netmeter.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import android.graphics.Typeface
import android.text.Spanned
import android.text.style.StyleSpan
import androidx.compose.ui.unit.dp
import com.matrix.netmeter.R
import com.matrix.netmeter.data.access.UsageAccess
import com.matrix.netmeter.ui.components.GlassCard
import com.matrix.netmeter.ui.components.NoticeCard
import com.matrix.netmeter.ui.components.NoticeKind
import com.matrix.netmeter.ui.theme.NetMeterTheme

/**
 * Explains Usage Access and sends the user to the right Settings page. The activity re-checks
 * access every time it resumes, so returning from Settings is enough; the button is a fallback.
 */
@Composable
fun PermissionScreen(
    revoked: Boolean,
    stillOff: Boolean,
    onCheckAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NetMeterTheme.colors
    val context = LocalContext.current
    var settingsFailed by remember { mutableStateOf(false) }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(c.accent, c.wifi))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.DataUsage, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(38.dp))
        }
        Text(stringResource(R.string.app_short_name), style = MaterialTheme.typography.labelLarge, color = c.accent)
        Text(stringResource(R.string.onboarding_title), style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
        Text(html(R.string.onboarding_body), style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)

        if (revoked) NoticeCard(stringResource(R.string.onboarding_revoked), kind = NoticeKind.WARNING)

        GlassCard {
            listOf(R.string.onboarding_step_1, R.string.onboarding_step_2, R.string.onboarding_step_3).forEachIndexed { index, res ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier.size(26.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${index + 1}", style = MaterialTheme.typography.labelLarge, color = c.accent)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(html(res), style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }

        Button(
            onClick = { settingsFailed = !UsageAccess.openSettings(context) },
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
        ) {
            Text(stringResource(R.string.onboarding_open_settings), style = MaterialTheme.typography.labelLarge)
        }
        TextButton(onClick = onCheckAgain, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.onboarding_check_again), color = c.accent)
        }
        if (stillOff) NoticeCard(stringResource(R.string.onboarding_still_off), kind = NoticeKind.WARNING)
        if (settingsFailed) NoticeCard(stringResource(R.string.settings_unavailable), kind = NoticeKind.WARNING)

        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.positive, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.onboarding_privacy_title), style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.onboarding_privacy_body), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.onboarding_limits), style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Reads a string resource that contains simple <b> markup, keeping the bold spans. */
@Composable
private fun html(res: Int): AnnotatedString {
    val text = LocalResources.current.getText(res)
    if (text !is Spanned) return AnnotatedString(text.toString())
    return buildAnnotatedString {
        append(text.toString())
        for (span in text.getSpans(0, text.length, StyleSpan::class.java)) {
            if (span.style and Typeface.BOLD != 0) {
                addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), text.getSpanStart(span), text.getSpanEnd(span))
            }
        }
    }
}
