package com.ibrahim.restaurantbook.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.DecimalFormat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val arabic: Locale = Locale.forLanguageTag("ar")

/**
 * Arabic-Indic digits (١٢٣) on screen by default; Settings can switch back to 123.
 * Compose state, so every amount on screen changes as soon as it is toggled.
 */
var arabicDigits by mutableStateOf(true)

const val CURRENCY = "ر.س"

/** 0–9 to ٠–٩ (and the decimal point to ٫) when [arabicDigits] is on. */
fun String.localDigits(): String = if (!arabicDigits) this else buildString {
    for (ch in this@localDigits) {
        append(
            when (ch) {
                in '0'..'9' -> '٠' + (ch - '0')
                '.' -> '٫'
                else -> ch
            },
        )
    }
}

private val amountFormat = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))
private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", arabic)
private val dayFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", arabic)
private val shortDayFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", arabic)

fun formatAmount(value: Double): String = amountFormat.format(value).localDigits()

/** e.g. "+١٨,٤٥٠ ر.س" with [signed], or "٢,٣٤٠ ر.س". */
fun formatMoney(value: Double, signed: Boolean = false): String {
    val sign = when {
        !signed || value == 0.0 -> ""
        value > 0 -> "+"
        else -> "-"
    }
    val shown = if (signed) kotlin.math.abs(value) else value
    return "$sign${formatAmount(shown)} $CURRENCY"
}

fun formatPercent(value: Double): String = "%.1f".format(Locale.US, value).localDigits() + "٪"

fun formatMonth(month: YearMonth): String = month.format(monthFormat).localDigits()

fun formatDay(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(dayFormat).localDigits()

fun formatDate(date: LocalDate): String = date.format(shortDayFormat).localDigits()

/** Accepts Arabic-Indic digits and separators as typed on Arabic keyboards. */
fun parseAmount(text: String): Double? {
    val normalized = buildString {
        for (ch in text.trim()) {
            append(
                when (ch) {
                    in '٠'..'٩' -> '0' + (ch - '٠')
                    in '۰'..'۹' -> '0' + (ch - '۰')
                    '٫' -> '.'
                    '٬', ',', ' ' -> null
                    else -> ch
                } ?: continue
            )
        }
    }
    return normalized.toDoubleOrNull()?.takeIf { it > 0 }
}

fun Double.toInputText(): String =
    if (this % 1.0 == 0.0) toLong().toString() else toString()

const val HIDDEN_AMOUNT = "••••"

/** Advances show with a minus sign, e.g. −300. */
fun formatSigned(value: Double): String =
    if (value < 0) "−" + formatAmount(-value) else formatAmount(value)

fun formatQuantity(value: Double, unit: String): String =
    if (unit.isBlank()) formatAmount(value) else "${formatAmount(value)} $unit"

fun daysUntil(epochDay: Long): Long = epochDay - LocalDate.now().toEpochDay()

fun formatDateShort(epochDay: Long): String = formatDate(LocalDate.ofEpochDay(epochDay))

/** Arabic-Indic and Persian digits to 0–9, so a PIN typed on any keyboard matches. */
fun String.toAsciiDigits(): String = map { ch ->
    when (ch) {
        in '٠'..'٩' -> '0' + (ch - '٠')
        in '۰'..'۹' -> '0' + (ch - '۰')
        else -> ch
    }
}.joinToString("")
