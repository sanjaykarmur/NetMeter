package com.matrix.netmeter.ui.components

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.matrix.netmeter.ui.theme.NetMeterTheme

/**
 * The ambient "liquid" backdrop: a soft vertical gradient with three large light pools.
 * It is static (no per-frame animation, so it costs nothing while idle). On Android 12+ the
 * pools are additionally blurred with a RenderEffect; older versions use the gradients alone,
 * which are already soft.
 */
@Composable
fun LiquidBackground(modifier: Modifier = Modifier) {
    val colors = NetMeterTheme.colors
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.backgroundTop, colors.backgroundBottom))),
    ) {
        val blur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(48.dp, BlurredEdgeTreatment.Unbounded)
        } else {
            Modifier
        }
        val strength = if (colors.isDark) 0.55f else 0.45f
        Canvas(Modifier.fillMaxSize().then(blur)) {
            val w = size.width
            val h = size.height
            pool(colors.auroraA, Offset(w * 0.12f, h * 0.06f), w * 0.75f, strength)
            pool(colors.auroraB, Offset(w * 1.0f, h * 0.34f), w * 0.7f, strength * 0.85f)
            pool(colors.auroraC, Offset(w * 0.2f, h * 0.82f), w * 0.8f, strength * 0.7f)
        }
    }
}

private fun DrawScope.pool(color: Color, center: Offset, radius: Float, alpha: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            0f to color.copy(alpha = alpha),
            0.55f to color.copy(alpha = alpha * 0.35f),
            1f to Color.Transparent,
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

/**
 * Frosted glass surface: translucent fill with a light top sheen, a specular hairline that
 * fades from top to bottom, and a soft layered shadow drawn by hand (a platform elevation shadow
 * would show through the translucent fill).
 */
fun Modifier.glass(
    shape: RoundedCornerShape,
    fill: Color,
    sheen: Color,
    borderTop: Color,
    borderBottom: Color,
    shadow: Color,
    elevation: Dp = 10.dp,
): Modifier = this
    .drawBehind {
        if (shadow.alpha > 0f && elevation > 0.dp) {
            val corner = shape.topStart.toPx(size, this) + 4.dp.toPx()
            val steps = 4
            for (i in 1..steps) {
                val spread = elevation.toPx() * i / steps
                drawRoundRect(
                    color = shadow.copy(alpha = shadow.alpha / steps),
                    topLeft = Offset(-spread / 2, spread / 2),
                    size = Size(size.width + spread, size.height + spread / 2),
                    cornerRadius = CornerRadius(corner + spread / 2),
                )
            }
        }
    }
    .clip(shape)
    .background(Brush.verticalGradient(listOf(fill.compositeOver(sheen), fill)))
    .border(1.dp, Brush.verticalGradient(listOf(borderTop, borderBottom)), shape)

private fun Color.compositeOver(top: Color): Color {
    val a = top.alpha + alpha * (1 - top.alpha)
    if (a == 0f) return Color.Transparent
    return Color(
        red = (top.red * top.alpha + red * alpha * (1 - top.alpha)) / a,
        green = (top.green * top.alpha + green * alpha * (1 - top.alpha)) / a,
        blue = (top.blue * top.alpha + blue * alpha * (1 - top.alpha)) / a,
        alpha = a,
    )
}

@Composable
fun Modifier.glassSurface(
    shape: RoundedCornerShape = RoundedCornerShape(24.dp),
    strong: Boolean = false,
    elevation: Dp = 10.dp,
): Modifier {
    val c = NetMeterTheme.colors
    return glass(
        shape = shape,
        fill = if (strong) c.glassFillStrong else c.glassFill,
        sheen = c.glassHighlight,
        borderTop = c.glassBorderTop,
        borderBottom = c.glassBorderBottom,
        shadow = c.glassShadow,
        elevation = elevation,
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(24.dp),
    strong: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .glassSurface(shape, strong)
            .then(
                if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
                else Modifier,
            )
            .padding(contentPadding),
        content = content,
    )
}

/** Small translucent pill used for chips, badges and the search field. */
@Composable
fun Modifier.glassPill(selected: Boolean = false, shape: Shape = RoundedCornerShape(50)): Modifier {
    val c = NetMeterTheme.colors
    return if (selected) {
        this.clip(shape).background(c.accent)
    } else {
        this
            .clip(shape)
            .background(c.glassFill)
            .border(1.dp, Brush.verticalGradient(listOf(c.glassBorderTop, c.glassBorderBottom)), shape)
    }
}
