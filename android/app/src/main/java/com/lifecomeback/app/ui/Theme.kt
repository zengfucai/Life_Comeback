package com.lifecomeback.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF16324F)
val InkLight = Color(0xFF2A4D6E)
val Gold = Color(0xFFC9952C)
val GoldSoft = Color(0xFFF3E2B8)
val Cream = Color(0xFFF5F1E8)
val Paper = Color(0xFFFFFDF8)
val InkText = Color(0xFF1F2933)
val Muted = Color(0xFF6B7785)
val Positive = Color(0xFF2E7D32)
val Negative = Color(0xFFC62828)
val Divider = Color(0xFFE4DED0)

private val LightColors = lightColorScheme(
    primary = Ink,
    onPrimary = Color.White,
    primaryContainer = InkLight,
    onPrimaryContainer = Color.White,
    secondary = Gold,
    onSecondary = Color.White,
    secondaryContainer = GoldSoft,
    onSecondaryContainer = Ink,
    background = Cream,
    onBackground = InkText,
    surface = Paper,
    onSurface = InkText,
    surfaceVariant = Color(0xFFEFE9DB),
    onSurfaceVariant = Muted,
    outline = Divider,
    error = Negative
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = InkText),
    bodyMedium = TextStyle(fontSize = 14.sp, color = InkText),
    bodySmall = TextStyle(fontSize = 12.sp, color = Muted),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Muted)
)

@Composable
fun LifeComebackTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightColors, typography = AppTypography, content = content)
}