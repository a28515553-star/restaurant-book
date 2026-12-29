package com.ibrahim.restaurantbook.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.text.input.KeyboardType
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
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibrahim.restaurantbook.data.CleaningDuty
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Cleaning days of the workers' housing. */
private val CLEANING_DAYS = setOf(DayOfWeek.SATURDAY, DayOfWeek.TUESDAY)

private val dayName = DateTimeFormatter.ofPattern("EEEE", Locale.forLanguageTag("ar"))
private val numericDate = DateTimeFormatter.ofPattern("d/M/yyyy", Locale.ENGLISH)

/** First Saturday or Tuesday on or after [from] that has nobody assigned yet. */
fun nextCleaningDay(from: LocalDate, taken: Set<Long>): LocalDate {
    var d = from
    while (d.dayOfWeek !in CLEANING_DAYS || d.toEpochDay() in taken) d = d.plusDays(1)
    return d
}

fun cleaningMessage(duty: CleaningDuty): String {
    val d = LocalDate.ofEpochDay(duty.date)
    return "🧹 تنبيه نظافة السكن\n" +
        "يوم ${dayName.format(d)} الموافق ${numericDate.format(d)}\n" +
        "النظافة على: ${duty.name}"
}

fun cleaningScheduleMessage(duties: List<CleaningDuty>): String =
    "🧹 جدول نظافة السكن\n\n" + duties.joinToString("\n") { duty ->
        val d = LocalDate.ofEpochDay(duty.date)
        "• ${dayName.format(d)} ${numericDate.format(d)}: ${duty.name}"
    }

/** Opens WhatsApp (or WhatsApp Business) with the text ready; the user picks the workers' group and presses send. */
fun sendToWhatsApp(context: Context, text: String) {
    val base = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
        try {
            context.startActivity(Intent(base).setPackage(pkg))
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
    context.startActivity(Intent.createChooser(base, "إرسال جدول النظافة"))
}

/**
 * Turns what the user typed into an international number for wa.me, assuming Saudi numbers:
 * 05XXXXXXXX or 5XXXXXXXX → 9665XXXXXXXX, 00… → …, other digits kept as they are.
 */
fun normalizePhone(raw: String): String? {
    var d = raw.toAsciiDigits().filter { it.isDigit() }
    if (d.startsWith("00")) d = d.drop(2)
    if (d.length == 10 && d.startsWith("05")) d = "966" + d.drop(1)
    if (d.length == 9 && d.startsWith("5")) d = "966$d"
    return d.takeIf { it.length >= 8 }
}

/** Opens the WhatsApp chat with that number and the message typed in; only "send" is left to press. */
fun sendToWhatsAppNumber(context: Context, phone: String, text: String) {
    val number = normalizePhone(phone) ?: return sendToWhatsApp(context, text)
    val uri = Uri.parse("https://wa.me/$number?text=" + Uri.encode(text))
    for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b", null)) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).also { if (pkg != null) it.setPackage(pkg) })
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
}

@Composable
fun CleaningScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val duties by vm.cleaning.collectAsStateWithLifecycle()
    val employees by vm.employees.collectAsStateWithLifecycle()
    val phones by vm.workerPhones.collectAsStateWithLifecycle()
    val today = LocalDate.now().toEpochDay()
    val upcoming = duties.filter { it.date >= today }
    val past = duties.filter { it.date < today }.sortedByDescending { it.date }.take(8)
    val taken = duties.map { it.date }.toSet()

    // Who cleaned longest ago comes first, so taking turns is one tap.
    val lastTurn = duties.groupBy { it.name }.mapValues { (_, v) -> v.maxOf { it.date } }
    val names = (employees.filter { !it.archived }.map { it.name } + lastTurn.keys).distinct()
        .sortedBy { lastTurn[it] ?: Long.MIN_VALUE }

    var editing by remember { mutableStateOf<CleaningDuty?>(null) }
    var deleting by remember { mutableStateOf<CleaningDuty?>(null) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                AppCard(container = TerracottaSoft) {
                    Column(Modifier.padding(16.dp)) {
                        Text("النظافة كل سبت وثلاثاء", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "اكتب اسم الشخص ورقمه، والتطبيق يحدد اليوم الجاي ويفتح الواتساب على رقمه والرسالة جاهزة، ما عليك إلا تضغط إرسال. وزر القروب يرسلها لقروب العمال.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        if (upcoming.isNotEmpty()) {
                            Button(
                                onClick = { sendToWhatsApp(context, cleaningScheduleMessage(upcoming)) },
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                                Text("  إرسال الجدول كامل للواتساب")
                            }
                        }
                    }
                }
            }
            if (duties.isEmpty()) {
                item { EmptyState("ما فيه أدوار نظافة بعد.\nاضغط \"إضافة دور\" واكتب اسم الشخص.") }
            }
            if (upcoming.isNotEmpty()) item { SectionTitle("الأدوار الجاية") }
            items(upcoming, key = { it.id }) { d ->
                val phone = phones[d.name]
                DutyRow(
                    d, isToday = d.date == today, onClick = { editing = d },
                    onSendPerson = phone?.let { { sendToWhatsAppNumber(context, it, cleaningMessage(d)) } },
                    onSend = { sendToWhatsApp(context, cleaningMessage(d)) },
                    onDelete = { deleting = d },
                )
            }
            if (past.isNotEmpty()) item { SectionTitle("آخر الأدوار") }
            items(past, key = { it.id }) { d ->
                DutyRow(d, isToday = false, past = true, onClick = { editing = d }, onSendPerson = null, onSend = null, onDelete = { deleting = d })
            }
        }
        ExtendedFloatingActionButton(
            onClick = {
                editing = CleaningDuty(name = "", date = nextCleaningDay(LocalDate.now(), taken).toEpochDay())
            },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("إضافة دور") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    editing?.let { d ->
        var name by remember(d) { mutableStateOf(d.name) }
        var date by remember(d) { mutableStateOf(LocalDate.ofEpochDay(d.date)) }
        var showError by remember(d) { mutableStateOf(false) }
        var phone by remember(d) { mutableStateOf(phones[d.name] ?: "") }
        val phoneInvalid = phone.isNotBlank() && normalizePhone(phone) == null
        val othersTaken = duties.filter { it.id != d.id }.map { it.date }.toSet()
        EntryDialog(
            title = if (d.id == 0L) "دور نظافة جديد" else "تعديل دور النظافة",
            onDismiss = { editing = null },
            onSave = {
                if (name.isBlank() || phoneInvalid) showError = true
                else {
                    val saved = d.copy(name = name.trim(), date = date.toEpochDay())
                    vm.saveCleaning(saved)
                    if (phone.trim() != (phones[saved.name] ?: "")) vm.savePhone(saved.name, phone)
                    editing = null
                    if (d.id == 0L) {
                        if (phone.isNotBlank()) sendToWhatsAppNumber(context, phone, cleaningMessage(saved))
                        else sendToWhatsApp(context, cleaningMessage(saved))
                    }
                }
            },
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("اسم الشخص") },
                singleLine = true,
                isError = showError && name.isBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
            SuggestionRow(names.filter { it != name }.take(12)) { picked ->
                name = picked
                phones[picked]?.let { phone = it }
            }
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("رقم الواتساب (مثل 05xxxxxxxx)") },
                singleLine = true,
                isError = showError && phoneInvalid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth(),
            )
            DateField(date, "يوم النظافة") { date = it }
            Text(
                "يوم ${dayName.format(date)} الموافق ${numericDate.format(date)}" +
                    if (date.toEpochDay() in othersTaken) " (فيه شخص ثاني بنفس اليوم)" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { date = nextCleaningDay(LocalDate.now(), othersTaken) }) {
                    Text("أقرب يوم فاضي")
                }
            }
            if (d.id == 0L) {
                Text(
                    if (phone.isNotBlank()) "بعد الحفظ ينفتح الواتساب على رقم $name والرسالة جاهزة، اضغط إرسال."
                    else "بعد الحفظ تنفتح الرسالة في الواتساب، اختر قروب العمال.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    deleting?.let { d ->
        ConfirmDeleteDialog("حذف دور ${d.name}؟", onConfirm = { vm.deleteCleaning(d) }, onDismiss = { deleting = null })
    }
}

@Composable
private fun DutyRow(
    d: CleaningDuty,
    isToday: Boolean,
    past: Boolean = false,
    onClick: () -> Unit,
    onSendPerson: (() -> Unit)?,
    onSend: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    val date = LocalDate.ofEpochDay(d.date)
    AppCard(onClick = onClick, container = if (isToday) BrassSoft else Color.White) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Filled.DateRange, if (past) Ink else Terracotta)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    (if (isToday) "اليوم · " else "") + "${dayName.format(date)} ${numericDate.format(date)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onSendPerson != null) {
                IconButton(onClick = onSendPerson) {
                    Icon(Icons.Filled.Person, contentDescription = "إرسال له على الواتساب", tint = ProfitGreen)
                }
            }
            if (onSend != null) {
                IconButton(onClick = onSend) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال لقروب العمال", tint = Terracotta)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.outline)
            }
        }
    }
}
