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
import androidx.compose.material3.Icon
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
import com.ibrahim.restaurantbook.data.Waste
import java.time.LocalDate

private val WASTE_REASONS = listOf("انتهت صلاحيته", "خرب", "زيادة تحضير", "رجع من الزبون", "طاح/انكسر")

@Composable
fun WasteScreen(vm: MainViewModel) {
    val month by vm.month.collectAsStateWithLifecycle()
    val waste by vm.waste.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Waste?>(null) }
    var deleting by remember { mutableStateOf<Waste?>(null) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp)) {
            item {
                TotalBanner(
                    "قيمة الهدر هذا الشهر",
                    report.wasteValue,
                    LossRed,
                    caption = if (report.expenses > 0) {
                        "تعادل ${"%.1f".format(report.wasteValue / report.expenses * 100)}% من المصروفات"
                    } else {
                        null
                    },
                )
            }
            if (waste.isEmpty()) {
                item { EmptyState("سجّل كل أكل انرمى أو خرب وقيمته،\nحتى تعرف وين يضيع المال وتقلله.") }
            }
            items(waste, key = { it.id }) { w ->
                EntryRow(
                    title = w.item + (w.quantity?.let { " · ${formatQuantity(it, w.unit)}" } ?: ""),
                    subtitle = listOf(formatDay(w.date), w.reason).filter { it.isNotBlank() }.joinToString(" · "),
                    amount = formatAmount(w.value),
                    amountColor = LossRed,
                    onClick = { editing = w },
                    onDelete = { deleting = w },
                )
            }
        }
        ExtendedFloatingActionButton(
            onClick = { editing = Waste(item = "", quantity = null, value = 0.0, date = defaultDateFor(month).toEpochDay()) },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("تسجيل هدر") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    editing?.let { w ->
        WasteDialog(w, items, onDismiss = { editing = null }) {
            vm.saveWaste(it)
            editing = null
        }
    }
    deleting?.let { w ->
        ConfirmDeleteDialog("حذف هدر ${w.item}؟", onConfirm = { vm.deleteWaste(w) }, onDismiss = { deleting = null })
    }
}

@Composable
private fun WasteDialog(initial: Waste, knownItems: List<String>, onDismiss: () -> Unit, onSave: (Waste) -> Unit) {
    var item by remember { mutableStateOf(initial.item) }
    var quantityText by remember { mutableStateOf(initial.quantity?.toInputText() ?: "") }
    var unit by remember { mutableStateOf(initial.unit) }
    var valueText by remember { mutableStateOf(if (initial.value > 0) initial.value.toInputText() else "") }
    var date by remember { mutableStateOf(LocalDate.ofEpochDay(initial.date)) }
    var reason by remember { mutableStateOf(initial.reason) }
    var showErrors by remember { mutableStateOf(false) }
    val value = parseAmount(valueText)
    val quantity = parseAmount(quantityText)

    EntryDialog(
        title = if (initial.id == 0L) "تسجيل هدر" else "تعديل هدر",
        onDismiss = onDismiss,
        onSave = {
            if (item.isBlank() || value == null) showErrors = true
            else onSave(
                initial.copy(
                    item = item.trim(),
                    quantity = quantity,
                    unit = if (quantity == null) "" else unit.trim(),
                    value = value,
                    date = date.toEpochDay(),
                    reason = reason.trim(),
                ),
            )
        },
    ) {
        OutlinedTextField(
            value = item,
            onValueChange = { item = it },
            label = { Text("الصنف") },
            singleLine = true,
            isError = showErrors && item.isBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        SuggestionRow(knownItems.filter { it != item }.take(12)) { item = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = quantityText,
                onValueChange = { quantityText = it },
                label = { Text("الكمية") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = unit,
                onValueChange = { unit = it },
                label = { Text("الوحدة") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        AmountField(valueText, { valueText = it }, isError = showErrors && value == null, label = "القيمة التقريبية")
        DateField(date) { date = it }
        NoteField(reason, label = "السبب") { reason = it }
        SuggestionRow(WASTE_REASONS.filter { it != reason }) { reason = it }
    }
}
