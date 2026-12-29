package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkSportsColorScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = BgMain,
    primaryContainer = AccentCyanDeep,
    onPrimaryContainer = TextPrimary,
    secondary = FavoriteGreen,
    onSecondary = BgMain,
    secondaryContainer = FavoriteGreenBg,
    onSecondaryContainer = FavoriteGreen,
    tertiary = AccentBlue,
    onTertiary = TextPrimary,
    background = BgMain,
    onBackground = TextPrimary,
    surface = BgCardDark,
    onSurface = TextPrimary,
    surfaceVariant = BgCard,
    onSurfaceVariant = TextSecondary,
    outline = BorderSlate,
    outlineVariant = BarTrack,
    error = LossRed,
    onError = TextPrimary
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun PredicSportTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkSportsColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
