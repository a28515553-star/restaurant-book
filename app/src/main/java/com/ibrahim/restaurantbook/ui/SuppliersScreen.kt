package com.ibrahim.restaurantbook.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibrahim.restaurantbook.data.Supplier
import com.ibrahim.restaurantbook.data.SupplierBalance
import com.ibrahim.restaurantbook.data.SupplierPayment
import java.time.LocalDate

@Composable
fun SuppliersScreen(vm: MainViewModel) {
    val balances by vm.supplierBalances.collectAsStateWithLifecycle()
    val purchases by vm.supplierPurchases.collectAsStateWithLifecycle()
    val payments by vm.supplierPayments.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var editing by remember { mutableStateOf<Supplier?>(null) }
    var openId by remember { mutableStateOf<Long?>(null) }
    var paying by remember { mutableStateOf<SupplierPayment?>(null) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                TotalBanner(
                    "المستحق للموردين",
                    balances.sumOf { it.owed.coerceAtLeast(0.0) },
                    if (balances.any { it.owed > 0 }) LossRed else ProfitGreen,
                    caption = "المشتريات الآجلة ناقص المدفوع لكل مورد",
                )
            }
            if (balances.isEmpty()) {
                item {
                    EmptyState(
                        "أضف الموردين (لحوم، خضار، غاز…).\nعند إضافة مصروف اختر المورد وعلّم \"آجل\" إذا ما دفعت،\nوسجّل الدفعات هنا.",
                    )
                }
            }
            items(balances, key = { it.supplier.id }) { b ->
                AppCard(onClick = { openId = b.supplier.id }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Filled.Person, if (b.owed > 0) LossRed else Terracotta)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(b.supplier.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "آجل ${formatAmount(b.creditPurchases)} · مدفوع ${formatAmount(b.payments)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(if (b.owed > 0) "عليك" else "خالص", style = MaterialTheme.typography.labelMedium)
                            Text(
                                formatAmount(b.owed.coerceAtLeast(0.0)),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (b.owed > 0) LossRed else ProfitGreen,
                            )
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { editing = Supplier(name = "") },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("إضافة مورد") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    openId?.let { id ->
        val b = balances.firstOrNull { it.supplier.id == id }
        if (b == null) {
            openId = null
        } else if (editing == null && paying == null) {
            SupplierDetailDialog(
                balance = b,
                purchases = purchases.filter { it.supplierId == id && it.credit },
                payments = payments.filter { it.supplierId == id },
                onDismiss = { openId = null },
                onEdit = { editing = b.supplier },
                onPay = {
                    paying = SupplierPayment(
                        supplierId = id,
                        amount = b.owed.coerceAtLeast(0.0),
                        date = LocalDate.now().toEpochDay(),
                    )
                },
                onDeletePayment = { vm.deletePayment(it) },
                onCall = {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${b.supplier.phone}")))
                },
            )
        }
    }

    editing?.let { s ->
        SupplierDialog(
            initial = s,
            onDismiss = { editing = null },
            onDelete = if (s.id != 0L) ({ vm.deleteSupplier(s); editing = null; openId = null }) else null,
        ) { updated ->
            vm.saveSupplier(updated) { ok ->
                if (ok) editing = null else Toast.makeText(context, "يوجد مورد بنفس الاسم", Toast.LENGTH_LONG).show()
            }
        }
    }

    paying?.let { p ->
        PaymentDialog(p, onDismiss = { paying = null }) {
            vm.savePayment(it)
            paying = null
        }
    }
}

@Composable
private fun SupplierDetailDialog(
    balance: SupplierBalance,
    purchases: List<com.ibrahim.restaurantbook.data.ExpenseWithCategory>,
    payments: List<SupplierPayment>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onPay: () -> Unit,
    onDeletePayment: (SupplierPayment) -> Unit,
    onCall: () -> Unit,
) {
    var deleting by remember { mutableStateOf<SupplierPayment?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(balance.supplier.name, modifier = Modifier.weight(1f))
                if (balance.supplier.phone.isNotBlank()) {
                    IconButton(onClick = onCall) { Icon(Icons.Filled.Call, contentDescription = "اتصال") }
                }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "المستحق: ${formatAmount(balance.owed.coerceAtLeast(0.0))}",
                    fontWeight = FontWeight.Bold,
                    color = if (balance.owed > 0) LossRed else ProfitGreen,
                )
                SectionTitle("مشتريات آجلة")
                if (purchases.isEmpty()) Text("لا يوجد", color = MaterialTheme.colorScheme.onSurfaceVariant)
                purchases.forEach { e ->
                    Row {
                        Text("${formatDateShort(e.date)} · ${e.categoryName}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(formatAmount(e.amount), fontWeight = FontWeight.Bold, color = ExpenseRed)
                    }
                }
                SectionTitle("الدفعات")
                if (payments.isEmpty()) Text("لا يوجد", color = MaterialTheme.colorScheme.onSurfaceVariant)
                payments.forEach { p ->
                    EntryRow(
                        title = formatDateShort(p.date),
                        subtitle = p.note,
                        amount = formatAmount(p.amount),
                        amountColor = ProfitGreen,
                        onClick = {},
                        onDelete = { deleting = p },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    FilledTonalButton(onClick = onPay, modifier = Modifier.weight(1f)) { Text("تسجيل دفعة") }
                    OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("تعديل") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } },
    )
    deleting?.let { p ->
        ConfirmDeleteDialog("حذف دفعة ${formatAmount(p.amount)}؟", onConfirm = { onDeletePayment(p) }, onDismiss = { deleting = null })
    }
}

@Composable
private fun SupplierDialog(initial: Supplier, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (Supplier) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var phone by remember { mutableStateOf(initial.phone) }
    var showErrors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    EntryDialog(
        title = if (initial.id == 0L) "مورد جديد" else "تعديل مورد",
        onDismiss = onDismiss,
        onSave = { if (name.isBlank()) showErrors = true else onSave(initial.copy(name = name.trim(), phone = phone.trim())) },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("اسم المورد") },
            singleLine = true,
            isError = showErrors && name.isBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("رقم الجوال (اختياري)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
        )
        if (onDelete != null) {
            TextButton(onClick = { confirmDelete = true }) { Text("حذف المورد", color = LossRed) }
        }
    }
    if (confirmDelete && onDelete != null) {
        ConfirmDeleteDialog(
            "حذف ${initial.name} ودفعاته؟ مشترياته تبقى في المصروفات.",
            onConfirm = onDelete,
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun PaymentDialog(initial: SupplierPayment, onDismiss: () -> Unit, onSave: (SupplierPayment) -> Unit) {
    var amountText by remember { mutableStateOf(if (initial.amount > 0) initial.amount.toInputText() else "") }
    var date by remember { mutableStateOf(LocalDate.ofEpochDay(initial.date)) }
    var note by remember { mutableStateOf(initial.note) }
    var showErrors by remember { mutableStateOf(false) }
    val amount = parseAmount(amountText)
    EntryDialog(
        title = "دفعة للمورد",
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
