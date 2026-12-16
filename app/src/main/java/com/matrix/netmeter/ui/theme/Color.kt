package com.matrix.netmeter.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * NetMeter's own tokens on top of Material 3.
 *
 * Series colors come from a validated categorical palette (colorblind separation and
 * normal-vision separation checked per pair, separately for the light and dark surfaces);
 * light-mode series are below 3:1 contrast on the glass surface, so every chart also shows its
 * values as text.
 */
@Immutable
data class NetMeterColors(
    val isDark: Boolean,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val auroraA: Color,
    val auroraB: Color,
    val auroraC: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassHighlight: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val glassShadow: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val onAccent: Color,
    val gridline: Color,
    val baseline: Color,
    val noDataInk: Color,
    val wifi: Color,
    val mobile: Color,
    val download: Color,
    val upload: Color,
    val foreground: Color,
    val background: Color,
    val warning: Color,
    val positive: Color,
)

val LightNetMeterColors = NetMeterColors(
    isDark = false,
    backgroundTop = Color(0xFFF1F3FC),
    backgroundBottom = Color(0xFFE7EAF7),
    auroraA = Color(0xFF8B93F8),
    auroraB = Color(0xFF6EE3F5),
    auroraC = Color(0xFFF5A3CF),
    glassFill = Color(0x9EFFFFFF),
    glassFillStrong = Color(0xDDF8F9FF),
    glassHighlight = Color(0x66FFFFFF),
    glassBorderTop = Color(0xE6FFFFFF),
    glassBorderBottom = Color(0x40FFFFFF),
    glassShadow = Color(0x1A1E1B4B),
    textPrimary = Color(0xFF141729),
    textSecondary = Color(0xFF555A72),
    textTertiary = Color(0xFF80869F),
    accent = Color(0xFF4F46E5),
    onAccent = Color.White,
    gridline = Color(0x1F141729),
    baseline = Color(0x47141729),
    noDataInk = Color(0x52555A72),
    wifi = Color(0xFF257DE0),
    mobile = Color(0xFFF47230),
    download = Color(0xFF00B894),
    upload = Color(0xFF6A4CE2),
    foreground = Color(0xFFF2A600),
    background = Color(0xFFEE7FAC),
    warning = Color(0xFFB45309),
    positive = Color(0xFF15803D),
)

val DarkNetMeterColors = NetMeterColors(
    isDark = true,
    backgroundTop = Color(0xFF070A18),
    backgroundBottom = Color(0xFF0D1128),
    auroraA = Color(0xFF4F46E5),
    auroraB = Color(0xFF0E7490),
    auroraC = Color(0xFF9D174D),
    glassFill = Color(0x14FFFFFF),
    glassFillStrong = Color(0xE6151A33),
    glassHighlight = Color(0x14FFFFFF),
    glassBorderTop = Color(0x38FFFFFF),
    glassBorderBottom = Color(0x0AFFFFFF),
    glassShadow = Color(0x66000000),
    textPrimary = Color(0xFFEEF0FA),
    textSecondary = Color(0xFFA6ABC6),
    textTertiary = Color(0xFF737896),
    accent = Color(0xFF8B93F8),
    onAccent = Color(0xFF0B0E1F),
    gridline = Color(0x1FFFFFFF),
    baseline = Color(0x40FFFFFF),
    noDataInk = Color(0x47A6ABC6),
    wifi = Color(0xFF338CED),
    mobile = Color(0xFFE76624),
    download = Color(0xFF00A888),
    upload = Color(0xFF9887EF),
    foreground = Color(0xFFD28E05),
    background = Color(0xFFE24D8B),
    warning = Color(0xFFFBBF24),
    positive = Color(0xFF4ADE80),
)

val LocalNetMeterColors = staticCompositionLocalOf { LightNetMeterColors }
