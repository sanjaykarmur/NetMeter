package com.matrix.netmeter.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/**
 * Follows the system light/dark setting. The activity is recreated by Android when the system
 * theme changes and every color is read from the theme, so no restart is ever needed.
 */
@Composable
fun NetMeterTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkNetMeterColors else LightNetMeterColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            secondary = colors.wifi,
            background = colors.backgroundTop,
            onBackground = colors.textPrimary,
            surface = colors.glassFillStrong,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.glassFill,
            onSurfaceVariant = colors.textSecondary,
            surfaceContainerHigh = colors.glassFillStrong,
            surfaceContainerHighest = colors.glassFillStrong,
            outline = colors.baseline,
            outlineVariant = colors.gridline,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            secondary = colors.wifi,
            background = colors.backgroundTop,
            onBackground = colors.textPrimary,
            surface = colors.glassFillStrong,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.glassFill,
            onSurfaceVariant = colors.textSecondary,
            surfaceContainerHigh = colors.glassFillStrong,
            surfaceContainerHighest = colors.glassFillStrong,
            outline = colors.baseline,
            outlineVariant = colors.gridline,
        )
    }
    CompositionLocalProvider(LocalNetMeterColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = NetMeterTypography, content = content)
    }
}

object NetMeterTheme {
    val colors: NetMeterColors
        @Composable @ReadOnlyComposable get() = LocalNetMeterColors.current
}
