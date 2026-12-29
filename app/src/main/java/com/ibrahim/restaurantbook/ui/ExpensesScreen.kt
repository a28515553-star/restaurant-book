package com.ibrahim.restaurantbook.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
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
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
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

    var query by remember { mutableStateOf("") }
    /** null = الكل, WITHDRAWAL_ID = سحبيات, else a category id. */
    var filter by remember { mutableStateOf<Long?>(null) }
    val supplierNames = remember(suppliers) { suppliers.associate { it.id to it.name } }
    val usedCategoryIds = remember(expenses) { expenses.map { it.categoryId }.toSet() }
    // Categories used this month first, then the rest.
    val chipCategories = remember(categories, usedCategoryIds) {
        categories.sortedByDescending { it.id in usedCategoryIds }
    }
    val q = query.trim()
    val shown = lines.filter { line ->
        val matchesFilter = when (filter) {
            null -> true
            WITHDRAWAL_ID -> line is ExpenseLine.Wd
            else -> line is ExpenseLine.Exp && line.e.categoryId == filter
        }
        val matchesQuery = q.isEmpty() || when (line) {
            is ExpenseLine.Exp -> listOf(line.e.categoryName, line.e.item, line.e.note, supplierNames[line.e.supplierId] ?: "")
                .any { it.contains(q, ignoreCase = true) }
            is ExpenseLine.Wd -> listOf(WITHDRAWAL_LABEL, line.w.employeeName, line.w.note).any { it.contains(q, ignoreCase = true) }
        }
        matchesFilter && matchesQuery
    }
    val todayEpoch = LocalDate.now().toEpochDay()
    val isCurrentMonth = java.time.YearMonth.now() == month

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 100.dp)) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("ابحث في المصروفات...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Olive) },
                    trailingIcon = if (query.isNotEmpty()) ({
                        IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "مسح البحث") }
                    }) else null,
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Ivory,
                        focusedContainerColor = Ivory,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                val wdTotal = withdrawals.sumOf { it.amount }
                val monthTotal = expenses.sumOf { it.amount } + wdTotal
                Box(Modifier.padding(top = 12.dp)) {
                    if (isCurrentMonth) {
                        val todayTotal = lines.filter { it.date == todayEpoch }.sumOf { it.amount }
                        TotalBanner(
                            "مصروفات اليوم",
                            todayTotal,
                            ExpenseRed,
                            caption = "مصروفات الشهر: ${formatMoney(monthTotal)}" +
                                if (wdTotal > 0) " · منها سحبيات ${formatMoney(wdTotal)}" else "",
                        )
                    } else {
                        TotalBanner(
                            "مصروفات الشهر",
                            monthTotal,
                            ExpenseRed,
                            caption = if (wdTotal > 0) "منها سحبيات موظفين ${formatMoney(wdTotal)}" else null,
                        )
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        item { FilterPill("الكل", filter == null) { filter = null } }
                        items(chipCategories, key = { it.id }) { c ->
                            FilterPill("${categoryEmoji(c.name)} ${c.name}", filter == c.id) { filter = if (filter == c.id) null else c.id }
                        }
                        if (withdrawals.isNotEmpty()) {
                            item { FilterPill("👤 سحبيات", filter == WITHDRAWAL_ID) { filter = if (filter == WITHDRAWAL_ID) null else WITHDRAWAL_ID } }
                        }
                    }
                    IconButton(onClick = { managingCategories = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = "إدارة الفئات", tint = Olive)
                    }
                }
            }
            if (lines.isEmpty()) {
                item { EmptyState("لا توجد مصروفات في هذا الشهر.\nاضغط \"إضافة مصروف\" للبدء.") }
            } else if (shown.isEmpty()) {
                item { EmptyState("ما فيه نتائج تطابق البحث.") }
            }
            shown.groupBy { it.date }.forEach { (day, list) ->
                item(key = "day-$day") { DayHeader(day, list.sumOf { it.amount }) }
                items(list, key = { it.key }) { line ->
                    if (line is ExpenseLine.Wd) {
                        val w = line.w
                        EntryRow(
                            title = "$WITHDRAWAL_LABEL · ${w.employeeName}",
                            subtitle = listOf("تُخصم من الراتب", w.note).filter { it.isNotBlank() }.joinToString(" • "),
                            amount = formatMoney(w.amount),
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
                            leading = { EmojiBadge("👤", SalaryBlue) },
                        )
                        return@items
                    }
                    val e = (line as ExpenseLine.Exp).e
                    val supplier = e.supplierId?.let { supplierNames[it] }
                    val name = e.item.ifBlank { e.categoryName }
                    EntryRow(
                        title = if (supplier != null) "$name ($supplier)" else name,
                        subtitle = listOfNotNull(
                            e.categoryName.takeIf { e.item.isNotBlank() },
                            e.quantity?.let { formatQuantity(it, e.unit) },
                            "آجل".takeIf { e.credit },
                            e.note.ifBlank { null },
                        ).joinToString(" • "),
                        amount = formatMoney(e.amount),
                        amountColor = ExpenseRed,
                        onClick = { editing = e },
                        onDelete = { deleting = e },
                        leading = { EmojiBadge(categoryEmoji(e.categoryName), ExpenseRed) },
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
            text = { Text("إضافة مصروف", fontWeight = FontWeight.Bold) },
            containerColor = Terracotta,
            contentColor = androidx.compose.ui.graphics.Color.White,
            shape = RoundedCornerShape(20.dp),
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

    val save: () -> Unit = {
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
    }
    var showDetails by remember {
        mutableStateOf(initial.item.isNotBlank() || initial.quantity != null || initial.supplierId != null)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Paper,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (initial.id == 0L) "إضافة مصروف جديد" else "تعديل مصروف",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
            )
            if (heard != null) HeardBanner(heard)

            // Category tiles: picture + name, the chosen one in terracotta.
            Text(
                "نوع المصروف",
                style = MaterialTheme.typography.labelLarge,
                color = if (showErrors && categoryMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories, key = { it.id }) { c ->
                    CategoryTile(c.name, categoryEmoji(c.name), categoryId == c.id) { categoryId = c.id }
                }
                item(key = "wd") {
                    CategoryTile(WITHDRAWAL_LABEL, "👤", isWithdrawal) { categoryId = WITHDRAWAL_ID }
                }
                item(key = "new") {
                    CategoryTile("فئة جديدة", "➕", categoryId == NEW_CATEGORY_ID) { categoryId = NEW_CATEGORY_ID }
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
                    style = MaterialTheme.typography.labelLarge,
                    color = if (showErrors && employeeMissing) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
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

            // Big amount display, typed with the keypad below.
            val amountColor = if (showErrors && amount == null) MaterialTheme.colorScheme.error else Ink
            Box(
                Modifier.fillMaxWidth().background(Ivory, RoundedCornerShape(24.dp))
                    .border(1.dp, if (showErrors && amount == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("المبلغ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${displayTypedAmount(amountText.toAsciiDigits())} $CURRENCY",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (amountText.isEmpty()) MaterialTheme.colorScheme.outline else amountColor,
                        maxLines = 1,
                    )
                }
            }
            AmountKeypad { key -> amountText = typeAmountKey(amountText.toAsciiDigits(), key) }

            DateField(date) { date = it }
            NoteField(note) { note = it }

            if (isWithdrawal) {
                Text(
                    "تنسجل على الموظف وتنخصم من راتبه مباشرة، وتطلع في قسم الموظفين والتقرير مرة وحدة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                TextButton(onClick = { showDetails = !showDetails }) {
                    Text(
                        if (showDetails) "إخفاء الصنف والكمية والمورد ▴" else "الصنف والكمية والمورد (اختياري) ▾",
                        color = Olive,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (showDetails) {
                    Text(
                        "الكمية تُجمع في قسم الكميات، مثل 50 كيس فول".localDigits(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            "المورد",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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

            Button(
                onClick = save,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                modifier = Modifier.fillMaxWidth().height(58.dp),
            ) {
                Text("حفظ العملية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (showErrors) {
                Text(
                    when {
                        categoryMissing -> "اختر نوع المصروف"
                        amount == null -> "اكتب المبلغ"
                        employeeMissing -> "اختر الموظف"
                        newNameMissing -> "اكتب اسم الفئة الجديدة"
                        else -> "تأكد من الكمية"
                    },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Ivory,
            selectedContainerColor = Terracotta,
            selectedLabelColor = androidx.compose.ui.graphics.Color.White,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = Terracotta,
        ),
    )
}

/** One tile in the category row of the add-expense sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryTile(name: String, emoji: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) TerracottaSoft else Ivory,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Terracotta else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(84.dp),
    ) {
        Column(
            Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(emoji, fontSize = 24.sp)
            Text(
                name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Terracotta else Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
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
