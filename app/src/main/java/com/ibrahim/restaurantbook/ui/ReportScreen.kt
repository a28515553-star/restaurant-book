package com.ibrahim.restaurantbook.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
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

@Composable
fun ReportScreen(vm: MainViewModel) {
    val r by vm.report.collectAsStateWithLifecycle()
    val hidden by vm.salariesHidden.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    val saveExcel = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    ) { uri -> if (uri != null) vm.exportExcel(uri, toast) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ResultCard(r.net, "نتيجة شهر ${formatMonth(r.month)}")

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = {
                    scope.launch {
                        runCatching { vm.buildPdf() }
                            .onSuccess { uri ->
                                val send = Intent(Intent.ACTION_SEND)
                                    .setType("application/pdf")
                                    .putExtra(Intent.EXTRA_STREAM, uri)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                context.startActivity(Intent.createChooser(send, "مشاركة التقرير"))
                            }
                            .onFailure { toast("تعذّر إنشاء PDF: ${it.message}") }
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("مشاركة PDF")
            }
            OutlinedButton(
                onClick = { saveExcel.launch("دفتر-المطعم-${r.month}.xlsx") },
                modifier = Modifier.weight(1f),
            ) { Text("تصدير Excel") }
        }

        SectionCard("الحساب") {
            Line("إجمالي المبيعات", formatAmount(r.grossIncome), ProfitGreen, bold = true)
            r.byMethod.forEach { (m, v) -> Line("   $m", formatAmount(v), methodColor(m)) }
            if (r.commissions > 0) Line("عمولات تطبيقات التوصيل", formatAmount(r.commissions), LossRed)
            Line("المصروفات", formatAmount(r.expenses), ExpenseOrange)
            Line("مسحوبات الموظفين (الرواتب)", if (hidden) HIDDEN_AMOUNT else formatAmount(r.salaries), SalaryBlue)
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Line("مجموع التكاليف", if (hidden) HIDDEN_AMOUNT else formatAmount(r.costs), ExpenseOrange, bold = true)
            Line(
                if (r.net >= 0) "صافي الربح" else "صافي الخسارة",
                formatSigned(r.net),
                if (r.net >= 0) ProfitGreen else LossRed,
                bold = true,
            )
            if (r.grossIncome > 0) {
                Text(
                    "التكاليف = ${(r.costs / r.grossIncome * 100).toInt()}% من المبيعات",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        FoodCostCard(r)

        if (r.byDeliveryApp.isNotEmpty()) {
            SectionCard("تطبيقات التوصيل") {
                r.byDeliveryApp.forEach { (app, sales, fee) ->
                    Line(app, "${formatAmount(sales)} · عمولة ${formatAmount(fee)}", Saffron)
                }
            }
        }

        SectionCard("المصروفات حسب النوع") {
            if (r.categoryTotals.isEmpty()) {
                Text("لا توجد مصروفات", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            r.categoryTotals.forEach { c -> ShareLine(c.name, c.total, r.expenses, ExpenseOrange, hidden = false) }
        }

        SectionCard("مسحوبات كل موظف") {
            if (r.byEmployee.isEmpty()) {
                Text("لا توجد سحوبات", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            r.byEmployee.forEach { (name, total) -> ShareLine(name, total, r.salaries, SalaryBlue, hidden) }
        }

        if (r.wasteValue > 0) {
            SectionCard("الهدر") {
                Line("قيمة الأكل المهدور", formatAmount(r.wasteValue), LossRed)
                Text(
                    "للمعلومة فقط: تكلفته محسوبة أصلاً ضمن المصروفات.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Food cost %: green up to 35%, amber to 40%, red above. */
fun foodCostColor(percent: Double) = when {
    percent <= 35 -> ProfitGreen
    percent <= 40 -> WarnAmber
    else -> LossRed
}

@Composable
private fun FoodCostCard(r: MonthReport) {
    SectionCard("نسبة تكلفة الأكل") {
        val p = r.foodCostPercent
        if (p == null) {
            Text("تظهر بعد تسجيل الدخل.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${"%.1f".format(p)}%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = foodCostColor(p))
                Spacer(Modifier.width(12.dp))
                Text(
                    when {
                        p <= 35 -> "ممتازة، ضمن المعدل الصحي (28–35%)"
                        p <= 40 -> "مرتفعة قليلاً، راجع الأسعار والهدر"
                        else -> "مرتفعة، المواد تاكل ربحك: راجع أسعار البيع والموردين والهدر"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                "المواد الخام ${formatAmount(r.foodCost)} ÷ المبيعات ${formatAmount(r.grossIncome)}. " +
                    "حدد أنواع المواد الخام من زر \"الفئات\" في شاشة المصروفات.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
