package com.matrix.netmeter.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.matrix.netmeter.R
import com.matrix.netmeter.ui.theme.NetMeterTheme
import com.matrix.netmeter.ui.theme.TabularNumbers

/** Round glass icon button used in headers. */
@Composable
fun GlassIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(44.dp).glassSurface(RoundedCornerShape(22.dp), elevation = 4.dp),
    ) {
        Icon(icon, contentDescription = contentDescription, tint = NetMeterTheme.colors.textPrimary, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun DetailTopBar(title: String, subtitle: String?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val c = NetMeterTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), onBack)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

enum class NoticeKind { INFO, WARNING }

@Composable
fun NoticeCard(text: String, modifier: Modifier = Modifier, kind: NoticeKind = NoticeKind.INFO) {
    val c = NetMeterTheme.colors
    val tint = if (kind == NoticeKind.WARNING) c.warning else c.accent
    Row(
        modifier
            .fillMaxWidth()
            .glassSurface(RoundedCornerShape(16.dp), elevation = 0.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            if (kind == NoticeKind.WARNING) Icons.Rounded.WarningAmber else Icons.Rounded.Info,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
    }
}

/** A labelled value; [value] null means the figure is not available (never shown as 0). */
@Composable
fun StatTile(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    swatch: androidx.compose.ui.graphics.Color? = null,
    footnote: String? = null,
) {
    val c = NetMeterTheme.colors
    Column(
        modifier
            .glassSurface(RoundedCornerShape(18.dp), elevation = 4.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (swatch != null) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(swatch))
                Spacer(Modifier.width(6.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary, maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            value ?: stringResource(R.string.value_unavailable),
            style = if (value != null) MaterialTheme.typography.titleMedium.merge(TabularNumbers) else MaterialTheme.typography.bodyMedium,
            color = if (value != null) c.textPrimary else c.textTertiary,
            maxLines = 1,
        )
        if (footnote != null) {
            Text(footnote, style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String?, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val c = NetMeterTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(28.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary, textAlign = TextAlign.Center)
        if (body != null) {
            Text(body, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, textAlign = TextAlign.Center)
        }
        action?.invoke()
    }
}

@Composable
fun CardTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null, trailing: (@Composable () -> Unit)? = null) {
    val c = NetMeterTheme.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
            }
        }
        trailing?.invoke()
    }
}
