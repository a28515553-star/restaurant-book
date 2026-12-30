package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ibrahim.restaurantbook.R
import java.time.LocalDate

/** The «حِسبة» mark: the launcher artwork on its olive tile. */
@Composable
fun AppLogo(size: Int = 36) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.3).dp))
            .background(Brush.linearGradient(listOf(Olive, OliveDeep))),
        contentAlignment = Alignment.Center,
    ) {
        // The adaptive-icon foreground keeps a wide safe margin, so draw it larger than the tile.
        Image(
            painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.requiredSize((size * 1.5).dp),
        )
    }
}

private fun String.plainArabic(): String =
    replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')

/** A small picture for a category, guessed from its name (لحوم 🥩، خضار 🥬، غاز 🔥 …). */
fun categoryEmoji(name: String): String {
    val n = name.plainArabic()
    fun has(vararg words: String) = words.any { n.contains(it.plainArabic()) }
    return when {
        name == WITHDRAWAL_LABEL -> "👤"
        has("دجاج", "دواجن", "فراخ") -> "🍗"
        has("لحم", "لحوم", "ملحمه", "غنم") -> "🥩"
        has("سمك", "اسماك", "روبيان") -> "🐟"
        has("خضار", "خضر", "فواكه", "فاكهه") -> "🥬"
        has("غاز", "اسطوان") -> "🔥"
        has("كهرب") -> "⚡"
        has("ماء", "مياه", "مويه") -> "💧"
        has("ايجار") -> "🏠"
        has("اجور", "اجره", "عمال", "يوميه", "رواتب") -> "👷"
        has("تغليف", "اكياس", "علب", "سفري") -> "📦"
        has("خبز", "مخبز", "عيش") -> "🍞"
        has("زيت") -> "🫒"
        has("رز", "ارز", "بقاله", "غذائيه", "تموين") -> "🛒"
        has("حليب", "البان", "جبن") -> "🥛"
        has("صيانه", "تصليح") -> "🔧"
        has("نظافه", "منظف") -> "🧽"
        has("بنزين", "وقود", "توصيل") -> "🛵"
        has("فول", "حمص", "بقول") -> "🫘"
        has("قهوه", "شاي", "مشروب") -> "☕"
        else -> "🧾"
    }
}

/** Category picture on a soft tile, as at the start of each expense row. */
@Composable
fun EmojiBadge(emoji: String, tint: Color = Terracotta, size: Int = 44) {
    Box(
        Modifier.size(size.dp).background(tint.copy(alpha = 0.10f), RoundedCornerShape((size * 0.32).dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, fontSize = (size * 0.45).sp)
    }
}

private val weekDayNames = listOf("السبت", "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة")

/**
 * Smooth area chart of each day's net, Saturday on the right (RTL). Points under zero
 * dip below a dashed zero line in red; today is marked in terracotta.
 */
@Composable
fun WeeklyChart(days: List<DayNet>, modifier: Modifier = Modifier) {
    val values = if (days.size == 7) days.map { it.net } else List(7) { 0.0 }
    val today = LocalDate.now()
    val todayIndex = days.indexOfFirst { it.date == today }
    val max = maxOf(values.max(), 0.0)
    val min = minOf(values.min(), 0.0)
    val span = (max - min).takeIf { it > 0 } ?: 1.0
    val lineColor = if (values.sum() >= 0) ProfitBright else LossRed

    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(120.dp).padding(vertical = 8.dp)) {
            val cell = size.width / 7f
            // Saturday (index 0) sits on the right.
            fun x(i: Int) = size.width - (i + 0.5f) * cell
            fun y(v: Double) = (size.height * (1 - (v - min) / span)).toFloat()
            val points = values.mapIndexed { i, v -> Offset(x(i), y(v)) }

            val line = Path().apply {
                moveTo(points[0].x, points[0].y)
                for (i in 1 until points.size) {
                    val p0 = points[i - 1]
                    val p1 = points[i]
                    val mid = (p0.x + p1.x) / 2
                    cubicTo(mid, p0.y, mid, p1.y, p1.x, p1.y)
                }
            }
            val zeroY = y(0.0)
            val area = Path().apply {
                addPath(line)
                lineTo(points.last().x, zeroY)
                lineTo(points.first().x, zeroY)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.32f), lineColor.copy(alpha = 0.02f))))
            if (min < 0) {
                drawLine(
                    LossRed.copy(alpha = 0.4f), Offset(0f, zeroY), Offset(size.width, zeroY),
                    strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                )
            }
            drawPath(line, lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            points.forEachIndexed { i, p ->
                val isToday = i == todayIndex
                drawCircle(Ivory, radius = if (isToday) 6.dp.toPx() else 4.dp.toPx(), center = p)
                drawCircle(
                    if (isToday) Terracotta else if (values[i] < 0) LossRed else lineColor,
                    radius = if (isToday) 4.5f.dp.toPx() else 2.5f.dp.toPx(),
                    center = p,
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            weekDayNames.forEachIndexed { i, name ->
                Text(
                    name,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (i == todayIndex) FontWeight.ExtraBold else FontWeight.Normal,
                    color = if (i == todayIndex) Terracotta else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Shows a typed amount ("2500.5") with thousands separators, keeping a trailing point. */
fun displayTypedAmount(text: String): String {
    if (text.isEmpty()) return "0".localDigits()
    val dot = text.indexOf('.')
    val whole = if (dot >= 0) text.substring(0, dot) else text
    val frac = if (dot >= 0) text.substring(dot) else ""
    val grouped = whole.toLongOrNull()?.let { java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(it) } ?: whole
    return (grouped + frac).localDigits()
}

/** Applies one keypad key to the typed amount text (digits, ".", "⌫"). */
fun typeAmountKey(current: String, key: String): String = when (key) {
    "⌫" -> current.dropLast(1)
    "." -> if (current.contains('.')) current else (current.ifEmpty { "0" } + ".")
    else -> {
        val next = if (current == "0") key else current + key
        val decimals = next.substringAfter('.', "")
        if (next.length > 9 || decimals.length > 2) current else next
    }
}

/** Large calculator-style keypad, laid out 1-2-3 left to right like every phone keypad. */
@Composable
fun AmountKeypad(onKey: (String) -> Unit) {
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf(".", "0", "⌫"))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { key ->
                        val special = key == "⌫" || key == "."
                        Surface(
                            color = if (special) Cream else Ivory,
                            shape = RoundedCornerShape(18.dp),
                            shadowElevation = 1.dp,
                            modifier = Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(18.dp)).clickable { onKey(key) },
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    when (key) {
                                        "." -> if (arabicDigits) "٫" else "."
                                        "⌫" -> "⌫"
                                        else -> key.localDigits()
                                    },
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (key == "⌫") Terracotta else Ink,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Round count badge, e.g. on the avatar for things that need attention. */
@Composable
fun CountDot(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Box(
        modifier.size(18.dp).background(LossRed, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            (if (count > 9) "9+" else count.toString()).localDigits(),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** Round badge with the first letter of the employee's name. */
@Composable
fun EmployeeAvatar(name: String, color: Color, size: Int = 48) {
    Box(
        Modifier.size(size.dp).background(color.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1).ifEmpty { "؟" },
            color = color,
            fontSize = (size * 0.42).sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

/** Employees as big squares, three to a row; the chosen one in terracotta. */
@Composable
fun EmployeePicker(names: List<String>, selected: String?, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        names.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { name ->
                    val on = name == selected
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (on) TerracottaSoft else Ivory,
                        border = androidx.compose.foundation.BorderStroke(
                            if (on) 2.dp else 1.dp,
                            if (on) Terracotta else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable { onPick(name) },
                    ) {
                        Column(
                            Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            EmployeeAvatar(name, if (on) Terracotta else SalaryBlue, size = 42)
                            Text(
                                name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (on) Terracotta else Ink,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                // Keep squares the same width on a short last row.
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
