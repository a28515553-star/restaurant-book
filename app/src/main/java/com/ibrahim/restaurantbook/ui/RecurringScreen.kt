package com.ibrahim.restaurantbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibrahim.restaurantbook.data.Category
import com.ibrahim.restaurantbook.data.RecurringExpense

@Composable
fun RecurringScreen(vm: MainViewModel) {
    val recurring by vm.recurring.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<RecurringExpense?>(null) }
    var deleting by remember { mutableStateOf<RecurringExpense?>(null) }
    fun categoryName(id: Long) = categories.firstOrNull { it.id == id }?.name ?: ""

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp)) {
            item {
                TotalBanner(
                    "المصروفات الثابتة كل شهر",
                    recurring.filter { it.active }.sumOf { it.amount },
                    ExpenseOrange,
                    caption = "تنضاف للمصروفات تلقائياً في يومها من كل شهر",
                )
            }
            if (recurring.isEmpty()) {
                item { EmptyState("أضف المصروفات اللي تتكرر كل شهر،\nمثل الإيجار والكهرباء والإنترنت،\nوالتطبيق يسجلها بنفسه.") }
            }
            items(recurring, key = { it.id }) { r ->
                EntryRow(
                    title = categoryName(r.categoryId) + if (r.note.isNotBlank()) " · ${r.note}" else "",
                    subtitle = "يوم ${r.dayOfMonth} من كل شهر" + if (!r.active) " · موقوف" else "",
                    amount = formatAmount(r.amount),
                    amountColor = if (r.active) ExpenseOrange else MaterialTheme.colorScheme.outline,
                    onClick = { editing = r },
                    onDelete = { deleting = r },
                )
            }
        }
        ExtendedFloatingActionButton(
            onClick = {
                editing = RecurringExpense(
                    categoryId = categories.firstOrNull { it.name == "إيجار" }?.id ?: categories.firstOrNull()?.id ?: 0,
                    amount = 0.0,
                    dayOfMonth = 1,
                )
            },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("مصروف ثابت") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    editing?.let { r ->
        RecurringDialog(r, categories, onDismiss = { editing = null }) {
            vm.saveRecurring(it)
            editing = null
        }
    }
    deleting?.let { r ->
        ConfirmDeleteDialog(
            "إيقاف وحذف المصروف الثابت؟ المصروفات المسجلة سابقاً تبقى.",
            onConfirm = { vm.deleteRecurring(r) },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun RecurringDialog(
    initial: RecurringExpense,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (RecurringExpense) -> Unit,
) {
    var categoryId by remember { mutableStateOf(initial.categoryId) }
    var amountText by remember { mutableStateOf(if (initial.amount > 0) initial.amount.toInputText() else "") }
    var dayText by remember { mutableStateOf(initial.dayOfMonth.toString()) }
    var note by remember { mutableStateOf(initial.note) }
    var active by remember { mutableStateOf(initial.active) }
    var showErrors by remember { mutableStateOf(false) }
    val amount = parseAmount(amountText)
    val day = parseAmount(dayText)?.toInt()?.takeIf { it in 1..31 }

    EntryDialog(
        title = if (initial.id == 0L) "مصروف ثابت جديد" else "تعديل مصروف ثابت",
        onDismiss = onDismiss,
        onSave = {
            if (amount == null || day == null || categories.none { it.id == categoryId }) showErrors = true
            else onSave(initial.copy(categoryId = categoryId, amount = amount, dayOfMonth = day, note = note.trim(), active = active))
        },
    ) {
        Text("النوع", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories, key = { it.id }) { c ->
                FilterChip(selected = c.id == categoryId, onClick = { categoryId = c.id }, label = { Text(c.name) })
            }
        }
        AmountField(amountText, { amountText = it }, isError = showErrors && amount == null)
        AmountField(dayText, { dayText = it }, isError = showErrors && day == null, label = "يوم الشهر (1 إلى 31)")
        NoteField(note, label = "وصف (مثل: إيجار المحل)") { note = it }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = active, onCheckedChange = { active = it })
            Text("مفعّل")
        }
    }
}
