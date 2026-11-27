package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CribbageColorScheme = darkColorScheme(
    primary = BrassBright,
    onPrimary = BrassInk,
    primaryContainer = WalnutMedium,
    onPrimaryContainer = BrassBright,
    secondary = CrimsonPeg,
    onSecondary = TextOnDark,
    secondaryContainer = CrimsonDeep,
    onSecondaryContainer = CrimsonSoft,
    tertiary = SuccessMint,
    onTertiary = BaizeDeep,
    background = BaizeDeep,
    onBackground = TextOnDark,
    surface = SurfaceGlass,
    onSurface = TextOnDark,
    surfaceVariant = SurfaceGlassElevated,
    onSurfaceVariant = TextSecondaryDark,
    outline = OutlineSubtle,
    outlineVariant = WalnutLight,
    error = ErrorCoral,
    onError = BaizeDeep
)

val CribbageShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CribbageClubTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CribbageColorScheme,
        typography = CribbageTypography,
        shapes = CribbageShapes,
        content = content
    )
}
