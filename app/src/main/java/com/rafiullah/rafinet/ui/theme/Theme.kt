package com.rafiullah.rafinet.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.rafiullah.rafinet.core.model.ThemeMode

@Immutable
data class RafiNetExtendedColors(
    val isLight: Boolean,
    val auroraBaseTop: Color,
    val auroraBaseBottom: Color,
    val auroraBlobSky: Color,
    val auroraBlobLilac: Color,
    val auroraBlobMint: Color,
    val auroraBlobRose: Color,
    val auroraBlobAlpha: Float,
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val glassShadow: Color,
    val brandGradient: List<Color>,
    val orbConnectedGradient: List<Color>,
    val orbDisconnectedGradient: List<Color>,
    val statTimeGradient: List<Color>,
    val statDownloadGradient: List<Color>,
    val statUploadGradient: List<Color>,
    val statusProtected: Color,
    val statusConnecting: Color,
    val statusBlocked: Color,
    val statusFailed: Color,
    val statusNeutral: Color,
    val navBarSurface: Color,
    val navBarIndicator: Color,
    val navBarShadow: Color
)

private val LightExtendedColors = RafiNetExtendedColors(
    isLight = true,
    auroraBaseTop = Color(0xFFE8F2FF),
    auroraBaseBottom = Color(0xFFD6E4FF),
    auroraBlobSky = Color(0xFF38BDF8),
    auroraBlobLilac = Color(0xFF818CF8),
    auroraBlobMint = Color(0xFF34D399),
    auroraBlobRose = Color(0xFFF472B6),
    auroraBlobAlpha = 0.45f,
    glassSurface = Color(0xDDFFFFFF),
    glassSurfaceStrong = Color(0xF2FFFFFF),
    glassBorderTop = Color(0xFFFFFFFF),
    glassBorderBottom = Color(0xFF93C5FD),
    glassShadow = Color(0xFF1D4ED8).copy(alpha = 0.22f),
    brandGradient = listOf(Color(0xFF06B6D4), Color(0xFF2563EB), Color(0xFF7C3AED)),
    orbConnectedGradient = listOf(Color(0xFF059669), Color(0xFF0284C7)),
    orbDisconnectedGradient = listOf(Color(0xFFFFFFFF), Color(0xFFE2E8F0)),
    statTimeGradient = listOf(Color(0xFF4338CA), Color(0xFF6D28D9)),
    statDownloadGradient = listOf(Color(0xFF0369A1), Color(0xFF1D4ED8)),
    statUploadGradient = listOf(Color(0xFFBE185D), Color(0xFF7C3AED)),
    statusProtected = Color(0xFF059669),
    statusConnecting = Color(0xFFD97706),
    statusBlocked = Color(0xFFEA580C),
    statusFailed = Color(0xFFDC2626),
    statusNeutral = Color(0xFF64748B),
    navBarSurface = Color(0xEBFFAFFFF),
    navBarIndicator = Color(0xFF2563EB).copy(alpha = 0.16f),
    navBarShadow = Color(0xFF1D4ED8).copy(alpha = 0.22f)
)

private val DarkExtendedColors = RafiNetExtendedColors(
    isLight = false,
    auroraBaseTop = Color(0xFF030712),
    auroraBaseBottom = Color(0xFF0A0F1D),
    auroraBlobSky = Color(0xFF06B6D4),
    auroraBlobLilac = Color(0xFF7C3AED),
    auroraBlobMint = Color(0xFF10B981),
    auroraBlobRose = Color(0xFFEC4899),
    auroraBlobAlpha = 0.35f,
    glassSurface = Color(0xD90F172A),
    glassSurfaceStrong = Color(0xEB1E293B),
    glassBorderTop = Color(0x4D38BDF8),
    glassBorderBottom = Color(0x1AFFFFFF),
    glassShadow = Color(0xFF000000).copy(alpha = 0.65f),
    brandGradient = listOf(Color(0xFF22D3EE), Color(0xFF3B82F6), Color(0xFF8B5CF6)),
    orbConnectedGradient = listOf(Color(0xFF10B981), Color(0xFF06B6D4)),
    orbDisconnectedGradient = listOf(Color(0xFF1E293B), Color(0xFF0F172A)),
    statTimeGradient = listOf(Color(0xFF3730A3), Color(0xFF5B21B6)),
    statDownloadGradient = listOf(Color(0xFF0369A1), Color(0xFF1E40AF)),
    statUploadGradient = listOf(Color(0xFF9D174D), Color(0xFF6D28D9)),
    statusProtected = Color(0xFF34D399),
    statusConnecting = Color(0xFFFBBF24),
    statusBlocked = Color(0xFFFB923C),
    statusFailed = Color(0xFFFB7185),
    statusNeutral = Color(0xFF94A3B8),
    navBarSurface = Color(0xEE0B132B),
    navBarIndicator = Color(0xFF38BDF8).copy(alpha = 0.25f),
    navBarShadow = Color(0xFF000000).copy(alpha = 0.55f)
)

val LocalRafiNetColors = staticCompositionLocalOf { DarkExtendedColors }

object RafiNetTheme {
    val colors: RafiNetExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalRafiNetColors.current
}

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    secondary = DarkSecondary,
    tertiary = DarkSuccess,
    background = DarkBackground,
    surface = DarkSurface,
    surfaceVariant = DarkSurfaceVariant,
    surfaceContainer = DarkElevatedCard,
    surfaceContainerHigh = DarkSurfaceVariant,
    onPrimary = Color(0xFF04101D),
    onSecondary = Color.White,
    onBackground = DarkOnSurface,
    onSurface = DarkOnSurface,
    onSurfaceVariant = DarkMuted,
    error = DarkError,
    outline = DarkOutline,
    outlineVariant = DarkOutline
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    secondary = LightSecondary,
    tertiary = LightSuccess,
    background = LightBackground,
    surface = LightSurface,
    surfaceVariant = LightSurfaceVariant,
    surfaceContainer = LightElevatedCard,
    surfaceContainerHigh = LightSurfaceVariant,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = LightOnSurface,
    onSurface = LightOnSurface,
    onSurfaceVariant = LightMuted,
    error = LightError,
    outline = LightOutline,
    outlineVariant = LightOutline
)

@Composable
fun RafiNetTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalRafiNetColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
