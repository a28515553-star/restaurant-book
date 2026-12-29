package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.layout.Arrangement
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

@Composable
fun HomeScreen(vm: MainViewModel, onOpen: (Screen) -> Unit, onVoice: () -> Unit) {
    val month by vm.month.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val incomes by vm.incomes.collectAsStateWithLifecycle()
    val withdrawals by vm.withdrawals.collectAsStateWithLifecycle()
    val statuses by vm.employeeStatuses.collectAsStateWithLifecycle()
    val cards by vm.healthCards.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val hidden by vm.salariesHidden.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()
    val balances by vm.supplierBalances.collectAsStateWithLifecycle()

    val income = report.grossIncome
    val spent = expenses.sumOf { it.amount }
    val salaries = withdrawals.sumOf { it.amount }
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
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ResultCard(net, "صافي ${formatMonth(month)}")

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("الدخل", formatAmount(income), ProfitGreen, Icons.Filled.AddCircle, Modifier.weight(1f))
            StatTile("المصروفات", formatAmount(spent), ExpenseOrange, Icons.Filled.ShoppingCart, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                "الرواتب المسحوبة",
                if (hidden) HIDDEN_AMOUNT else formatAmount(salaries),
                SalaryBlue,
                Icons.Filled.Person,
                Modifier.weight(1f),
            )
            if (isCurrentMonth) {
                StatTile(
                    "صافي اليوم",
                    formatSigned(todayNet),
                    if (todayNet >= 0) ProfitGreen else LossRed,
                    Icons.Filled.DateRange,
                    Modifier.weight(1f),
                )
            } else {
                val days = expenses.map { it.date }.distinct().size.coerceAtLeast(1)
                StatTile("متوسط المصروف اليومي", formatAmount(spent / days), ExpenseOrange, Icons.Filled.DateRange, Modifier.weight(1f))
            }
        }

        SectionTitle("إضافة سريعة")
        Button(onClick = onVoice, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Icon(MicIcon, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text("سجّل بالصوت", style = MaterialTheme.typography.titleMedium)
        }
        Text(
            "قل مثلاً: «اشتريت 5 كيس فول بـ300» أو «دخل شبكة 2500» أو «سحب محمد 200» أو «ملاحظة …»",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickAction("مصروف", Icons.Filled.ShoppingCart, Modifier.weight(1f)) { onOpen(Screen.EXPENSES) }
            QuickAction("دخل", Icons.Filled.AddCircle, Modifier.weight(1f)) { onOpen(Screen.INCOME) }
            QuickAction("سحب موظف", Icons.Filled.Person, Modifier.weight(1f)) { onOpen(Screen.EMPLOYEES) }
        }

        if (foodCost != null) {
            AppCard(onClick = { onOpen(Screen.REPORT) }) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("نسبة تكلفة الأكل", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "المعدل الصحي للمطاعم 28–35% من المبيعات",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "${"%.1f".format(foodCost)}%",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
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
                lines = owedSuppliers.map { "${it.supplier.name}: ${formatAmount(it.owed)}" },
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
                color = Saffron,
                title = "ملاحظات مثبّتة",
                lines = pinned.map { it.text },
            ) { onOpen(Screen.NOTES) }
        }

        TextButton(onClick = { onOpen(Screen.REPORT) }, modifier = Modifier.fillMaxWidth()) {
            Text("عرض التقرير الشهري الكامل")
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
