package com.gymtracker.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object GymTrackerColors {
    val background = Color(0xFF101214)
    val surface = Color(0xFF1B1F22)
    val elevatedSurface = Color(0xFF292F32)
    val primaryText = Color(0xFFF4F6F2)
    val secondaryText = Color(0xFF929B9D)
    val mutedText = Color(0xFF687174)
    val accent = Color(0xFFD9FF38)
    val success = Color(0xFF80D65A)
    val warning = Color(0xFFF5B942)
    val error = Color(0xFFF16D6D)
    val divider = Color(0xFF303638)
}

private val DarkColorScheme = darkColorScheme(
    primary = GymTrackerColors.accent,
    onPrimary = Color(0xFF171A12),
    primaryContainer = Color(0xFF343D20),
    onPrimaryContainer = GymTrackerColors.primaryText,
    secondary = GymTrackerColors.secondaryText,
    onSecondary = GymTrackerColors.background,
    background = GymTrackerColors.background,
    onBackground = GymTrackerColors.primaryText,
    surface = GymTrackerColors.surface,
    onSurface = GymTrackerColors.primaryText,
    surfaceVariant = GymTrackerColors.elevatedSurface,
    onSurfaceVariant = GymTrackerColors.secondaryText,
    outline = GymTrackerColors.divider,
    error = GymTrackerColors.error,
    onError = Color(0xFF261010),
)

private val AppTypography = Typography().let { defaults ->
    defaults.copy(
        headlineMedium = defaults.headlineMedium.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold),
        headlineSmall = defaults.headlineSmall.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
        titleLarge = defaults.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
        titleMedium = defaults.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
        titleSmall = defaults.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
        bodyLarge = defaults.bodyLarge.copy(fontSize = 16.sp),
        bodyMedium = defaults.bodyMedium.copy(fontSize = 14.sp),
        labelLarge = defaults.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
        labelMedium = defaults.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
)

@Composable
fun GymTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
