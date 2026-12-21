package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class JarvisAccentTheme(
    val id: String,
    val displayName: String,
    val primary: Color,
    val secondary: Color,
    val glow: Color
) {
    STARK_CYAN("CYAN", "Cian Stark", CyanNeon, ElectricBlue, Color(0x5500E5FF)),
    ELECTRIC_BLUE("BLUE", "Albastru Electric", ElectricAzure, ElectricAzureSecondary, Color(0x55448AFF)),
    REACTOR_EMERALD("EMERALD", "Verde Reactor", ReactorEmerald, ReactorEmeraldSecondary, Color(0x5500E676)),
    QUANTUM_VIOLET("VIOLET", "Violet Cuantic", QuantumViolet, QuantumVioletSecondary, Color(0x55B388FF));

    companion object {
        fun fromId(id: String): JarvisAccentTheme =
            entries.firstOrNull { it.id == id } ?: STARK_CYAN
    }
}

@Immutable
data class JarvisExtendedColors(
    val accent: Color,
    val accentSecondary: Color,
    val accentGlow: Color,
    val glassSurface: Color,
    val glassSurfaceSubtle: Color,
    val glassBorder: Color,
    val glassBorderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val statusOnline: Color,
    val statusWarning: Color,
    val statusError: Color,
    val backdropTop: Color,
    val backdropBottom: Color
)

val LocalJarvisColors = staticCompositionLocalOf {
    JarvisExtendedColors(
        accent = CyanNeon,
        accentSecondary = ElectricBlue,
        accentGlow = CyanGlow,
        glassSurface = GlassPanelBg,
        glassSurfaceSubtle = GlassPanelBgSubtle,
        glassBorder = CyanNeon.copy(alpha = 0.22f),
        glassBorderStrong = CyanNeon.copy(alpha = 0.55f),
        textPrimary = IceWhite,
        textSecondary = SlateMuted,
        textMuted = SlateSubtle,
        statusOnline = StatusEmerald,
        statusWarning = StatusAmber,
        statusError = StatusCrimson,
        backdropTop = DeepNavy,
        backdropBottom = ObsidianBlack
    )
}

val JarvisShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun JarvisTheme(
    accentTheme: JarvisAccentTheme = JarvisAccentTheme.STARK_CYAN,
    content: @Composable () -> Unit
) {
    val extendedColors = JarvisExtendedColors(
        accent = accentTheme.primary,
        accentSecondary = accentTheme.secondary,
        accentGlow = accentTheme.glow,
        glassSurface = GlassPanelBg,
        glassSurfaceSubtle = GlassPanelBgSubtle,
        glassBorder = accentTheme.primary.copy(alpha = 0.22f),
        glassBorderStrong = accentTheme.primary.copy(alpha = 0.58f),
        textPrimary = IceWhite,
        textSecondary = SlateMuted,
        textMuted = SlateSubtle,
        statusOnline = StatusEmerald,
        statusWarning = StatusAmber,
        statusError = StatusCrimson,
        backdropTop = DeepNavy,
        backdropBottom = ObsidianBlack
    )

    val colorScheme = darkColorScheme(
        primary = accentTheme.primary,
        onPrimary = ObsidianBlack,
        primaryContainer = accentTheme.primary.copy(alpha = 0.18f),
        onPrimaryContainer = IceWhite,
        secondary = accentTheme.secondary,
        onSecondary = IceWhite,
        secondaryContainer = accentTheme.secondary.copy(alpha = 0.20f),
        onSecondaryContainer = IceWhite,
        tertiary = CyanSoft,
        onTertiary = ObsidianBlack,
        background = ObsidianBlack,
        onBackground = IceWhite,
        surface = DeepNavy,
        onSurface = IceWhite,
        surfaceVariant = NavySurface,
        onSurfaceVariant = SlateMuted,
        surfaceContainerLowest = ObsidianBlack,
        surfaceContainerLow = DeepNavy,
        surfaceContainer = NavySurface,
        surfaceContainerHigh = NavySurfaceElevated,
        surfaceContainerHighest = Color(0xFF142A4F),
        outline = accentTheme.primary.copy(alpha = 0.30f),
        outlineVariant = Color(0xFF1C3252),
        error = StatusCrimson,
        onError = ObsidianBlack,
        errorContainer = StatusCrimson.copy(alpha = 0.18f),
        onErrorContainer = Color(0xFFFFD6D6)
    )

    CompositionLocalProvider(LocalJarvisColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JarvisTypography,
            shapes = JarvisShapes,
            content = content
        )
    }
}

object JarvisTokens {
    val colors: JarvisExtendedColors
        @Composable get() = LocalJarvisColors.current
}
