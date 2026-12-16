package com.matrix.netmeter.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.matrix.netmeter.R
import com.matrix.netmeter.data.apps.AppIconLoader
import com.matrix.netmeter.data.apps.AppIdentity
import com.matrix.netmeter.data.apps.AppKind
import com.matrix.netmeter.data.apps.InstallStatus
import com.matrix.netmeter.ui.theme.NetMeterTheme

val LocalIconLoader = staticCompositionLocalOf<AppIconLoader?> { null }

@Composable
fun AppIcon(identity: AppIdentity, size: Dp, modifier: Modifier = Modifier) {
    val loader = LocalIconLoader.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, identity.key, px, loader) {
        value = loader?.load(identity, px)
    }
    val shape = RoundedCornerShape(size * 0.28f)
    val current = bitmap
    if (current != null) {
        Image(bitmap = current, contentDescription = null, modifier = modifier.size(size).clip(shape))
    } else {
        val c = NetMeterTheme.colors
        val tint = when (identity.kind) {
            AppKind.REMOVED_APPS -> c.background
            AppKind.TETHERING -> c.wifi
            AppKind.ANDROID_OS -> c.download
            AppKind.UNKNOWN_UID, AppKind.ISOLATED_PROCESS -> c.textTertiary
            else -> c.accent
        }
        Box(
            modifier
                .size(size)
                .clip(shape)
                .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.28f), tint.copy(alpha = 0.12f)))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = fallbackIcon(identity.kind),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(size * 0.56f),
            )
        }
    }
}

private fun fallbackIcon(kind: AppKind): ImageVector = when (kind) {
    AppKind.ANDROID_OS -> Icons.Rounded.Android
    AppKind.REMOVED_APPS -> Icons.Rounded.DeleteSweep
    AppKind.TETHERING -> Icons.Rounded.WifiTethering
    AppKind.SHARED_UID -> Icons.Rounded.Layers
    AppKind.SDK_SANDBOX -> Icons.Rounded.Extension
    AppKind.UNKNOWN_UID, AppKind.ISOLATED_PROCESS -> Icons.Rounded.QuestionMark
    AppKind.APP -> Icons.Rounded.Apps
}

/** Status badges shown under an app's name. Text-only, never color-only. */
@Composable
fun badgesFor(identity: AppIdentity): List<String> {
    val list = ArrayList<String>(3)
    when (identity.kind) {
        AppKind.SHARED_UID -> list += stringResource(R.string.badge_shared)
        AppKind.REMOVED_APPS -> list += stringResource(R.string.badge_combined)
        AppKind.UNKNOWN_UID, AppKind.ISOLATED_PROCESS -> list += stringResource(R.string.badge_not_identified)
        AppKind.SDK_SANDBOX -> list += stringResource(R.string.badge_sdk)
        else -> Unit
    }
    when (identity.status) {
        InstallStatus.UNINSTALLED_RETAINED -> {
            list += stringResource(R.string.badge_uninstalled)
            list += stringResource(R.string.badge_data_kept)
        }
        InstallStatus.UNINSTALLED_RECORDED -> {
            list += stringResource(R.string.badge_uninstalled)
            list += stringResource(R.string.badge_recorded)
        }
        else -> Unit
    }
    if (identity.isSystem && identity.kind != AppKind.ANDROID_OS) list += stringResource(R.string.badge_system)
    return list
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier, color: Color = NetMeterTheme.colors.textSecondary) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
