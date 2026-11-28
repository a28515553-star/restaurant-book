package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs

@Composable
fun ReportScreen(vm: MainViewModel) {
    val month by vm.month.collectAsStateWithLifecycle()
    val categoryTotals by vm.categoryTotals.collectAsStateWithLifecycle()
    val withdrawals by vm.withdrawals.collectAsStateWithLifecycle()
    val incomes by vm.incomes.collectAsStateWithLifecycle()
    val hidden by vm.salariesHidden.collectAsStateWithLifecycle()

    val totalIncome = incomes.sumOf { it.amount }
    val totalExpenses = categoryTotals.sumOf { it.total }
    val totalSalaries = withdrawals.sumOf { it.amount }
    val totalCosts = totalExpenses + totalSalaries
    val net = totalIncome - totalCosts
    val byEmployee = withdrawals.groupBy { it.employeeName }
        .map { (name, list) -> name to list.sumOf { it.amount } }
        .sortedByDescending { it.second }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ResultCard(net, "نتيجة شهر ${formatMonth(month)}")

        SectionCard("الحساب") {
            Line("إجمالي الدخل", formatAmount(totalIncome), ProfitGreen, bold = true)
            Line("إجمالي المصروفات", formatAmount(totalExpenses), ExpenseOrange)
            Line("مسحوبات الموظفين (الرواتب)", if (hidden) HIDDEN_AMOUNT else formatAmount(totalSalaries), SalaryBlue)
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Line("مجموع التكاليف", if (hidden) HIDDEN_AMOUNT else formatAmount(totalCosts), ExpenseOrange, bold = true)
            Line(
                if (net >= 0) "صافي الربح" else "صافي الخسارة",
                formatSigned(net),
                if (net >= 0) ProfitGreen else LossRed,
                bold = true,
            )
            if (totalIncome > 0) {
                Text(
                    "التكاليف = ${(totalCosts / totalIncome * 100).toInt()}% من الدخل",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SectionCard("المصروفات حسب النوع") {
            if (categoryTotals.isEmpty()) {
                Text("لا توجد مصروفات", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            categoryTotals.forEach { c -> ShareLine(c.name, c.total, totalExpenses, ExpenseOrange, hidden = false) }
        }

        SectionCard("مسحوبات كل موظف") {
            if (byEmployee.isEmpty()) {
                Text("لا توجد سحوبات", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            byEmployee.forEach { (name, total) -> ShareLine(name, total, totalSalaries, SalaryBlue, hidden) }
        }
    }
}

@Composable
fun ResultCard(net: Double, title: String) {
    val color = if (net >= 0) ProfitGreen else LossRed
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = color)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.titleMedium)
            Text(
                if (net >= 0) "ربح" else "خسارة",
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                formatSigned(net),
                color = Color.White,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    AppCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun Line(label: String, amount: String, color: Color, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), fontWeight = if (bold) FontWeight.Bold else null)
        Text(amount, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ShareLine(label: String, amount: Double, total: Double, color: Color, hidden: Boolean) {
    val share = if (total > 0) (amount / total).toFloat() else 0f
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, modifier = Modifier.weight(1f))
            Text(
                if (hidden) HIDDEN_AMOUNT else "${formatAmount(amount)}  (${(share * 100).toInt()}%)",
                color = color,
                fontWeight = FontWeight.Bold,
            )
        }
        LinearProgressIndicator(
            progress = { if (hidden) 0f else share },
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            color = color,
            trackColor = color.copy(alpha = 0.15f),
        )
    }
}
