package com.ibrahim.restaurantbook.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibrahim.restaurantbook.data.HealthCard
import java.time.LocalDate

const val EXPIRY_WARNING_DAYS = 30

data class ExpiryStatus(val text: String, val color: Color, val urgent: Boolean)

fun expiryStatus(epochDay: Long?): ExpiryStatus? {
    if (epochDay == null) return null
    val days = daysUntil(epochDay)
    return when {
        days < 0 -> ExpiryStatus("منتهي منذ ${-days} يوم", LossRed, true)
        days == 0L -> ExpiryStatus("ينتهي اليوم", LossRed, true)
        days <= EXPIRY_WARNING_DAYS -> ExpiryStatus("باقي $days يوم", WarnAmber, true)
        else -> ExpiryStatus("ساري · باقي $days يوم", ProfitGreen, false)
    }
}

/** The earliest of a card's two dates, used to sort the most urgent first. */
private fun HealthCard.nextExpiry(): Long = listOfNotNull(cardExpiry, courseExpiry).minOrNull() ?: Long.MAX_VALUE

fun HealthCard.needsAttention(): Boolean =
    expiryStatus(cardExpiry)?.urgent == true || expiryStatus(courseExpiry)?.urgent == true

@Composable
fun HealthCardsScreen(vm: MainViewModel) {
    val cards by vm.healthCards.collectAsStateWithLifecycle()
    val employees by vm.employees.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<HealthCard?>(null) }
    var deleting by remember { mutableStateOf<HealthCard?>(null) }
    val sorted = cards.sortedBy { it.nextExpiry() }
    val attention = cards.count { it.needsAttention() }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (cards.isNotEmpty()) {
                item {
                    AppCard(container = if (attention > 0) BrassSoft else TerracottaSoft) {
                        Text(
                            if (attention > 0) "$attention ${if (attention == 1) "كرت يحتاج" else "كروت تحتاج"} تجديد (منتهي أو باقي أقل من $EXPIRY_WARNING_DAYS يوم)"
                            else "كل الكروت سارية ✓",
                            modifier = Modifier.padding(14.dp),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            } else {
                item { EmptyState("سجّل الكروت الصحية للعاملين:\nالاسم وتاريخ انتهاء الكرت وتاريخ انتهاء الدراسة.") }
            }
            items(sorted, key = { it.id }) { c ->
                AppCard(onClick = { editing = c }) {
                    Column(Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(Icons.Filled.AccountBox, if (c.needsAttention()) LossRed else Terracotta)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                c.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { deleting = c }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.outline)
                            }
                        }
                        ExpiryLine("الكرت الصحي", c.cardExpiry)
                        ExpiryLine("الدراسة", c.courseExpiry)
                        if (c.note.isNotBlank()) {
                            Text(c.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { editing = HealthCard(name = "", cardExpiry = null, courseExpiry = null) },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("إضافة كرت") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    editing?.let { c ->
        HealthCardDialog(c, employees.filter { !it.archived }.map { it.name }, onDismiss = { editing = null }) {
            vm.saveHealthCard(it)
            editing = null
        }
    }
    deleting?.let { c ->
        ConfirmDeleteDialog("حذف كرت ${c.name}؟", onConfirm = { vm.deleteHealthCard(c) }, onDismiss = { deleting = null })
    }
}

@Composable
private fun ExpiryLine(label: String, epochDay: Long?) {
    Row(
        Modifier.fillMaxWidth().padding(end = 14.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (epochDay == null) "غير محدد" else formatDateShort(epochDay), style = MaterialTheme.typography.bodyMedium)
        }
        expiryStatus(epochDay)?.let { StatusPill(it.text, it.color) }
    }
}

@Composable
private fun HealthCardDialog(
    initial: HealthCard,
    employeeNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (HealthCard) -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var cardExpiry by remember { mutableStateOf(initial.cardExpiry?.let { LocalDate.ofEpochDay(it) }) }
    var courseExpiry by remember { mutableStateOf(initial.courseExpiry?.let { LocalDate.ofEpochDay(it) }) }
    var note by remember { mutableStateOf(initial.note) }
    var showErrors by remember { mutableStateOf(false) }

    EntryDialog(
        title = if (initial.id == 0L) "كرت صحي جديد" else "تعديل كرت صحي",
        onDismiss = onDismiss,
        onSave = {
            if (name.isBlank()) showErrors = true
            else onSave(
                initial.copy(
                    name = name.trim(),
                    cardExpiry = cardExpiry?.toEpochDay(),
                    courseExpiry = courseExpiry?.toEpochDay(),
                    note = note.trim(),
                ),
            )
        },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("اسم الشخص") },
            singleLine = true,
            isError = showErrors && name.isBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        SuggestionRow(employeeNames.filter { it != name }) { name = it }
        OptionalDateField(cardExpiry, "انتهاء الكرت") { cardExpiry = it }
        OptionalDateField(courseExpiry, "انتهاء الدراسة") { courseExpiry = it }
        NoteField(note) { note = it }
    }
}
