package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Same teal and saffron as the كاشي brand, so the two apps feel like one family.
val Teal = Color(0xFF0E6E62)
val TealSoft = Color(0xFFE1EFEB)
val Saffron = Color(0xFFE39B2D)
val SaffronSoft = Color(0xFFFBEFD9)
val Ink = Color(0xFF0F2523)
val Paper = Color(0xFFF5F7F4)

val ProfitGreen = Color(0xFF1B7F3B)
val LossRed = Color(0xFFC62828)
val ExpenseOrange = Color(0xFFC25E00)
val SalaryBlue = Color(0xFF1F5FA8)
val WarnAmber = Color(0xFFB26A00)

private val colors = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    primaryContainer = TealSoft,
    onPrimaryContainer = Ink,
    secondary = Color(0xFF5A6B68),
    secondaryContainer = SaffronSoft,
    onSecondaryContainer = Color(0xFF4A2F00),
    tertiary = Saffron,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color.White,
    onSurfaceVariant = Color(0xFF5A6B68),
    surfaceContainer = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainerHigh = Color(0xFFFFFFFF),
    outline = Color(0xFFB7C3BF),
    outlineVariant = Color(0xFFDCE3DF),
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun RestaurantTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, shapes = shapes, content = content)
}
