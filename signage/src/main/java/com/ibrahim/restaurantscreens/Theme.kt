package com.ibrahim.restaurantscreens

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// The same teal and saffron as دفتر المطعم.
val Teal = Color(0xFF0E6E62)
val TealSoft = Color(0xFFE1EFEB)
val Saffron = Color(0xFFE39B2D)
val Ink = Color(0xFF0F2523)
val Paper = Color(0xFFF5F7F4)
val Online = Color(0xFF1B7F3B)
val Offline = Color(0xFFC62828)

private val colors = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    primaryContainer = TealSoft,
    onPrimaryContainer = Ink,
    secondary = Color(0xFF5A6B68),
    tertiary = Saffron,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color.White,
    onSurfaceVariant = Color(0xFF5A6B68),
    surfaceContainer = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Color(0xFFB7C3BF),
    outlineVariant = Color(0xFFDCE3DF),
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun ScreensTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, shapes = shapes) {
        // Always right-to-left, even when the device language is not Arabic.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
    }
}
