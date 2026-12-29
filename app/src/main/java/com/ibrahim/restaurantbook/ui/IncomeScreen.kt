package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibrahim.restaurantbook.data.INCOME_CARD
import com.ibrahim.restaurantbook.data.INCOME_CASH
import com.ibrahim.restaurantbook.data.INCOME_DELIVERY
import com.ibrahim.restaurantbook.data.Income
import com.ibrahim.restaurantbook.platform.SettingsStore
import java.time.LocalDate

private val METHODS = listOf(INCOME_CASH, INCOME_CARD, INCOME_DELIVERY)
private val DELIVERY_APPS = listOf("هنقرستيشن", "جاهز", "مرسول", "كيتا", "ذا شفز", "تويو")

@Composable
fun IncomeScreen(vm: MainViewModel) {
    val month by vm.month.collectAsStateWithLifecycle()
    val incomes by vm.incomes.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf<Income?>(null) }
    var deleting by remember { mutableStateOf<Income?>(null) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp)) {
            item {
                TotalBanner(
                    "دخل الشهر",
                    report.grossIncome,
                    ProfitGreen,
                    caption = if (report.commissions > 0) {
                        "بعد عمولات التوصيل (${formatAmount(report.commissions)}): ${formatAmount(report.netIncome)}"
                    } else {
                        null
                    },
                )
            }
            if (report.byMethod.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        report.byMethod.forEach { (m, v) -> StatusPill("$m: ${formatAmount(v)}", methodColor(m)) }
                    }
                }
            }
            if (incomes.isEmpty()) {
                item { EmptyState("لا يوجد دخل مسجل في هذا الشهر.\nسجّل دخل كل يوم من هنا: كاش أو شبكة أو تطبيق توصيل.") }
            }
            incomes.groupBy { it.date }.forEach { (day, list) ->
                item(key = "day-$day") { DayHeader(day, list.sumOf { it.amount }) }
                items(list, key = { it.id }) { i ->
                    EntryRow(
                        title = if (i.method == INCOME_DELIVERY && i.source.isNotBlank()) "${i.method} · ${i.source}" else i.method,
                        subtitle = listOfNotNull(
                            if (i.commission > 0) "عمولة ${formatAmount(i.commission)} · الصافي ${formatAmount(i.amount - i.commission)}" else null,
                            i.note.ifBlank { null },
                        ).joinToString(" · "),
                        amount = formatAmount(i.amount),
                        amountColor = ProfitGreen,
                        onClick = { editing = i },
                        onDelete = { deleting = i },
                        leading = { IconBadge(Icons.Filled.Add, methodColor(i.method), size = 32) },
                    )
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { editing = Income(amount = 0.0, date = defaultDateFor(month).toEpochDay()) },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("إضافة دخل") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    editing?.let { i ->
        IncomeDialog(i, vm.settings, onDismiss = { editing = null }) {
            vm.saveIncome(it)
            editing = null
        }
    }
    deleting?.let { i ->
        ConfirmDeleteDialog(
            message = "حذف دخل يوم ${formatDay(i.date)} بمبلغ ${formatAmount(i.amount)}؟",
            onConfirm = { vm.deleteIncome(i) },
            onDismiss = { deleting = null },
        )
    }
}

fun methodColor(method: String) = when (method) {
    INCOME_CARD -> SalaryBlue
    INCOME_DELIVERY -> Saffron
    else -> ProfitGreen
}

@Composable
internal fun IncomeDialog(
    initial: Income,
    settings: SettingsStore,
    onDismiss: () -> Unit,
    /** The sentence heard by voice entry, shown above the form. */
    heard: String? = null,
    onSave: (Income) -> Unit,
) {
    var amountText by remember { mutableStateOf(if (initial.amount <= 0.0) "" else initial.amount.toInputText()) }
    var date by remember { mutableStateOf(LocalDate.ofEpochDay(initial.date)) }
    var note by remember { mutableStateOf(initial.note) }
    var method by remember { mutableStateOf(initial.method) }
    var source by remember { mutableStateOf(initial.source) }
    var percentText by remember {
        mutableStateOf(
            if (initial.id != 0L && initial.amount > 0 && initial.commission > 0) {
                (initial.commission / initial.amount * 100).toInputText()
            } else if (initial.id == 0L && initial.source.isNotBlank()) {
                settings.commissionFor(initial.source)?.toInputText() ?: ""
            } else {
                ""
            },
        )
    }
    var showErrors by remember { mutableStateOf(false) }
    val amount = parseAmount(amountText)
    val percent = if (percentText.isBlank()) 0.0 else parseAmount(percentText)
    val delivery = method == INCOME_DELIVERY
    val commission = if (delivery && amount != null && percent != null) amount * percent / 100 else 0.0

    EntryDialog(
        title = if (initial.id == 0L) "دخل جديد" else "تعديل دخل",
        onDismiss = onDismiss,
        onSave = {
            if (amount == null || (delivery && percent == null)) showErrors = true
            else onSave(
                initial.copy(
                    amount = amount,
                    date = date.toEpochDay(),
                    note = note.trim(),
                    method = method,
                    source = if (delivery) source.trim() else "",
                    commission = commission,
                ),
            )
        },
    ) {
        if (heard != null) HeardBanner(heard)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            METHODS.forEach { m ->
                FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
            }
        }
        if (delivery) {
            OutlinedTextField(
                value = source,
                onValueChange = { source = it },
                label = { Text("التطبيق") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            SuggestionRow(DELIVERY_APPS.filter { it != source }) { app ->
                source = app
                settings.commissionFor(app)?.let { percentText = it.toInputText() }
            }
        }
        AmountField(amountText, { amountText = it }, isError = showErrors && amount == null, label = "المبلغ (قبل العمولة)")
        if (delivery) {
            OutlinedTextField(
                value = percentText,
                onValueChange = { percentText = it },
                label = { Text("عمولة التطبيق %") },
                singleLine = true,
                isError = showErrors && percent == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            if (amount != null && commission > 0) {
                Text(
                    "العمولة ${formatAmount(commission)} · يصلك ${formatAmount(amount - commission)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        DateField(date) { date = it }
        NoteField(note) { note = it }
    }
}
