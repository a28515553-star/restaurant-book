package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ibrahim.restaurantbook.R

// «حِسبة» identity: warm terracotta and olive on a cream page.
val Terracotta = Color(0xFFD35400)
val TerracottaSoft = Color(0xFFFBE6D6)
val Olive = Color(0xFF2E6B3E)
val OliveDeep = Color(0xFF214E2B)
val OliveSoft = Color(0xFFE3EEE2)
val Brass = Color(0xFFB8892B)
val BrassSoft = Color(0xFFF8EED3)
val Ink = Color(0xFF2B211B)
val Paper = Color(0xFFFBF9F4)
val Ivory = Color(0xFFFFFDF9)
val Cream = Color(0xFFF4EEE2)

/** Bright profit green for big numbers and charts; [ProfitGreen] for small text on cream. */
val ProfitBright = Color(0xFF27AE60)
val ProfitGreen = Color(0xFF1E8E4E)
val LossRed = Color(0xFFC0392B)
val ExpenseRed = Color(0xFFC0392B)
val SalaryBlue = Color(0xFF2F5F8F)
val WarnAmber = Color(0xFFB26A00)

private val colors = lightColorScheme(
    primary = Terracotta,
    onPrimary = Color.White,
    primaryContainer = TerracottaSoft,
    onPrimaryContainer = Color(0xFF4A1C00),
    secondary = Olive,
    onSecondary = Color.White,
    secondaryContainer = OliveSoft,
    onSecondaryContainer = OliveDeep,
    tertiary = Brass,
    tertiaryContainer = BrassSoft,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Cream,
    onSurfaceVariant = Color(0xFF6E6259),
    surfaceContainerLowest = Ivory,
    surfaceContainerLow = Ivory,
    surfaceContainer = Ivory,
    surfaceContainerHigh = Ivory,
    surfaceContainerHighest = Cream,
    outline = Color(0xFFC9BCAE),
    outlineVariant = Color(0xFFEAE1D4),
    error = LossRed,
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val Tajawal = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.SemiBold),
    Font(R.font.tajawal_bold, FontWeight.Bold),
    Font(R.font.tajawal_extrabold, FontWeight.ExtraBold),
)

private fun Typography.withFont(family: FontFamily): Typography {
    fun TextStyle.f() = copy(fontFamily = family)
    return copy(
        displayLarge = displayLarge.f(), displayMedium = displayMedium.f(), displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(), headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(), titleMedium = titleMedium.f(), titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f(),
    )
}

private val typography = Typography().withFont(Tajawal)

@Composable
fun RestaurantTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, shapes = shapes, typography = typography, content = content)
}
