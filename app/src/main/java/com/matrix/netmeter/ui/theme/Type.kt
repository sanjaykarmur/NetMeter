package com.matrix.netmeter.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.matrix.netmeter.R

/** Inter (SIL Open Font License 1.1), bundled so the app looks the same on every device and offline. */
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

private fun style(size: Int, weight: FontWeight, line: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = Inter,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
)

val NetMeterTypography = Typography(
    displayLarge = style(44, FontWeight.Bold, 50, -0.03),
    displayMedium = style(36, FontWeight.Bold, 42, -0.03),
    displaySmall = style(30, FontWeight.Bold, 36, -0.02),
    headlineLarge = style(28, FontWeight.Bold, 34, -0.02),
    headlineMedium = style(24, FontWeight.SemiBold, 30, -0.015),
    headlineSmall = style(20, FontWeight.SemiBold, 26, -0.01),
    titleLarge = style(19, FontWeight.SemiBold, 24, -0.01),
    titleMedium = style(16, FontWeight.SemiBold, 22, -0.005),
    titleSmall = style(14, FontWeight.SemiBold, 20),
    bodyLarge = style(16, FontWeight.Normal, 23),
    bodyMedium = style(14, FontWeight.Normal, 20),
    bodySmall = style(12, FontWeight.Normal, 16, 0.005),
    labelLarge = style(14, FontWeight.SemiBold, 20, 0.005),
    labelMedium = style(12, FontWeight.Medium, 16, 0.01),
    labelSmall = style(11, FontWeight.Medium, 14, 0.03),
)

/** Tabular figures for columns of numbers that should line up. */
val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")
