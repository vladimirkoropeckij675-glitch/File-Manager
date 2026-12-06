package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.model.AppThemePreset
import com.example.model.StyleSettings

private val NeonColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = Color(0xFF001F24),
    primaryContainer = Color(0xFF06323C),
    onPrimaryContainer = Color(0xFFA6F8FF),
    secondary = NeonMagenta,
    onSecondary = Color(0xFF2B0014),
    secondaryContainer = Color(0xFF3E0A26),
    onSecondaryContainer = Color(0xFFFFC1DF),
    tertiary = NeonLime,
    onTertiary = Color(0xFF072100),
    background = NeonObsidian,
    onBackground = NeonText,
    surface = NeonSurface,
    onSurface = NeonText,
    surfaceVariant = NeonSurfaceHigh,
    onSurfaceVariant = NeonMuted,
    outline = Color(0xFF26334D),
    outlineVariant = Color(0xFF1A2338),
    error = TermError,
    onError = Color(0xFF2B000A)
)

private val RedBlackColorScheme = darkColorScheme(
    primary = CrimsonRed,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF420612),
    onPrimaryContainer = Color(0xFFFFC5CE),
    secondary = CrimsonBright,
    onSecondary = Color(0xFF260006),
    secondaryContainer = Color(0xFF2F0D14),
    onSecondaryContainer = Color(0xFFFFD6DC),
    tertiary = Color(0xFFFF8A5B),
    onTertiary = Color(0xFF260900),
    background = PitchBlack,
    onBackground = CrimsonDarkText,
    surface = CharcoalSurface,
    onSurface = CrimsonDarkText,
    surfaceVariant = CharcoalSurfaceHigh,
    onSurfaceVariant = CrimsonDarkMuted,
    outline = Color(0xFF3D1D24),
    outlineVariant = Color(0xFF261217),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2A0000)
)

private val WhiteRedColorScheme = lightColorScheme(
    primary = LightRedPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9DF),
    onPrimaryContainer = Color(0xFF47000A),
    secondary = LightRedSecondary,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFCE4E8),
    onSecondaryContainer = Color(0xFF5C0011),
    tertiary = LightRedDeep,
    onTertiary = Color(0xFFFFFFFF),
    background = CrispWhite,
    onBackground = CrispInk,
    surface = CrispSurface,
    onSurface = CrispInk,
    surfaceVariant = CrispSurfaceVariant,
    onSurfaceVariant = CrispMuted,
    outline = Color(0xFFD9BCC2),
    outlineVariant = Color(0xFFECDBE0),
    error = Color(0xFFB00020),
    onError = Color(0xFFFFFFFF)
)

private fun buildCustomScheme(settings: StyleSettings): ColorScheme {
    val primary = Color(settings.customPrimaryHex)
    val secondary = Color(settings.customSecondaryHex)
    val onPrimary = if (primary.luminance() > 0.5f) Color(0xFF090A0F) else Color(0xFFFFFFFF)
    val onSecondary = if (secondary.luminance() > 0.5f) Color(0xFF090A0F) else Color(0xFFFFFFFF)

    return if (settings.customDarkBase) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primary.copy(alpha = 0.22f),
            onPrimaryContainer = Color(0xFFF4F7FF),
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondary.copy(alpha = 0.22f),
            onSecondaryContainer = Color(0xFFF4F7FF),
            tertiary = primary.copy(alpha = 0.85f),
            onTertiary = onPrimary,
            background = Color(0xFF08090D),
            onBackground = Color(0xFFF1F4FA),
            surface = Color(0xFF10131C),
            onSurface = Color(0xFFF1F4FA),
            surfaceVariant = Color(0xFF1A202E),
            onSurfaceVariant = Color(0xFF9AA5BA),
            outline = Color(0xFF2D3648),
            outlineVariant = Color(0xFF1E2534),
            error = TermError,
            onError = Color(0xFF2B000A)
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primary.copy(alpha = 0.16f),
            onPrimaryContainer = Color(0xFF121318),
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondary.copy(alpha = 0.16f),
            onSecondaryContainer = Color(0xFF121318),
            tertiary = secondary,
            onTertiary = onSecondary,
            background = Color(0xFFFAFBFD),
            onBackground = Color(0xFF12141A),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF12141A),
            surfaceVariant = Color(0xFFEEF1F7),
            onSurfaceVariant = Color(0xFF5B6374),
            outline = Color(0xFFCFD6E4),
            outlineVariant = Color(0xFFE3E8F2),
            error = Color(0xFFB00020),
            onError = Color(0xFFFFFFFF)
        )
    }
}

@Composable
fun ApexFilesTheme(
    styleSettings: StyleSettings,
    content: @Composable () -> Unit
) {
    val isDark = when (styleSettings.themePreset) {
        AppThemePreset.NEON -> true
        AppThemePreset.RED_BLACK -> true
        AppThemePreset.WHITE_RED -> false
        AppThemePreset.CUSTOM -> styleSettings.customDarkBase
    }

    val colorScheme = when (styleSettings.themePreset) {
        AppThemePreset.NEON -> NeonColorScheme
        AppThemePreset.RED_BLACK -> RedBlackColorScheme
        AppThemePreset.WHITE_RED -> WhiteRedColorScheme
        AppThemePreset.CUSTOM -> buildCustomScheme(styleSettings)
    }

    val gradientColors = when (styleSettings.themePreset) {
        AppThemePreset.NEON -> listOf(NeonCyan, NeonMagenta, NeonLime, Color(0xFF7B2CBF))
        AppThemePreset.RED_BLACK -> listOf(CrimsonRed, Color(0xFFFF5E3A), CrimsonDeep, Color(0xFFFF0055))
        AppThemePreset.WHITE_RED -> listOf(LightRedPrimary, LightRedSecondary, Color(0xFFFF595E), LightRedDeep)
        AppThemePreset.CUSTOM -> {
            val p = Color(styleSettings.customPrimaryHex)
            val s = Color(styleSettings.customSecondaryHex)
            listOf(p, s, Color(
                red = ((p.red + s.red) / 2f).coerceIn(0f, 1f),
                green = ((p.green + s.green) / 2f).coerceIn(0f, 1f),
                blue = ((p.blue + s.blue) / 2f).coerceIn(0f, 1f),
                alpha = 1f
            ), p)
        }
    }

    val accentSpec = ApexAccentSpec(
        gradientColors = gradientColors,
        flowingGradientEnabled = styleSettings.flowingGradientEnabled,
        isDark = isDark,
        glowPrimary = colorScheme.primary,
        glowSecondary = colorScheme.secondary
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
        }
    }

    ProvideApexAccent(spec = accentSpec) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ApexTypography,
            content = content
        )
    }
}
