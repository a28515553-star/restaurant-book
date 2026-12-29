package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import com.ibrahim.restaurantbook.platform.VoiceParser
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.YearMonth

/** Count of things on the home screen's "تحتاج انتباهك" list, for the badge in the top bar. */
@Composable
fun rememberAttentionCount(vm: MainViewModel): Int {
    val cards by vm.healthCards.collectAsStateWithLifecycle()
    val statuses by vm.employeeStatuses.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val balances by vm.supplierBalances.collectAsStateWithLifecycle()
    return cards.count { it.needsAttention() } +
        statuses.count { !it.employee.archived && it.remaining < 0 } +
        notes.count { it.pinned && !it.done } +
        balances.count { it.owed > 0 }
}

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpen: (Screen) -> Unit,
    onVoice: () -> Unit,
    onQuick: (VoiceParser.Kind) -> Unit,
) {
    val month by vm.month.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val incomes by vm.incomes.collectAsStateWithLifecycle()
    val statuses by vm.employeeStatuses.collectAsStateWithLifecycle()
    val cards by vm.healthCards.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val hidden by vm.salariesHidden.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()
    val previous by vm.previousReport.collectAsStateWithLifecycle()
    val week by vm.week.collectAsStateWithLifecycle()
    val balances by vm.supplierBalances.collectAsStateWithLifecycle()

    val net = report.net
    val owedSuppliers = balances.filter { it.owed > 0 }
    val foodCost = report.foodCostPercent

    val isCurrentMonth = month == YearMonth.now()
    val today = LocalDate.now().toEpochDay()
    val todayNet = incomes.filter { it.date == today }.sumOf { it.amount - it.commission } -
        expenses.filter { it.date == today }.sumOf { it.amount }

    val urgentCards = cards.filter { it.needsAttention() }
    val advances = statuses.filter { !it.employee.archived && it.remaining < 0 }
    val pinned = notes.filter { it.pinned && !it.done }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HeroProfitCard(
            title = when {
                isCurrentMonth && net >= 0 -> "صافي أرباح هذا الشهر"
                isCurrentMonth -> "صافي خسارة هذا الشهر"
                net >= 0 -> "صافي أرباح ${formatMonth(month)}"
                else -> "صافي خسارة ${formatMonth(month)}"
            },
            net = net,
            previous = previous?.takeIf { it.grossIncome > 0 || it.costs > 0 }?.net,
            todayNet = if (isCurrentMonth) todayNet else null,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryCard(
                "إجمالي الدخل",
                formatMoney(report.grossIncome),
                ProfitGreen,
                "↑",
                Modifier.weight(1f),
            ) { onOpen(Screen.INCOME) }
            SummaryCard(
                "إجمالي المصروفات",
                formatMoney(if (hidden) report.costs - report.salaries else report.costs),
                ExpenseRed,
                "↓",
                Modifier.weight(1f),
            ) { onOpen(Screen.EXPENSES) }
        }

        if (isCurrentMonth) {
            AppCard(onClick = { onOpen(Screen.REPORT) }) {
                Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "أرباح الأسبوع الحالي",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        val weekNet = week.sumOf { it.net }
                        Text(
                            formatMoney(weekNet, signed = true),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (weekNet >= 0) ProfitGreen else LossRed,
                        )
                    }
                    WeeklyChart(week, Modifier.padding(top = 4.dp))
                }
            }
        }

        Button(
            onClick = onVoice,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
            modifier = Modifier.fillMaxWidth().height(64.dp),
        ) {
            Text("سجّل بالصوت", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(36.dp).background(Color.White.copy(alpha = 0.2f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(MicIcon, contentDescription = null, tint = Color.White)
            }
        }
        Text(
            "قل مثلاً: «اشتريت 5 كيس فول بـ300» أو «دخل شبكة 2500» أو «سحب محمد 200»",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShortcutCard("مصروف جديد", "🧾", ExpenseRed, Modifier.weight(1f)) { onQuick(VoiceParser.Kind.EXPENSE) }
            ShortcutCard("دخل جديد", "💵", ProfitGreen, Modifier.weight(1f)) { onQuick(VoiceParser.Kind.INCOME) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShortcutCard("سحبية موظف", "👤", SalaryBlue, Modifier.weight(1f)) { onQuick(VoiceParser.Kind.WITHDRAWAL) }
            ShortcutCard("حساب مورد", "🚚", Olive, Modifier.weight(1f)) { onOpen(Screen.SUPPLIERS) }
        }

        if (foodCost != null) {
            AppCard(onClick = { onOpen(Screen.REPORT) }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    EmojiBadge("🍽️", Olive)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("نسبة تكلفة الأكل", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "المعدل الصحي للمطاعم 28–35% من المبيعات".localDigits(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        formatPercent(foodCost),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = foodCostColor(foodCost),
                    )
                }
            }
        }

        if (urgentCards.isNotEmpty() || advances.isNotEmpty() || pinned.isNotEmpty() || owedSuppliers.isNotEmpty()) {
            SectionTitle("تحتاج انتباهك")
        }
        if (owedSuppliers.isNotEmpty()) {
            AlertCard(
                icon = Icons.Filled.Warning,
                color = WarnAmber,
                title = "مستحق للموردين",
                lines = owedSuppliers.map { "${it.supplier.name}: ${formatMoney(it.owed)}" },
            ) { onOpen(Screen.SUPPLIERS) }
        }
        if (urgentCards.isNotEmpty()) {
            AlertCard(
                icon = Icons.Filled.AccountBox,
                color = LossRed,
                title = "كروت صحية تحتاج تجديد",
                lines = urgentCards.map { c ->
                    val worst = listOfNotNull(c.cardExpiry, c.courseExpiry).minOrNull()
                    "${c.name}: ${expiryStatus(worst)?.text ?: ""}"
                },
            ) { onOpen(Screen.HEALTH_CARDS) }
        }
        if (advances.isNotEmpty()) {
            AlertCard(
                icon = Icons.Filled.Warning,
                color = LossRed,
                title = "موظفون عليهم سلفة",
                lines = advances.map { "${it.employee.name}: ${if (hidden) HIDDEN_AMOUNT else formatSigned(it.remaining)}" },
            ) { onOpen(Screen.EMPLOYEES) }
        }
        if (pinned.isNotEmpty()) {
            AlertCard(
                icon = Icons.Filled.Star,
                color = Brass,
                title = "ملاحظات مثبّتة",
                lines = pinned.map { it.text },
            ) { onOpen(Screen.NOTES) }
        }

        TextButton(onClick = { onOpen(Screen.REPORT) }, modifier = Modifier.fillMaxWidth()) {
            Text("عرض التقرير الشهري الكامل", color = Olive, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun HeroProfitCard(title: String, net: Double, previous: Double?, todayNet: Double?) {
    val color = if (net >= 0) ProfitBright else LossRed
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(Ivory, Cream)))
                .padding(horizontal = 22.dp, vertical = 20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    formatMoney(net, signed = true),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (previous != null && previous != 0.0) {
                        val change = (net - previous) / kotlin.math.abs(previous) * 100
                        val up = change >= 0
                        StatusPill(
                            "${if (up) "↑" else "↓"} ${formatPercent(kotlin.math.abs(change))} مقارنة بالشهر الماضي",
                            if (up) ProfitGreen else LossRed,
                        )
                    }
                    if (todayNet != null) {
                        StatusPill("اليوم ${formatMoney(todayNet, signed = true)}", if (todayNet >= 0) Olive else LossRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(label: String, value: String, color: Color, arrow: String, modifier: Modifier, onClick: () -> Unit) {
    AppCard(modifier, onClick = onClick) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(34.dp).background(color.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(arrow, color = color, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ShortcutCard(label: String, emoji: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    AppCard(modifier, onClick = onClick) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(emoji, color, size = 40)
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = modifier) {
        Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AlertCard(icon: ImageVector, color: Color, title: String, lines: List<String>, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            IconBadge(icon, color)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
                lines.take(5).forEach {
                    Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (lines.size > 5) {
                    Text("و${lines.size - 5} غيرها…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
