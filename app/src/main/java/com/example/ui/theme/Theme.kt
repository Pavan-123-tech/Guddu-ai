package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val GudduDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = ObsidianBlack,
    primaryContainer = DeepViolet,
    onPrimaryContainer = SoftLavenderText,
    secondary = LuminousPurple,
    onSecondary = ObsidianBlack,
    secondaryContainer = ElevatedSlate,
    onSecondaryContainer = SoftLavenderText,
    tertiary = NeonCyan,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = SoftLavenderText,
    surface = MidnightIndigo,
    onSurface = SoftLavenderText,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = MutedSlateText,
    outline = GlassBorder,
    error = CoralError,
    onError = ObsidianBlack
)

private val GudduLightColorScheme = lightColorScheme(
    primary = DeepPurpleAccent,
    onPrimary = Color.White,
    primaryContainer = SoftLavenderCard,
    onPrimaryContainer = CharcoalText,
    secondary = DeepElectricBlue,
    onSecondary = Color.White,
    secondaryContainer = SoftLavenderCard,
    onSecondaryContainer = CharcoalText,
    tertiary = DeepElectricBlue,
    onTertiary = Color.White,
    background = FrostWhite,
    onBackground = CharcoalText,
    surface = SoftIceSurface,
    onSurface = CharcoalText,
    surfaceVariant = SoftLavenderCard,
    onSurfaceVariant = SlateSecondaryText,
    outline = LightIndigoBorder,
    error = Color(0xFFDC2626),
    onError = Color.White
)

val GudduShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun GudduAiTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) GudduDarkColorScheme else GudduLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = GudduTypography,
        shapes = GudduShapes,
        content = content
    )
}
