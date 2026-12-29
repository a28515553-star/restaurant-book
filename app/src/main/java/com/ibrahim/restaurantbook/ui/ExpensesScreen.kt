package com.ibrahim.restaurantbook.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.input.KeyboardType
import com.ibrahim.restaurantbook.data.Expense
import com.ibrahim.restaurantbook.data.Category
import com.ibrahim.restaurantbook.data.Supplier
import com.ibrahim.restaurantbook.data.Employee
import com.ibrahim.restaurantbook.data.Salary
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import com.ibrahim.restaurantbook.data.ExpenseWithCategory
import java.time.LocalDate

internal const val NEW_CATEGORY_ID = -1L

/** Pseudo category: the entry is saved as an employee withdrawal (deducted from the salary), not as an expense. */
internal const val WITHDRAWAL_ID = -2L
internal const val WITHDRAWAL_LABEL = "سحبية موظف"

/** One line of the expenses list: a real expense, or an employee withdrawal shown alongside. */
private sealed interface ExpenseLine {
    val date: Long
    val amount: Double
    val key: String
    data class Exp(val e: ExpenseWithCategory) : ExpenseLine {
        override val date get() = e.date
        override val amount get() = e.amount
        override val key get() = "e${e.id}"
    }
    data class Wd(val w: Salary) : ExpenseLine {
        override val date get() = w.date
        override val amount get() = w.amount
        override val key get() = "w${w.id}"
    }
}

@Composable
fun ExpensesScreen(vm: MainViewModel) {
    val month by vm.month.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val units by vm.units.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val suppliers by vm.suppliers.collectAsStateWithLifecycle()
    val withdrawals by vm.withdrawals.collectAsStateWithLifecycle()
    val employees by vm.employees.collectAsStateWithLifecycle()
    val activeEmployees = employees.filter { !it.archived }
    val lines: List<ExpenseLine> = remember(expenses, withdrawals) {
        (expenses.map { ExpenseLine.Exp(it) } + withdrawals.map { ExpenseLine.Wd(it) })
            .sortedWith(compareByDescending<ExpenseLine> { it.date }.thenBy { it is ExpenseLine.Wd })
    }

    // null = closed, id 0 = new entry
    var editing by remember { mutableStateOf<ExpenseWithCategory?>(null) }
    var deleting by remember { mutableStateOf<ExpenseWithCategory?>(null) }
    var deletingWithdrawal by remember { mutableStateOf<Salary?>(null) }
    /** The withdrawal being edited, if [editing] was opened from one. */
    var editingWithdrawal by remember { mutableStateOf<Salary?>(null) }
    var managingCategories by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp)) {
            item {
                val wdTotal = withdrawals.sumOf { it.amount }
                TotalBanner(
                    "مصروفات الشهر",
                    expenses.sumOf { it.amount } + wdTotal,
                    ExpenseOrange,
                    caption = if (wdTotal > 0) "منها سحبيات موظفين ${formatAmount(wdTotal)}" else null,
                )
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { managingCategories = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = null)
                        Text("  الفئات")
                    }
                }
            }
            if (lines.isEmpty()) {
                item { EmptyState("لا توجد مصروفات في هذا الشهر.\nاضغط \"إضافة مصروف\" للبدء.") }
            }
            lines.groupBy { it.date }.forEach { (day, list) ->
                item(key = "day-$day") { DayHeader(day, list.sumOf { it.amount }) }
                items(list, key = { it.key }) { line ->
                    if (line is ExpenseLine.Wd) {
                        val w = line.w
                        EntryRow(
                            title = "$WITHDRAWAL_LABEL · ${w.employeeName}",
                            subtitle = listOf("تُخصم من الراتب", w.note).filter { it.isNotBlank() }.joinToString(" · "),
                            amount = formatAmount(w.amount),
                            amountColor = SalaryBlue,
                            onClick = {
                                editingWithdrawal = w
                                editing = ExpenseWithCategory(
                                    id = w.id, categoryId = WITHDRAWAL_ID, categoryName = WITHDRAWAL_LABEL,
                                    amount = w.amount, date = w.date, note = w.note, item = "", quantity = null,
                                    unit = "", supplierId = null, credit = false, isFoodCost = false,
                                )
                            },
                            onDelete = { deletingWithdrawal = w },
                        )
                        return@items
                    }
                    val e = (line as ExpenseLine.Exp).e
                    EntryRow(
                        title = if (e.item.isBlank()) e.categoryName else "${e.categoryName} · ${e.item}",
                        subtitle = listOfNotNull(
                            e.quantity?.let { formatQuantity(it, e.unit) },
                            e.note.ifBlank { null },
                        ).joinToString(" · "),
                        amount = formatAmount(e.amount),
                        amountColor = ExpenseOrange,
                        onClick = { editing = e },
                        onDelete = { deleting = e },
                    )
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = {
                editingWithdrawal = null
                editing = ExpenseWithCategory(
                    id = 0,
                    categoryId = categories.firstOrNull()?.id ?: NEW_CATEGORY_ID,
                    categoryName = "",
                    amount = 0.0,
                    date = defaultDateFor(month).toEpochDay(),
                    note = "",
                    item = "",
                    quantity = null,
                    unit = "",
                    supplierId = null,
                    credit = false,
                    isFoodCost = false,
                )
            },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("إضافة مصروف") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    editing?.let { e ->
        ExpenseDialog(
            initial = e,
            categories = categories,
            units = units,
            knownItems = items,
            suppliers = suppliers,
            employees = activeEmployees,
            initialEmployee = editingWithdrawal?.employeeName,
            onDismiss = { editing = null; editingWithdrawal = null },
            onSave = { newCategoryName, expense ->
                // Switched an existing withdrawal into an expense: remove the withdrawal.
                val fromWithdrawal = editingWithdrawal
                val newExpense = if (fromWithdrawal != null) expense.copy(id = 0) else expense
                if (fromWithdrawal != null) vm.deleteWithdrawal(fromWithdrawal)
                if (newExpense.categoryId == NEW_CATEGORY_ID) {
                    vm.addCategory(newCategoryName) { id -> vm.saveExpense(newExpense.copy(categoryId = id)) }
                } else {
                    vm.saveExpense(newExpense)
                }
                editing = null; editingWithdrawal = null
            },
            onSaveWithdrawal = { w ->
                val fromWithdrawal = editingWithdrawal
                if (fromWithdrawal != null) {
                    vm.saveWithdrawal(w.copy(id = fromWithdrawal.id))
                } else {
                    // New entry, or an existing expense turned into a withdrawal.
                    if (e.id != 0L) vm.deleteExpense(e.id)
                    vm.saveWithdrawal(w.copy(id = 0))
                }
                editing = null; editingWithdrawal = null
            },
        )
    }

    deleting?.let { e ->
        ConfirmDeleteDialog(
            message = "حذف مصروف ${e.categoryName} بمبلغ ${formatAmount(e.amount)}؟",
            onConfirm = { vm.deleteExpense(e.id) },
            onDismiss = { deleting = null },
        )
    }

    deletingWithdrawal?.let { w ->
        ConfirmDeleteDialog(
            message = "حذف سحبية ${w.employeeName} بمبلغ ${formatAmount(w.amount)}؟ ترجع لراتبه.",
            onConfirm = { vm.deleteWithdrawal(w) },
            onDismiss = { deletingWithdrawal = null },
        )
    }

    if (managingCategories) {
        CategoriesDialog(vm, categories, onDismiss = { managingCategories = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpenseDialog(
    initial: ExpenseWithCategory,
    categories: List<Category>,
    units: List<String>,
    knownItems: List<String>,
    suppliers: List<Supplier>,
    employees: List<Employee>,
    initialEmployee: String?,
    onDismiss: () -> Unit,
    onSave: (newCategoryName: String, expense: Expense) -> Unit,
    onSaveWithdrawal: (Salary) -> Unit,
    /** The sentence heard by voice entry, shown above the form so it can be checked. */
    heard: String? = null,
) {
    var employeeName by remember { mutableStateOf(initialEmployee) }
    var supplierId by remember { mutableStateOf(initial.supplierId) }
    var credit by remember { mutableStateOf(initial.credit) }
    var categoryId by remember { mutableStateOf(initial.categoryId) }
    var newCategoryName by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf(if (initial.amount <= 0.0) "" else initial.amount.toInputText()) }
    var date by remember { mutableStateOf(LocalDate.ofEpochDay(initial.date)) }
    var note by remember { mutableStateOf(initial.note) }
    var item by remember { mutableStateOf(initial.item) }
    var quantityText by remember { mutableStateOf(initial.quantity?.toInputText() ?: "") }
    var unit by remember { mutableStateOf(initial.unit) }
    var expanded by remember { mutableStateOf(false) }
    var showErrors by remember { mutableStateOf(false) }

    val amount = parseAmount(amountText)
    val isWithdrawal = categoryId == WITHDRAWAL_ID
    val employeeMissing = isWithdrawal && employeeName == null
    val selectedName = if (categoryId == NEW_CATEGORY_ID) "فئة جديدة…"
    else if (isWithdrawal) WITHDRAWAL_LABEL
    else categories.firstOrNull { it.id == categoryId }?.name ?: ""
    val newNameMissing = categoryId == NEW_CATEGORY_ID && newCategoryName.isBlank()
    // Voice entry may not know the category yet: it must be picked before saving.
    val categoryMissing = categoryId != NEW_CATEGORY_ID && !isWithdrawal && categories.none { it.id == categoryId }
    val quantity = parseAmount(quantityText)
    val quantityInvalid = quantityText.isNotBlank() && quantity == null

    EntryDialog(
        title = if (initial.id == 0L) "مصروف جديد" else "تعديل مصروف",
        onDismiss = onDismiss,
        onSave = {
            if (isWithdrawal) {
                if (amount == null || employeeMissing) showErrors = true
                else onSaveWithdrawal(
                    Salary(employeeName = employeeName!!, amount = amount, date = date.toEpochDay(), note = note.trim()),
                )
            } else if (amount == null || newNameMissing || quantityInvalid || categoryMissing) showErrors = true
            else onSave(
                newCategoryName,
                Expense(
                    id = initial.id,
                    categoryId = categoryId,
                    amount = amount,
                    date = date.toEpochDay(),
                    note = note.trim(),
                    item = item.trim(),
                    quantity = quantity,
                    unit = if (quantity == null) "" else unit.trim(),
                    supplierId = supplierId,
                    credit = supplierId != null && credit,
                ),
            )
        },
    ) {
        if (heard != null) HeardBanner(heard)
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
            OutlinedTextField(
                value = if (categoryMissing) "" else selectedName,
                onValueChange = {},
                readOnly = true,
                isError = showErrors && categoryMissing,
                placeholder = if (categoryMissing) ({ Text("اختر نوع المصروف") }) else null,
                label = { Text("نوع المصروف") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                categories.forEach { c ->
                    DropdownMenuItem(text = { Text(c.name) }, onClick = { categoryId = c.id; expanded = false })
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("👤 $WITHDRAWAL_LABEL (تُخصم من الراتب)") },
                    onClick = { categoryId = WITHDRAWAL_ID; expanded = false },
                )
                DropdownMenuItem(
                    text = { Text("➕ فئة جديدة…") },
                    onClick = { categoryId = NEW_CATEGORY_ID; expanded = false },
                )
            }
        }
        if (categoryId == NEW_CATEGORY_ID) {
            OutlinedTextField(
                value = newCategoryName,
                onValueChange = { newCategoryName = it },
                label = { Text("اسم الفئة الجديدة") },
                singleLine = true,
                isError = showErrors && newNameMissing,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (isWithdrawal) {
            Text(
                "الموظف",
                style = MaterialTheme.typography.labelMedium,
                color = if (showErrors && employeeMissing) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (employees.isEmpty()) {
                Text(
                    "ما فيه موظفين مسجلين. أضفهم أول من قسم الموظفين.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(employees, key = { it.id }) { emp ->
                        FilterChip(
                            selected = employeeName == emp.name,
                            onClick = { employeeName = emp.name },
                            label = { Text(emp.name) },
                        )
                    }
                }
            }
        }
        AmountField(amountText, { amountText = it }, isError = showErrors && amount == null)
        DateField(date) { date = it }
        NoteField(note) { note = it }
        if (isWithdrawal) {
            Text(
                "تنسجل على الموظف وتنخصم من راتبه مباشرة، وتطلع في قسم الموظفين والتقرير مرة وحدة.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            return@EntryDialog
        }

        Text(
            "الكمية (اختياري): تُجمع في قسم الكميات، مثل 50 كيس فول",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        OutlinedTextField(
            value = item,
            onValueChange = { item = it },
            label = { Text("اسم الصنف (مثل: فول)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        SuggestionRow(knownItems.filter { it != item }.take(12)) { item = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = quantityText,
                onValueChange = { quantityText = it },
                label = { Text("الكمية") },
                singleLine = true,
                isError = showErrors && quantityInvalid,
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
        SuggestionRow((units + DEFAULT_UNITS).distinct().filter { it != unit }) { unit = it }

        if (suppliers.isNotEmpty()) {
            Text(
                "المورد (اختياري)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(selected = supplierId == null, onClick = { supplierId = null }, label = { Text("بدون") })
                }
                items(suppliers, key = { it.id }) { s ->
                    FilterChip(selected = supplierId == s.id, onClick = { supplierId = s.id }, label = { Text(s.name) })
                }
            }
            if (supplierId != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = credit, onCheckedChange = { credit = it })
                    Text("آجل (ما دفعت للمورد بعد)")
                }
            }
        }
    }
}

private val DEFAULT_UNITS = listOf("كيس", "كرتون", "كيلو", "حبة", "علبة", "جالون", "أسطوانة", "ربطة")

@Composable
private fun CategoriesDialog(vm: MainViewModel, categories: List<Category>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("فئات المصروفات") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "علّم ✓ على المواد الخام (لحوم، خضار، مواد غذائية…) حتى تنحسب في نسبة تكلفة الأكل.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                categories.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = c.isFoodCost, onCheckedChange = { vm.setFoodCost(c, it) })
                        Text(c.name, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            vm.deleteCategory(c) { deleted ->
                                if (!deleted) {
                                    Toast.makeText(
                                        context,
                                        "لا يمكن حذف \"${c.name}\" لأن عليها مصروفات مسجلة",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف ${c.name}")
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("فئة جديدة") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = {
                        vm.addCategory(newName) {}
                        newName = ""
                    }) {
                        Icon(Icons.Filled.Add, contentDescription = "إضافة")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تم") } },
    )
}
