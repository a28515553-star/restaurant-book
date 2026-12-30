package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

/** Light, dark, or follow the phone. Kept in settings; Compose state so the switch is instant. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

var themeMode by mutableStateOf(ThemeMode.SYSTEM)

/** Whether the dark palette is showing now; set by [RestaurantTheme]. */
var darkActive by mutableStateOf(false)
    private set

private fun pick(light: Long, dark: Long) = Color(if (darkActive) dark else light)

// «حِسبة» identity: warm terracotta and olive on a cream page (and a warm charcoal one at night).
// At night the accent is a calm muted teal instead of orange, which is hard on the eyes in the dark.
val Terracotta get() = pick(0xFFD35400, 0xFF4E8079)
val TerracottaSoft get() = pick(0xFFFBE6D6, 0xFF1E2F2D)
val Olive get() = pick(0xFF2E6B3E, 0xFF8FC79C)
val OliveDeep get() = pick(0xFF214E2B, 0xFFB5DDBE)
val OliveSoft get() = pick(0xFFE3EEE2, 0xFF203A27)
val Brass get() = pick(0xFFB8892B, 0xFFD9B25A)
val BrassSoft get() = pick(0xFFF8EED3, 0xFF3A3016)
val Ink get() = pick(0xFF2B211B, 0xFFF3EBE1)
val Paper get() = pick(0xFFFBF9F4, 0xFF15110E)
val Ivory get() = pick(0xFFFFFDF9, 0xFF221C17)
val Cream get() = pick(0xFFF4EEE2, 0xFF2E2620)

/** Bright profit green for big numbers and charts; [ProfitGreen] for small text. */
val ProfitBright get() = pick(0xFF27AE60, 0xFF3FD47F)
val ProfitGreen get() = pick(0xFF1E8E4E, 0xFF4CD07D)
val LossRed get() = pick(0xFFC0392B, 0xFFEF6A5B)
val ExpenseRed get() = pick(0xFFC0392B, 0xFFEF6A5B)
val SalaryBlue get() = pick(0xFF2F5F8F, 0xFF8DB8E6)
val WarnAmber get() = pick(0xFFB26A00, 0xFFE6A84A)

private fun lightColors() = lightColorScheme(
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

private fun darkColors() = darkColorScheme(
    primary = Terracotta,
    onPrimary = Color.White,
    primaryContainer = TerracottaSoft,
    onPrimaryContainer = Color(0xFFCDE6E2),
    secondary = Olive,
    onSecondary = Color(0xFF0F2415),
    secondaryContainer = OliveSoft,
    onSecondaryContainer = OliveDeep,
    tertiary = Brass,
    tertiaryContainer = BrassSoft,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Cream,
    onSurfaceVariant = Color(0xFFBFB2A5),
    surfaceContainerLowest = Ivory,
    surfaceContainerLow = Ivory,
    surfaceContainer = Ivory,
    surfaceContainerHigh = Ivory,
    surfaceContainerHighest = Cream,
    outline = Color(0xFF6B5F55),
    outlineVariant = Color(0xFF3A322B),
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
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    darkActive = dark
    val colors = remember(dark) { if (dark) darkColors() else lightColors() }
    MaterialTheme(colorScheme = colors, shapes = shapes, typography = typography, content = content)
}
