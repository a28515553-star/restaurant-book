package com.ibrahim.restaurantbook.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibrahim.restaurantbook.data.INCOME_CASH
import com.ibrahim.restaurantbook.data.Income
import com.ibrahim.restaurantbook.data.Note
import com.ibrahim.restaurantbook.platform.VoiceParser
import java.time.LocalDate

/** Material "mic" icon (not in material-icons-core). */
val MicIcon: ImageVector by lazy {
    ImageVector.Builder("Mic", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes(
            "M12,14c1.66,0 2.99,-1.34 2.99,-3L15,5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3z" +
                "M17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11L5,11c0,3.41 2.72,6.23 6,6.72L11,21h2v-3.28" +
                "c3.28,-0.48 6,-3.3 6,-6.72h-1.7z",
        ),
        fill = SolidColor(Color.Black),
    ).build()
}

/** Shows the sentence the phone heard, at the top of the prefilled form. */
@Composable
fun HeardBanner(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(TerracottaSoft, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MicIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text("«$text»", style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Voice entry: the returned function opens the phone's speech recognizer (Arabic). What is
 * heard is turned into an expense, income, employee withdrawal or note, and the usual form
 * opens already filled so it can be checked and saved with one tap.
 */
class EntryActions(
    /** Opens the speech recognizer. */
    val voice: () -> Unit,
    /** Opens an empty form of that kind right away (shortcuts on the home screen). */
    val quick: (VoiceParser.Kind) -> Unit,
)

@Composable
fun rememberVoiceEntry(vm: MainViewModel): EntryActions {
    val context = LocalContext.current
    val categories by vm.categories.collectAsStateWithLifecycle()
    val employees by vm.employees.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val units by vm.units.collectAsStateWithLifecycle()
    val suppliers by vm.suppliers.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val activeEmployees = employees.filter { !it.archived }

    var result by remember { mutableStateOf<VoiceParser.Result?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val heard = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (heard.isNullOrBlank()) {
            Toast.makeText(context, "ما سمعت شي، جرّب مرة ثانية", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        result = VoiceParser.parse(
            heard,
            categories = categories.map { it.name },
            employees = activeEmployees.map { it.name },
            knownItems = items,
        )
    }

    result?.let { res ->
        val heardText = res.text.ifBlank { null }
        val date = LocalDate.now().minusDays(res.daysAgo.toLong()).toEpochDay()
        val close = { result = null }
        when (res.kind) {
            VoiceParser.Kind.INCOME -> IncomeDialog(
                initial = Income(
                    amount = res.amount ?: 0.0,
                    date = date,
                    method = res.method ?: INCOME_CASH,
                    source = res.deliveryApp,
                ),
                settings = vm.settings,
                onDismiss = close,
                heard = heardText,
            ) { vm.saveIncome(it); close() }

            VoiceParser.Kind.NOTE -> {
                var text by remember(res) { mutableStateOf(res.note) }
                EntryDialog(
                    title = "ملاحظة جديدة",
                    onDismiss = close,
                    onSave = {
                        if (text.isNotBlank()) vm.saveNote(Note(text = text.trim(), createdAt = LocalDate.now().toEpochDay()))
                        close()
                    },
                ) {
                    if (heardText != null) HeardBanner(heardText)
                    OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth())
                }
            }

            VoiceParser.Kind.EXPENSE, VoiceParser.Kind.WITHDRAWAL -> {
                val isWithdrawal = res.kind == VoiceParser.Kind.WITHDRAWAL
                // Category: said out loud, else the one this item was bought under before.
                val categoryId = when {
                    isWithdrawal -> WITHDRAWAL_ID
                    res.category != null -> categories.firstOrNull { it.name == res.category }?.id
                    res.item.isNotBlank() -> expenses.firstOrNull { it.item == res.item }?.categoryId
                    else -> null
                } ?: 0L // 0 = not known yet, the form asks for it
                ExpenseDialog(
                    initial = com.ibrahim.restaurantbook.data.ExpenseWithCategory(
                        id = 0,
                        categoryId = categoryId,
                        categoryName = "",
                        amount = res.amount ?: 0.0,
                        date = date,
                        note = "",
                        item = res.item,
                        quantity = res.quantity,
                        unit = res.unit,
                        supplierId = null,
                        credit = false,
                        isFoodCost = false,
                    ),
                    categories = categories,
                    units = units,
                    knownItems = items,
                    suppliers = suppliers,
                    employees = activeEmployees,
                    initialEmployee = res.employee,
                    onDismiss = close,
                    onSave = { newCategoryName, expense ->
                        if (expense.categoryId == NEW_CATEGORY_ID) {
                            vm.addCategory(newCategoryName) { id -> vm.saveExpense(expense.copy(categoryId = id)) }
                        } else {
                            vm.saveExpense(expense)
                        }
                        close()
                    },
                    onSaveWithdrawal = { w -> vm.saveWithdrawal(w.copy(id = 0)); close() },
                    heard = heardText,
                )
            }
        }
    }

    val voice: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "تكلّم… مثل: اشتريت 5 كيس فول بـ300")
        try {
            launcher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "التعرف على الصوت غير متوفر في هذا الجوال. ثبّت تطبيق Google.", Toast.LENGTH_LONG).show()
        }
    }
    return EntryActions(voice = voice, quick = { kind -> result = VoiceParser.Result(kind = kind, text = "") })
}
