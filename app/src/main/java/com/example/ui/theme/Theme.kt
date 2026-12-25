package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AuroDarkColorScheme = darkColorScheme(
    primary = AuroAmber,
    onPrimary = AuroOnAmber,
    primaryContainer = AuroAmberSoft,
    onPrimaryContainer = AuroAmber,
    secondary = AuroSky,
    onSecondary = AuroOnAmber,
    secondaryContainer = AuroSkySoft,
    onSecondaryContainer = AuroSky,
    tertiary = AuroSuccess,
    onTertiary = AuroOnAmber,
    background = AuroBg,
    onBackground = AuroText,
    surface = AuroPanel,
    onSurface = AuroText,
    surfaceVariant = AuroPanelVariant,
    onSurfaceVariant = AuroMuted,
    outline = AuroBorder,
    outlineVariant = AuroBorder.copy(alpha = 0.6f),
    error = AuroDanger,
    onError = AuroText,
    errorContainer = AuroDangerSoft,
    onErrorContainer = AuroDangerText
)

val AuroShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AuroDesignTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AuroDarkColorScheme,
        typography = AuroTypography,
        shapes = AuroShapes,
        content = content
    )
}
