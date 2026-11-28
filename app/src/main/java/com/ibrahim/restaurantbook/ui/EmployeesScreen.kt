package com.ibrahim.restaurantbook.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibrahim.restaurantbook.data.Employee
import com.ibrahim.restaurantbook.data.Salary
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun EmployeesScreen(vm: MainViewModel) {
    val month by vm.month.collectAsStateWithLifecycle()
    val statuses by vm.employeeStatuses.collectAsStateWithLifecycle()
    val hidden by vm.salariesHidden.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var editingEmployee by remember { mutableStateOf<Employee?>(null) }
    var openEmployeeId by remember { mutableStateOf<Long?>(null) }
    var editingWithdrawal by remember { mutableStateOf<Salary?>(null) }

    val active = statuses.filter { !it.employee.archived }
    val archived = statuses.filter { it.employee.archived }
    fun money(v: Double) = if (hidden) HIDDEN_AMOUNT else formatAmount(v)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp)) {
            item {
                TotalBanner(
                    "مسحوبات الموظفين هذا الشهر",
                    statuses.sumOf { it.withdrawn },
                    SalaryBlue,
                    caption = "مجموع الرواتب الشهرية: ${money(active.sumOf { it.employee.monthlySalary })}",
                )
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { vm.setSalariesHidden(!hidden) }) {
                        Icon(if (hidden) Icons.Filled.Lock else Icons.Outlined.Lock, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (hidden) "إظهار الرواتب" else "إخفاء الرواتب")
                    }
                }
            }
            if (statuses.isEmpty()) {
                item { EmptyState("أضف موظفيك ورواتبهم الشهرية،\nثم سجّل كل سحب يأخذه الموظف.") }
            }
            items(active, key = { it.employee.id }) { s ->
                EmployeeCard(
                    status = s,
                    hidden = hidden,
                    onOpen = { openEmployeeId = s.employee.id },
                    onWithdraw = {
                        editingWithdrawal = Salary(employeeName = s.employee.name, amount = 0.0, date = defaultDateFor(month).toEpochDay())
                    },
                )
            }
            if (archived.isNotEmpty()) {
                item { SectionTitle("موظفون سابقون") }
                items(archived, key = { it.employee.id }) { s ->
                    EmployeeCard(s, hidden, onOpen = { openEmployeeId = s.employee.id }, onWithdraw = null)
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = {
                editingEmployee = Employee(name = "", monthlySalary = 0.0, startDate = month.atDay(1).toEpochDay())
            },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("إضافة موظف") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    editingEmployee?.let { e ->
        val original = statuses.firstOrNull { it.employee.id == e.id }?.employee
        EmployeeDialog(
            initial = e,
            onDismiss = { editingEmployee = null },
            onDelete = original?.let { orig ->
                {
                    vm.deleteEmployee(orig)
                    editingEmployee = null
                    openEmployeeId = null
                }
            },
            onSave = { updated ->
                vm.saveEmployee(original, updated) { ok ->
                    if (ok) editingEmployee = null
                    else Toast.makeText(context, "يوجد موظف بنفس الاسم", Toast.LENGTH_LONG).show()
                }
            },
        )
    }

    openEmployeeId?.let { id ->
        val s = statuses.firstOrNull { it.employee.id == id }
        if (s == null) {
            openEmployeeId = null
        } else if (editingEmployee == null && editingWithdrawal == null) {
            EmployeeDetailDialog(
                status = s,
                hidden = hidden,
                month = month,
                onDismiss = { openEmployeeId = null },
                onEditEmployee = { editingEmployee = s.employee },
                onAddWithdrawal = {
                    editingWithdrawal = Salary(employeeName = s.employee.name, amount = 0.0, date = defaultDateFor(month).toEpochDay())
                },
                onEditWithdrawal = { editingWithdrawal = it },
                onDeleteWithdrawal = { vm.deleteWithdrawal(it) },
            )
        }
    }

    editingWithdrawal?.let { w ->
        WithdrawalDialog(w, onDismiss = { editingWithdrawal = null }) {
            vm.saveWithdrawal(it)
            editingWithdrawal = null
        }
    }
}

@Composable
private fun EmployeeCard(status: EmployeeStatus, hidden: Boolean, onOpen: () -> Unit, onWithdraw: (() -> Unit)?) {
    val e = status.employee
    val advance = status.remaining < 0
    fun money(v: Double) = if (hidden) HIDDEN_AMOUNT else formatAmount(v)
    AppCard(Modifier.padding(vertical = 4.dp), onClick = onOpen) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Filled.Person, SalaryBlue)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "الراتب: ${money(e.monthlySalary)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (advance) StatusPill("سلفة", LossRed)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LabeledValue("المسحوب هذا الشهر", money(status.withdrawn), SalaryBlue)
            if (status.carriedAdvance > 0) {
                LabeledValue("سلفة من الأشهر السابقة", if (hidden) HIDDEN_AMOUNT else formatSigned(-status.carriedAdvance), LossRed)
            }
            LabeledValue(
                if (advance) "سلفة عليه" else "الباقي له",
                if (hidden) HIDDEN_AMOUNT else formatSigned(status.remaining),
                if (advance) LossRed else ProfitGreen,
                big = true,
            )
            if (onWithdraw != null) {
                FilledTonalButton(onClick = onWithdraw, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("تسجيل سحب")
                }
            }
        }
    }
}

@Composable
private fun LabeledValue(label: String, value: String, color: Color, big: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = if (big) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (big) FontWeight.Bold else null,
        )
        Text(
            value,
            color = color,
            fontWeight = FontWeight.Bold,
            style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun EmployeeDetailDialog(
    status: EmployeeStatus,
    hidden: Boolean,
    month: YearMonth,
    onDismiss: () -> Unit,
    onEditEmployee: () -> Unit,
    onAddWithdrawal: () -> Unit,
    onEditWithdrawal: (Salary) -> Unit,
    onDeleteWithdrawal: (Salary) -> Unit,
) {
    var deleting by remember { mutableStateOf<Salary?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(status.employee.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "سحوبات ${formatMonth(month)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (status.withdrawals.isEmpty()) {
                    Text("لا توجد سحوبات في هذا الشهر", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                status.withdrawals.forEach { w ->
                    EntryRow(
                        title = formatDay(w.date),
                        subtitle = w.note,
                        amount = if (hidden) HIDDEN_AMOUNT else formatAmount(w.amount),
                        amountColor = SalaryBlue,
                        onClick = { onEditWithdrawal(w) },
                        onDelete = { deleting = w },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    FilledTonalButton(onClick = onAddWithdrawal, modifier = Modifier.weight(1f)) { Text("سحب جديد") }
                    OutlinedButton(onClick = onEditEmployee, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Edit, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("تعديل")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } },
    )
    deleting?.let { w ->
        ConfirmDeleteDialog(
            message = "حذف سحب بمبلغ ${formatAmount(w.amount)}؟",
            onConfirm = { onDeleteWithdrawal(w) },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun EmployeeDialog(
    initial: Employee,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (Employee) -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var salaryText by remember { mutableStateOf(if (initial.monthlySalary > 0) initial.monthlySalary.toInputText() else "") }
    var start by remember { mutableStateOf(LocalDate.ofEpochDay(initial.startDate)) }
    var archived by remember { mutableStateOf(initial.archived) }
    var showErrors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val salary = if (salaryText.isBlank()) 0.0 else parseAmount(salaryText)

    EntryDialog(
        title = if (initial.id == 0L) "موظف جديد" else "تعديل موظف",
        onDismiss = onDismiss,
        onSave = {
            if (name.isBlank() || salary == null) showErrors = true
            else onSave(
                initial.copy(
                    name = name.trim(),
                    monthlySalary = salary,
                    startDate = start.withDayOfMonth(1).toEpochDay(),
                    archived = archived,
                ),
            )
        },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("اسم الموظف") },
            singleLine = true,
            isError = showErrors && name.isBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        AmountField(salaryText, { salaryText = it }, isError = showErrors && salary == null, label = "الراتب الشهري")
        DateField(start, label = "يُحسب الراتب من شهر") { start = it }
        Text(
            "كل سحب ينخصم من راتب الشهر. إذا زادت السحوبات عن الراتب يصير الفرق سلفة على الموظف وتنتقل للشهر التالي.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (initial.id != 0L) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = archived, onCheckedChange = { archived = it })
                Text("موظف سابق (ترك العمل)")
            }
            if (onDelete != null) {
                TextButton(onClick = { confirmDelete = true }) { Text("حذف الموظف وكل سحوباته", color = LossRed) }
            }
        }
    }
    if (confirmDelete && onDelete != null) {
        ConfirmDeleteDialog(
            message = "سيُحذف ${initial.name} وكل سحوباته نهائياً. للاحتفاظ بالسجل اختر \"موظف سابق\" بدلاً من الحذف.",
            onConfirm = onDelete,
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun WithdrawalDialog(initial: Salary, onDismiss: () -> Unit, onSave: (Salary) -> Unit) {
    var amountText by remember { mutableStateOf(if (initial.id == 0L) "" else initial.amount.toInputText()) }
    var date by remember { mutableStateOf(LocalDate.ofEpochDay(initial.date)) }
    var note by remember { mutableStateOf(initial.note) }
    var showErrors by remember { mutableStateOf(false) }
    val amount = parseAmount(amountText)

    EntryDialog(
        title = if (initial.id == 0L) "سحب: ${initial.employeeName}" else "تعديل سحب: ${initial.employeeName}",
        onDismiss = onDismiss,
        onSave = {
            if (amount == null) showErrors = true
            else onSave(initial.copy(amount = amount, date = date.toEpochDay(), note = note.trim()))
        },
    ) {
        AmountField(amountText, { amountText = it }, isError = showErrors && amount == null)
        DateField(date) { date = it }
        NoteField(note) { note = it }
    }
}
