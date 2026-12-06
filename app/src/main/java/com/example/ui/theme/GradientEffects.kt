package com.example.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class ApexAccentSpec(
    val gradientColors: List<Color>,
    val flowingGradientEnabled: Boolean,
    val isDark: Boolean,
    val glowPrimary: Color,
    val glowSecondary: Color
)

val LocalApexAccent = staticCompositionLocalOf {
    ApexAccentSpec(
        gradientColors = listOf(NeonCyan, NeonMagenta, NeonLime, NeonCyan),
        flowingGradientEnabled = true,
        isDark = true,
        glowPrimary = NeonCyan,
        glowSecondary = NeonMagenta
    )
}

@Composable
fun rememberFlowingGradientBrush(
    alpha: Float = 1f,
    vertical: Boolean = false
): Brush {
    val spec = LocalApexAccent.current
    val baseColors = spec.gradientColors.map { it.copy(alpha = it.alpha * alpha) }

    if (!spec.flowingGradientEnabled || baseColors.size < 2) {
        val solid = baseColors.firstOrNull() ?: NeonCyan
        val secondary = baseColors.getOrElse(1) { solid }
        return if (vertical) {
            Brush.verticalGradient(listOf(solid, secondary))
        } else {
            Brush.horizontalGradient(listOf(solid, secondary))
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "apex_flowing_gradient")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gradient_phase"
    )

    val count = baseColors.size
    val shiftedColors = List(count) { idx ->
        val pos = (idx.toFloat() / count + phase) % 1f
        val scaled = pos * count
        val i0 = scaled.toInt() % count
        val i1 = (i0 + 1) % count
        val frac = scaled - scaled.toInt()
        lerp(baseColors[i0], baseColors[i1], frac)
    }

    val offsetSpan = 1200f
    return if (vertical) {
        Brush.linearGradient(
            colors = shiftedColors,
            start = Offset(0f, 0f),
            end = Offset(0f, offsetSpan)
        )
    } else {
        Brush.linearGradient(
            colors = shiftedColors,
            start = Offset(0f, 0f),
            end = Offset(offsetSpan, 240f)
        )
    }
}

fun Modifier.apexFlowingBorder(
    width: Dp = 1.25.dp,
    shape: Shape,
    alpha: Float = 0.85f
): Modifier = composed {
    val brush = rememberFlowingGradientBrush(alpha = alpha)
    this.border(width = width, brush = brush, shape = shape)
}

fun Modifier.apexFlowingBackground(
    shape: Shape,
    alpha: Float = 0.16f
): Modifier = composed {
    val brush = rememberFlowingGradientBrush(alpha = alpha)
    this.background(brush = brush, shape = shape)
}

@Composable
fun ProvideApexAccent(
    spec: ApexAccentSpec,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalApexAccent provides spec, content = content)
}
