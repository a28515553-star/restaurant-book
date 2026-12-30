package com.ibrahim.restaurantbook.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibrahim.restaurantbook.data.Category
import com.ibrahim.restaurantbook.data.Expense
import com.ibrahim.restaurantbook.data.ExpenseWithCategory
import com.ibrahim.restaurantbook.data.INCOME_CARD
import com.ibrahim.restaurantbook.data.INCOME_CASH
import com.ibrahim.restaurantbook.data.INCOME_DELIVERY
import com.ibrahim.restaurantbook.data.Income
import com.ibrahim.restaurantbook.data.Salary
import com.ibrahim.restaurantbook.platform.PhotoPrep
import com.ibrahim.restaurantbook.platform.ReceiptReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.abs

/** Material "photo_camera" icon (not in material-icons-core). */
val CameraIcon: ImageVector by lazy {
    ImageVector.Builder("Camera", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes(
            "M12,12m-3.2,0a3.2,3.2 0,1 1,6.4 0a3.2,3.2 0,1 1,-6.4 0" +
                "M9,2L7.17,4L4,4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2L22,6c0,-1.1 -0.9,-2 -2,-2h-3.17L15,2L9,2z" +
                "M12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5z",
        ),
        fill = SolidColor(Color.Black),
    ).build()
}

enum class QuickKind { EXPENSE, INCOME, WITHDRAWAL }

class EntryActions(
    /** Photograph or pick an invoice / daily sheet, read it, review, then save. */
    val scan: () -> Unit,
    /** Opens an empty form of that kind right away (shortcuts on the home screen). */
    val quick: (QuickKind) -> Unit,
)

/** One line read from the photo, as the owner reviews and corrects it before saving. */
internal data class ScanRow(
    val key: Int,
    val kind: ReceiptReader.Kind,
    val include: Boolean,
    val date: LocalDate,
    val amount: Double,
    /** 0 = not known yet (must be picked), NEW_CATEGORY_ID = [newCategory] is created on save. */
    val categoryId: Long,
    val newCategory: String,
    val item: String,
    val quantity: Double?,
    val unit: String,
    val supplierId: Long?,
    val credit: Boolean,
    val note: String,
    val employee: String?,
    val method: String,
    val source: String,
    val commission: Double,
    val duplicate: Boolean,
) {
    fun problem(categories: List<Category>, employees: List<String>): String? = when {
        amount <= 0 -> "اكتب المبلغ"
        kind == ReceiptReader.Kind.WITHDRAWAL && (employee == null || employee !in employees) -> "اختر الموظف"
        kind == ReceiptReader.Kind.EXPENSE && categoryId == NEW_CATEGORY_ID && newCategory.isBlank() -> "اختر نوع المصروف"
        kind == ReceiptReader.Kind.EXPENSE && categoryId != NEW_CATEGORY_ID && categories.none { it.id == categoryId } -> "اختر نوع المصروف"
        else -> null
    }
}

private sealed interface Phase {
    data object Idle : Phase
    data object Choose : Phase
    data class Reading(val thumbs: List<Bitmap>) : Phase
    data class Failed(val message: String, val detail: String? = null) : Phase
    data class Review(val thumbs: List<Bitmap>, val result: ReceiptReader.Result) : Phase
}

private fun String.plain(): String =
    trim().replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')

/** Same name, or one name inside the other (e.g. "محمد" and "محمد علي"). */
private fun <T> List<T>.closest(name: String, nameOf: (T) -> String): T? {
    val n = name.plain()
    if (n.isEmpty()) return null
    return firstOrNull { nameOf(it).plain() == n }
        ?: firstOrNull { val o = nameOf(it).plain(); o.isNotEmpty() && (o.contains(n) || n.contains(o)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberScanEntry(vm: MainViewModel): EntryActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val employees by vm.employees.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val units by vm.units.collectAsStateWithLifecycle()
    val suppliers by vm.suppliers.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val incomes by vm.incomes.collectAsStateWithLifecycle()
    val withdrawals by vm.withdrawals.collectAsStateWithLifecycle()
    val activeEmployees = employees.filter { !it.archived }

    var phase by remember { mutableStateOf<Phase>(Phase.Idle) }
    var quick by remember { mutableStateOf<QuickKind?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    fun read(uris: List<Uri>) {
        job?.cancel()
        job = scope.launch {
            phase = Phase.Reading(emptyList())
            try {
                val photos = withContext(Dispatchers.IO) { uris.mapNotNull { PhotoPrep.load(context, it) } }
                if (photos.isEmpty()) {
                    phase = Phase.Failed("ما قدرت أفتح الصورة. جرّب صورة ثانية.")
                    return@launch
                }
                val thumbs = withContext(Dispatchers.Default) { photos.map { PhotoPrep.thumbnail(it) } }
                phase = Phase.Reading(thumbs)
                val jpegs = withContext(Dispatchers.Default) { photos.map { PhotoPrep.toBase64Jpeg(it) } }
                val readerContext = ReceiptReader.Context(
                    categories = categories.map { it.name },
                    employees = activeEmployees.map { it.name },
                    suppliers = suppliers.map { it.name },
                    knownItems = items,
                    today = LocalDate.now(),
                )
                val provider = vm.settings.readerProvider()
                val result = withContext(Dispatchers.IO) { ReceiptReader.read(provider, vm.settings.readerKey(provider), jpegs, readerContext) }
                phase = if (result.entries.isEmpty()) {
                    Phase.Failed(result.warnings.ifBlank { "ما لقيت مبالغ في الصورة. تأكد إنها واضحة وفيها الأرقام كاملة." })
                } else {
                    Phase.Review(thumbs, result)
                }
            } catch (e: ReceiptReader.ReadError) {
                phase = Phase.Failed(e.message ?: "صار خطأ", e.detail)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                phase = Phase.Failed("صار خطأ غير متوقع. جرّب مرة ثانية.", "${e.javaClass.simpleName}: ${e.message.orEmpty()}".take(200))
            }
        }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) read(listOf(uri)) else phase = Phase.Idle
    }
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        if (uris.isNotEmpty()) read(uris) else phase = Phase.Idle
    }

    fun openCamera() {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("scan_") }?.forEach { it.delete() }
        val file = File(dir, "scan_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        cameraUri = uri
        try {
            takePicture.launch(uri)
        } catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(context, "ما فيه تطبيق كاميرا. اختر الصورة من المعرض.", Toast.LENGTH_LONG).show()
        }
    }

    when (val p = phase) {
        Phase.Idle -> Unit
        Phase.Choose -> ScanSourceSheet(
            vm = vm,
            onDismiss = { phase = Phase.Idle },
            onCamera = { openCamera() },
            onGallery = {
                pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
        )
        is Phase.Reading -> ReadingDialog(p.thumbs) {
            job?.cancel()
            phase = Phase.Idle
        }
        is Phase.Failed -> androidx.compose.material3.AlertDialog(
            onDismissRequest = { phase = Phase.Idle },
            title = { Text("ما اكتملت القراءة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(p.message)
                    if (p.detail != null) {
                        Text(p.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { phase = Phase.Choose }) { Text("صورة ثانية") } },
            dismissButton = { TextButton(onClick = { phase = Phase.Idle }) { Text("إغلاق") } },
        )
        is Phase.Review -> {
            val initialRows = remember(p) {
                buildRows(
                    p.result,
                    categories = categories,
                    employees = activeEmployees.map { it.name },
                    suppliers = suppliers,
                    lastCategoryOf = { item -> expenses.firstOrNull { it.item == item }?.categoryId },
                    commissionFor = { app -> vm.settings.commissionFor(app) },
                    isDuplicate = { kind, date, amount ->
                        val day = date.toEpochDay()
                        when (kind) {
                            ReceiptReader.Kind.EXPENSE -> expenses.any { it.date == day && abs(it.amount - amount) < 0.01 }
                            ReceiptReader.Kind.INCOME -> incomes.any { it.date == day && abs(it.amount - amount) < 0.01 }
                            ReceiptReader.Kind.WITHDRAWAL -> withdrawals.any { it.date == day && abs(it.amount - amount) < 0.01 }
                        }
                    },
                )
            }
            ScanReview(
                vm = vm,
                thumbs = p.thumbs,
                result = p.result,
                initialRows = initialRows,
                categories = categories,
                units = units,
                knownItems = items,
                suppliers = suppliers,
                employees = activeEmployees,
                onDismiss = { phase = Phase.Idle },
                onRetake = { phase = Phase.Choose },
                onSaved = { count ->
                    phase = Phase.Idle
                    Toast.makeText(context, "تم حفظ $count", Toast.LENGTH_SHORT).show()
                },
            )
        }
    }

    // Shortcut forms from the home screen (empty, filled by hand).
    quick?.let { kind ->
        val close = { quick = null }
        val today = LocalDate.now().toEpochDay()
        if (kind == QuickKind.INCOME) {
            IncomeDialog(initial = Income(amount = 0.0, date = today), settings = vm.settings, onDismiss = close) {
                vm.saveIncome(it); close()
            }
        } else {
            ExpenseDialog(
                initial = blankExpense(today, if (kind == QuickKind.WITHDRAWAL) WITHDRAWAL_ID else 0L),
                categories = categories,
                units = units,
                knownItems = items,
                suppliers = suppliers,
                employees = activeEmployees,
                initialEmployee = null,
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
            )
        }
    }

    return EntryActions(scan = { phase = Phase.Choose }, quick = { quick = it })
}

private fun blankExpense(date: Long, categoryId: Long) = ExpenseWithCategory(
    id = 0, categoryId = categoryId, categoryName = "", amount = 0.0, date = date, note = "",
    item = "", quantity = null, unit = "", supplierId = null, credit = false, isFoodCost = false,
)

private fun buildRows(
    result: ReceiptReader.Result,
    categories: List<Category>,
    employees: List<String>,
    suppliers: List<com.ibrahim.restaurantbook.data.Supplier>,
    lastCategoryOf: (String) -> Long?,
    commissionFor: (String) -> Double?,
    isDuplicate: (ReceiptReader.Kind, LocalDate, Double) -> Boolean,
): List<ScanRow> {
    val supplier = suppliers.closest(result.supplier) { it.name }
    val today = LocalDate.now()
    return result.entries.mapIndexed { i, e ->
        val date = (e.date ?: result.date ?: today).let { if (it.isAfter(today)) today else it }
        val known = categories.closest(e.category) { it.name }
        val categoryId = when {
            known != null -> known.id
            e.item.isNotBlank() && lastCategoryOf(e.item) != null -> lastCategoryOf(e.item)!!
            e.category.isNotBlank() -> NEW_CATEGORY_ID
            else -> 0L
        }
        val method = when (e.incomeMethod) {
            "card" -> INCOME_CARD
            "delivery" -> INCOME_DELIVERY
            else -> INCOME_CASH
        }
        val source = if (method == INCOME_DELIVERY) e.deliveryApp else ""
        val percent = if (source.isNotBlank()) commissionFor(source) ?: 0.0 else 0.0
        val supplierNote = if (supplier == null && result.supplier.isNotBlank() && e.kind == ReceiptReader.Kind.EXPENSE) result.supplier else ""
        val duplicate = isDuplicate(e.kind, date, e.amount)
        ScanRow(
            key = i,
            kind = e.kind,
            include = !duplicate,
            date = date,
            amount = e.amount,
            categoryId = categoryId,
            newCategory = if (categoryId == NEW_CATEGORY_ID) e.category else "",
            item = e.item,
            quantity = e.quantity,
            unit = e.unit,
            supplierId = supplier?.id,
            credit = supplier != null && result.onCredit,
            note = listOf(e.note, supplierNote).filter { it.isNotBlank() }.joinToString(" · "),
            employee = employees.closest(e.employee) { it },
            method = method,
            source = source,
            commission = e.amount * percent / 100,
            duplicate = duplicate,
        )
    }
}

/** First step: camera or gallery, and the Claude key if it is not set yet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanSourceSheet(vm: MainViewModel, onDismiss: () -> Unit, onCamera: () -> Unit, onGallery: () -> Unit) {
    var hasKey by remember { mutableStateOf(vm.settings.readerKey(vm.settings.readerProvider()).isNotBlank()) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Paper,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("صوّر فاتورة أو ورقة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            Text(
                "فاتورة مورد، إيصال، أو ورقة الدخل والمصروفات اليومية بخط اليد. أقرأها وأعرض لك البنود تراجعها وتعدّلها، وما ينحفظ شي إلا لما تضغط موافق.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!hasKey) {
                ReaderKeyField(vm) { hasKey = it }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SourceTile("📷", "صوّر الآن", Modifier.weight(1f), onCamera)
                    SourceTile("🖼️", "من الصور\n(حتى ٥ صفحات)", Modifier.weight(1f), onGallery)
                }
                Text(
                    "نصيحة: صوّر الورقة كاملة من فوق، في مكان فيه نور، وبدون ظل.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SourceTile(emoji: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = Ivory,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.height(130.dp),
    ) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(56.dp).background(TerracottaSoft, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                Text(emoji, style = MaterialTheme.typography.headlineSmall)
            }
            Spacer(Modifier.height(8.dp))
            Text(label, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
        }
    }
}

internal fun com.ibrahim.restaurantbook.platform.SettingsStore.readerProvider() =
    if (readerProvider == "CLAUDE") ReceiptReader.Provider.CLAUDE else ReceiptReader.Provider.GEMINI

internal fun com.ibrahim.restaurantbook.platform.SettingsStore.readerKey(p: ReceiptReader.Provider) =
    if (p == ReceiptReader.Provider.CLAUDE) claudeKey else geminiKey

/**
 * Picks the service that reads photos (free Gemini or paid Claude) and takes its key
 * (scan sheet and settings). [onChange] gets whether the chosen service has a key.
 */
@Composable
fun ReaderKeyField(vm: MainViewModel, onChange: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    var provider by remember { mutableStateOf(vm.settings.readerProvider()) }
    var key by remember(provider) { mutableStateOf(vm.settings.readerKey(provider)) }
    val gemini = provider == ReceiptReader.Provider.GEMINI
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = gemini,
                onClick = {
                    provider = ReceiptReader.Provider.GEMINI
                    vm.settings.readerProvider = "GEMINI"
                    onChange(vm.settings.geminiKey.isNotBlank())
                },
                label = { Text("Gemini (مجاني)") },
            )
            FilterChip(
                selected = !gemini,
                onClick = {
                    provider = ReceiptReader.Provider.CLAUDE
                    vm.settings.readerProvider = "CLAUDE"
                    onChange(vm.settings.claudeKey.isNotBlank())
                },
                label = { Text("Claude (مدفوع)") },
            )
        }
        Text(
            if (gemini) {
                "مفتاح مجاني من Google AI Studio (مرة وحدة، بدون بطاقة): افتح الرابط، سجّل بحساب Google، اضغط Create API key، وانسخه هنا. له حد يومي مجاني، وGoogle ممكن تستخدم الصور لتحسين خدماتها."
            } else {
                "مفتاح Claude API من Claude Console (يحتاج رصيد). أدق في الخط الصعب، والصورة تكلّف تقريباً ١٠ هللات."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = key,
            onValueChange = { key = it.trim() },
            label = { Text(if (gemini) "مفتاح Gemini" else "مفتاح Claude API") },
            placeholder = { Text(if (gemini) "AIza…" else "sk-ant-…") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (gemini) vm.settings.geminiKey = key else vm.settings.claudeKey = key
                    onChange(key.isNotBlank())
                    Toast.makeText(context, if (key.isBlank()) "تم حذف المفتاح" else "تم حفظ المفتاح", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                modifier = Modifier.weight(1f),
            ) { Text("حفظ المفتاح") }
            OutlinedButton(
                onClick = {
                    runCatching {
                        val url = if (gemini) "https://aistudio.google.com/apikey" else "https://platform.claude.com/settings/keys"
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                },
                modifier = Modifier.weight(1f),
            ) { Text(if (gemini) "افتح AI Studio" else "افتح Claude Console") }
        }
    }
}

@Composable
private fun ReadingDialog(thumbs: List<Bitmap>, onCancel: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = {},
        title = { Text("جاري قراءة الورقة…") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                thumbs.firstOrNull()?.let {
                    Image(
                        it.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(16.dp)),
                    )
                }
                CircularProgressIndicator(color = Terracotta)
                Text(
                    "أطلّع البنود والمبالغ والتاريخ. تاخذ عادةً بين ١٠ و٤٠ ثانية.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel) { Text("إلغاء") } },
    )
}

private fun kindColor(kind: ReceiptReader.Kind) = when (kind) {
    ReceiptReader.Kind.EXPENSE -> ExpenseRed
    ReceiptReader.Kind.INCOME -> ProfitGreen
    ReceiptReader.Kind.WITHDRAWAL -> SalaryBlue
}

private val kindLabels = listOf(
    ReceiptReader.Kind.EXPENSE to "مصروف",
    ReceiptReader.Kind.INCOME to "دخل",
    ReceiptReader.Kind.WITHDRAWAL to "سحبية",
)

private fun documentLabel(type: String) = when (type) {
    "invoice" -> "فاتورة"
    "receipt" -> "إيصال"
    "daily_sheet" -> "ورقة يومية"
    "settlement" -> "كشف مبيعات"
    else -> "ورقة"
}

/** The review screen: every line read from the photo, editable, saved only on "موافق". */
@Composable
private fun ScanReview(
    vm: MainViewModel,
    thumbs: List<Bitmap>,
    result: ReceiptReader.Result,
    initialRows: List<ScanRow>,
    categories: List<Category>,
    units: List<String>,
    knownItems: List<String>,
    suppliers: List<com.ibrahim.restaurantbook.data.Supplier>,
    employees: List<com.ibrahim.restaurantbook.data.Employee>,
    onDismiss: () -> Unit,
    onRetake: () -> Unit,
    onSaved: (Int) -> Unit,
) {
    val rows = remember(initialRows) { mutableStateListOf<ScanRow>().apply { addAll(initialRows) } }
    var editing by remember { mutableStateOf<ScanRow?>(null) }
    var bigPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var showErrors by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val employeeNames = employees.map { it.name }

    fun update(row: ScanRow) {
        val i = rows.indexOfFirst { it.key == row.key }
        if (i >= 0) rows[i] = row
    }

    val chosen = rows.filter { it.include }
    val problems = chosen.count { it.problem(categories, employeeNames) != null }
    val expenseTotal = chosen.filter { it.kind != ReceiptReader.Kind.INCOME }.sumOf { it.amount }
    val incomeTotal = chosen.filter { it.kind == ReceiptReader.Kind.INCOME }.sumOf { it.amount }
    val allLinesTotal = rows.sumOf { it.amount }
    val supplierName = suppliers.firstOrNull { s -> rows.any { it.supplierId == s.id } }?.name ?: result.supplier

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Paper) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "إلغاء") }
                    Text(
                        "راجع قبل الحفظ",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetake) { Text("صورة ثانية") }
                }
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "photos") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(thumbs) { t ->
                                Image(
                                    t.asImageBitmap(),
                                    contentDescription = "الصورة",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(width = 96.dp, height = 120.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { bigPhoto = t },
                                )
                            }
                        }
                    }
                    item(key = "summary") {
                        AppCard {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    listOf(documentLabel(result.documentType), supplierName, result.date?.let { formatDate(it) } ?: "")
                                        .filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    "قريت ${rows.size} بند. شيل الصح عن أي بند ما تبيه، واضغط على البند تعدّله.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                result.documentTotal?.let { total ->
                                    val diff = allLinesTotal - total
                                    val ok = abs(diff) < 1.0
                                    Box(
                                        Modifier.fillMaxWidth()
                                            .background(if (ok) OliveSoft else BrassSoft, RoundedCornerShape(12.dp))
                                            .padding(10.dp),
                                    ) {
                                        Text(
                                            if (ok) "✓ مجموع البنود ${formatMoney(allLinesTotal)} يطابق إجمالي الورقة"
                                            else "⚠ مجموع البنود ${formatMoney(allLinesTotal)} والإجمالي المكتوب ${formatMoney(total)} (فرق ${formatMoney(abs(diff))}). راجع الأرقام.",
                                            color = if (ok) Olive else WarnAmber,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                                if (result.warnings.isNotBlank()) {
                                    Text("⚠ ${result.warnings}", color = WarnAmber, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    items(rows, key = { it.key }) { row ->
                        ScanRowCard(
                            row = row,
                            categories = categories,
                            problem = row.problem(categories, employeeNames),
                            showErrors = showErrors,
                            onToggle = { update(row.copy(include = it)) },
                            onKind = { update(row.copy(kind = it)) },
                            onClick = { editing = row },
                        )
                    }
                    item(key = "space") { Spacer(Modifier.height(8.dp)) }
                }
                // Bottom bar: totals and the one button that saves.
                Surface(color = Ivory, shadowElevation = 8.dp) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row {
                            if (expenseTotal > 0) {
                                Text("مصروفات ${formatMoney(expenseTotal)}", color = ExpenseRed, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            }
                            if (incomeTotal > 0) {
                                Text("دخل ${formatMoney(incomeTotal)}", color = ProfitGreen, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            }
                        }
                        if (showErrors && problems > 0) {
                            Text("فيه $problems بند ناقص (بالأحمر). كمّله أو شيل الصح عنه.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = {
                                if (problems > 0) {
                                    showErrors = true
                                } else if (chosen.isNotEmpty() && !saving) {
                                    saving = true
                                    vm.saveScanned(
                                        expenses = chosen.filter { it.kind == ReceiptReader.Kind.EXPENSE }.map { r ->
                                            r.newCategory to Expense(
                                                categoryId = r.categoryId,
                                                amount = r.amount,
                                                date = r.date.toEpochDay(),
                                                note = r.note,
                                                item = r.item,
                                                quantity = r.quantity,
                                                unit = if (r.quantity == null) "" else r.unit,
                                                supplierId = r.supplierId,
                                                credit = r.supplierId != null && r.credit,
                                            )
                                        },
                                        incomes = chosen.filter { it.kind == ReceiptReader.Kind.INCOME }.map { r ->
                                            Income(
                                                amount = r.amount,
                                                date = r.date.toEpochDay(),
                                                note = listOf(r.item, r.note).filter { it.isNotBlank() }.joinToString(" · "),
                                                method = r.method,
                                                source = if (r.method == INCOME_DELIVERY) r.source else "",
                                                commission = if (r.method == INCOME_DELIVERY) r.commission else 0.0,
                                            )
                                        },
                                        withdrawals = chosen.filter { it.kind == ReceiptReader.Kind.WITHDRAWAL }.map { r ->
                                            Salary(employeeName = r.employee!!, amount = r.amount, date = r.date.toEpochDay(), note = r.note)
                                        },
                                    ) { onSaved(chosen.size) }
                                }
                            },
                            enabled = chosen.isNotEmpty() && !saving,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = Olive),
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                        ) {
                            Text(
                                if (chosen.isEmpty()) "اختر بند واحد على الأقل" else "✓ موافق، احفظ ${chosen.size} بند",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        bigPhoto?.let { photo ->
            Dialog(onDismissRequest = { bigPhoto = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Box(Modifier.fillMaxSize().background(Color.Black).clickable { bigPhoto = null }, contentAlignment = Alignment.Center) {
                    Image(photo.asImageBitmap(), contentDescription = "الصورة", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
            }
        }

        editing?.let { row ->
            val close = { editing = null }
            if (row.kind == ReceiptReader.Kind.INCOME) {
                IncomeDialog(
                    initial = Income(
                        amount = row.amount,
                        date = row.date.toEpochDay(),
                        note = listOf(row.item, row.note).filter { it.isNotBlank() }.joinToString(" · "),
                        method = row.method,
                        source = row.source,
                        commission = row.commission,
                    ),
                    settings = vm.settings,
                    onDismiss = close,
                ) { inc ->
                    update(
                        row.copy(
                            amount = inc.amount, date = LocalDate.ofEpochDay(inc.date), item = "", note = inc.note,
                            method = inc.method, source = inc.source, commission = inc.commission, include = true,
                        ),
                    )
                    close()
                }
            } else {
                ExpenseDialog(
                    initial = ExpenseWithCategory(
                        id = 0,
                        categoryId = if (row.kind == ReceiptReader.Kind.WITHDRAWAL) WITHDRAWAL_ID else row.categoryId,
                        categoryName = "",
                        amount = row.amount,
                        date = row.date.toEpochDay(),
                        note = row.note,
                        item = row.item,
                        quantity = row.quantity,
                        unit = row.unit,
                        supplierId = row.supplierId,
                        credit = row.credit,
                        isFoodCost = false,
                    ),
                    categories = categories,
                    units = units,
                    knownItems = knownItems,
                    suppliers = suppliers,
                    employees = employees,
                    initialEmployee = row.employee,
                    initialNewCategory = row.newCategory,
                    onDismiss = close,
                    onSave = { newName, e ->
                        update(
                            row.copy(
                                kind = ReceiptReader.Kind.EXPENSE, amount = e.amount, date = LocalDate.ofEpochDay(e.date),
                                categoryId = e.categoryId, newCategory = if (e.categoryId == NEW_CATEGORY_ID) newName.trim() else "",
                                item = e.item, quantity = e.quantity, unit = e.unit, supplierId = e.supplierId,
                                credit = e.credit, note = e.note, include = true,
                            ),
                        )
                        close()
                    },
                    onSaveWithdrawal = { w ->
                        update(
                            row.copy(
                                kind = ReceiptReader.Kind.WITHDRAWAL, amount = w.amount, date = LocalDate.ofEpochDay(w.date),
                                employee = w.employeeName, note = w.note, include = true,
                            ),
                        )
                        close()
                    },
                )
            }
        }
    }
}

@Composable
private fun ScanRowCard(
    row: ScanRow,
    categories: List<Category>,
    problem: String?,
    showErrors: Boolean,
    onToggle: (Boolean) -> Unit,
    onKind: (ReceiptReader.Kind) -> Unit,
    onClick: () -> Unit,
) {
    val categoryName = when {
        row.categoryId == NEW_CATEGORY_ID -> row.newCategory
        else -> categories.firstOrNull { it.id == row.categoryId }?.name ?: ""
    }
    val title = when (row.kind) {
        ReceiptReader.Kind.EXPENSE -> row.item.ifBlank { categoryName.ifBlank { "مصروف" } }
        ReceiptReader.Kind.INCOME -> buildString {
            append("دخل ")
            append(if (row.method == INCOME_DELIVERY && row.source.isNotBlank()) row.source else row.method)
        }
        ReceiptReader.Kind.WITHDRAWAL -> "سحبية ${row.employee ?: ""}".trim()
    }
    val emoji = when (row.kind) {
        ReceiptReader.Kind.EXPENSE -> categoryEmoji(categoryName.ifBlank { row.item })
        ReceiptReader.Kind.INCOME -> "💵"
        ReceiptReader.Kind.WITHDRAWAL -> "👤"
    }
    val details = buildList {
        if (row.kind == ReceiptReader.Kind.EXPENSE && categoryName.isNotBlank()) {
            add(if (row.categoryId == NEW_CATEGORY_ID) "فئة جديدة: $categoryName" else categoryName)
        }
        if (row.quantity != null) add("${formatAmount(row.quantity)} ${row.unit}".trim())
        add(formatDate(row.date))
        if (row.kind == ReceiptReader.Kind.EXPENSE && row.credit) add("آجل")
    }.joinToString(" · ")
    val red = showErrors && row.include && problem != null

    AppCard(onClick = onClick, container = if (row.include) Ivory else Cream) {
        Column(Modifier.padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = row.include, onCheckedChange = onToggle)
                EmojiBadge(emoji, tint = kindColor(row.kind), size = 40)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
                Text(
                    formatMoney(row.amount),
                    fontWeight = FontWeight.ExtraBold,
                    color = if (row.include) kindColor(row.kind) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier.padding(start = 10.dp).heightIn(min = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                kindLabels.forEach { (k, label) ->
                    FilterChip(selected = row.kind == k, onClick = { onKind(k) }, label = { Text(label) })
                }
            }
            if (row.duplicate) {
                Text(
                    "يمكن مسجّل من قبل (نفس المبلغ ونفس اليوم)، لذلك شلت الصح عنه.",
                    color = WarnAmber,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            if (problem != null && row.include) {
                Text(
                    "⚠ $problem: اضغط على البند",
                    color = if (red) MaterialTheme.colorScheme.error else WarnAmber,
                    fontWeight = if (red) FontWeight.Bold else FontWeight.Normal,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
    }
}
