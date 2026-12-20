package com.ibrahim.restaurantscreens.control

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.ibrahim.restaurantscreens.Offline
import com.ibrahim.restaurantscreens.Online
import com.ibrahim.restaurantscreens.Saffron
import com.ibrahim.restaurantscreens.Teal
import com.ibrahim.restaurantscreens.TealSoft
import com.ibrahim.restaurantscreens.Updater
import com.ibrahim.restaurantscreens.player.updateText
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import org.json.JSONObject

@Composable
fun ControllerApp(onSwitchMode: () -> Unit, vm: ControllerViewModel = viewModel()) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val screens by vm.screens.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    val open = screens.firstOrNull { it.saved.id == openId }
    if (open != null) {
        BackHandler { openId = null }
        ScreenDetail(vm, open, screens, onBack = { openId = null })
    } else {
        ScreenList(vm, screens, onOpen = { openId = it }, onSwitchMode = onSwitchMode)
    }

    progress?.let { p ->
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text(p.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (p.detail.isNotEmpty()) Text(p.detail)
                    LinearProgressIndicator(progress = { p.fraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Text("خلّ الجوال على نفس الواي فاي حتى ينتهي", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {},
        )
    }
    message?.let { m ->
        AlertDialog(
            onDismissRequest = vm::dismissMessage,
            text = { Text(m) },
            confirmButton = { TextButton(onClick = vm::dismissMessage) { Text("تمام") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    CenterAlignedTopAppBar(
        title = { Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = Teal,
            titleContentColor = Color.White,
            navigationIconContentColor = Color.White,
            actionIconContentColor = Color.White,
        ),
    )
}

/** Picks pictures and videos, then asks whether to add them or replace what is showing. */
@Composable
private fun rememberSendPicker(onPicked: (List<Uri>) -> Unit) =
    rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isNotEmpty()) onPicked(uris)
    }

private val pickAll = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)

@Composable
private fun AddOrReplaceDialog(
    count: Int,
    screens: Int,
    onChoose: (replace: Boolean, zone: Int) -> Unit,
    onCancel: () -> Unit,
    /** Shown when a chosen screen is split, so the files go to the right part. */
    askZone: Boolean = false,
    zone: Int = 0,
    zoneLabel: String? = null,
) {
    var part by remember { mutableStateOf(zone) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("إرسال $count ملف إلى $screens شاشة" + (zoneLabel?.let { " · $it" } ?: "")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("تبي تضيفها بعد اللي يعرض الحين، أو تمسح القديم وتعرض الجديد بس؟")
                if (askZone) {
                    Text("في الشاشات المقسومة، تروح لأي قسم؟", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Chips(listOf(0, 1), part, { if (it == 0) "القسم الأول" else "القسم الثاني" }) { part = it }
                    Text("الشاشات اللي مو مقسومة تعرضها بملء الشاشة.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                Button(onClick = { onChoose(true, part) }) { Text(if (askZone || zoneLabel != null) "استبدال اللي في القسم" else "استبدال الكل بالجديد") }
                TextButton(onClick = { onChoose(false, part) }) { Text("إضافة للموجود") }
                TextButton(onClick = onCancel) { Text("إلغاء") }
            }
        },
    )
}

@Composable
private fun ScreenList(vm: ControllerViewModel, screens: List<ScreenUi>, onOpen: (String) -> Unit, onSwitchMode: () -> Unit) {
    val searching by vm.searching.collectAsStateWithLifecycle()
    val key by vm.key.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf(setOf<String>()) }
    var picked by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var settingsOpen by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    val picker = rememberSendPicker { picked = it }
    val targets = screens.filter { it.saved.id in selected }.map { it.saved }

    Scaffold(
        topBar = {
            TopBar("شاشات المطعم") {
                IconButton(onClick = { vm.refresh(search = true) }) { Icon(Icons.Filled.Refresh, contentDescription = "تحديث") }
                IconButton(onClick = { settingsOpen = true }) { Icon(Icons.Filled.Settings, contentDescription = "الإعدادات") }
            }
        },
        bottomBar = {
            if (screens.isNotEmpty()) {
                Surface(shadowElevation = 8.dp, color = Color.White) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = selected.size == screens.size,
                                onCheckedChange = { all -> selected = if (all) screens.map { it.saved.id }.toSet() else emptySet() },
                            )
                            Text(
                                if (selected.isEmpty()) "اختر الشاشات اللي تبي ترسل لها" else "مختار ${selected.size} من ${screens.size}",
                                Modifier.weight(1f),
                            )
                        }
                        Button(
                            onClick = { picker.launch(pickAll) },
                            enabled = targets.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("إرسال صور أو فيديو للشاشات المختارة", fontSize = 16.sp)
                        }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (searching) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("جاري البحث عن الشاشات على الواي فاي…")
                    }
                }
            }
            if (screens.isEmpty() && !searching) {
                item { EmptyHelp(onAdd = { addOpen = true }, onSearch = { vm.refresh(true) }) }
            }
            items(screens, key = { it.saved.id }) { s ->
                ScreenCard(
                    vm, s,
                    checked = s.saved.id in selected,
                    onCheck = { on -> selected = if (on) selected + s.saved.id else selected - s.saved.id },
                    onClick = { onOpen(s.saved.id) },
                )
            }
            if (screens.isNotEmpty()) {
                item {
                    TextButton(onClick = { addOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("شاشة ما ظهرت؟ أضفها بعنوانها")
                    }
                }
            }
        }
    }

    if (picked.isNotEmpty()) {
        AddOrReplaceDialog(
            picked.size, targets.size,
            onChoose = { replace, zone ->
                vm.send(picked, targets, replace, zone)
                picked = emptyList()
            },
            onCancel = { picked = emptyList() },
            askZone = screens.any { it.saved.id in selected && it.info?.layout.let { l -> l != null && l != "full" } },
        )
    }
    if (addOpen) {
        AddByAddressDialog(onAdd = { vm.addByAddress(it); addOpen = false }, onCancel = { addOpen = false })
    }
    if (settingsOpen) {
        ControllerSettings(
            key,
            onSave = { vm.setKey(it); settingsOpen = false },
            onCancel = { settingsOpen = false },
            onSwitchMode = onSwitchMode,
            onUpdateScreens = { settingsOpen = false; vm.updateScreens() },
            onUpdateSelf = vm::updateSelf,
        )
    }
}

@Composable
private fun EmptyHelp(onAdd: () -> Unit, onSearch: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("ما لقيت شاشات بعد", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("1. ثبّت نفس التطبيق على كل شاشة، واختر «هذا الجهاز شاشة عرض».")
            Text("2. خلّ الشاشات والجوال على نفس الواي فاي حق المطعم.")
            Text("3. اضغط «بحث» هنا، وبتطلع كل الشاشات.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSearch) { Text("بحث") }
                OutlinedButton(onClick = onAdd) { Text("إضافة بالعنوان") }
            }
        }
    }
}

@Composable
private fun ScreenCard(vm: ControllerViewModel, s: ScreenUi, checked: Boolean, onCheck: (Boolean) -> Unit, onClick: () -> Unit) {
    val info = s.info
    val latest = vm.latest.collectAsStateWithLifecycle().value
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked, onCheck)
            Box(
                Modifier.size(width = 96.dp, height = 56.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1C2B29)),
                contentAlignment = Alignment.Center,
            ) {
                val first = info?.items?.firstOrNull()
                if (first != null) {
                    AsyncImage(
                        model = vm.client(s.saved).thumbUrl(first.id),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text("فاضية", color = Color.White, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.saved.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val (color, label) = when {
                        s.online == null -> Color.Gray to "جاري الفحص…"
                        s.problem != null -> Saffron to s.problem
                        s.online == true && latest != null && info != null && info.version < latest ->
                            Saffron to "متصلة · ${info.items.size} ملف · تحتاج تحديث"
                        s.online == true -> Online to "متصلة · ${info?.items?.size ?: 0} ملف"
                        else -> Offline to "غير متصلة"
                    }
                    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(6.dp))
                    Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(s.saved.host, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AddByAddressDialog(onAdd: (String) -> Unit, onCancel: () -> Unit) {
    var host by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("إضافة شاشة بعنوانها") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("العنوان مكتوب على الشاشة نفسها، مثل 192.168.1.25", fontSize = 13.sp)
                OutlinedTextField(
                    host, { host = it }, singleLine = true, label = { Text("العنوان") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
        },
        confirmButton = { Button(onClick = { onAdd(host) }, enabled = host.isNotBlank()) { Text("إضافة") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("إلغاء") } },
    )
}

@Composable
private fun ControllerSettings(
    key: String,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
    onSwitchMode: () -> Unit,
    onUpdateScreens: () -> Unit,
    onUpdateSelf: () -> Unit,
) {
    var value by remember { mutableStateOf(key) }
    val update by Updater.status.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("الإعدادات") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("رمز التحكم: إذا حطيت رمز في الشاشات، اكتب نفس الرمز هنا. يمنع أي أحد على الواي فاي يغيّر شاشاتك.", fontSize = 13.sp)
                OutlinedTextField(
                    value, { value = it.filter(Char::isDigit).take(8) }, singleLine = true,
                    label = { Text("رمز التحكم") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                Text("التحديث", fontWeight = FontWeight.Bold)
                Button(onClick = onUpdateScreens, modifier = Modifier.fillMaxWidth()) { Text("تحديث كل الشاشات") }
                OutlinedButton(onClick = onUpdateSelf, modifier = Modifier.fillMaxWidth()) {
                    Text("تحديث تطبيق الجوال (${Updater.installedName})")
                }
                updateText(update)?.let { Text(it.replace("بالريموت", ""), fontSize = 13.sp, color = Teal) }
                TextButton(onClick = onSwitchMode) { Text("استخدام هذا الجهاز كشاشة عرض بدل التحكم") }
            }
        },
        confirmButton = { Button(onClick = { onSave(value) }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("إلغاء") } },
    )
}

@Composable
private fun ScreenDetail(vm: ControllerViewModel, s: ScreenUi, all: List<ScreenUi>, onBack: () -> Unit) {
    val info = s.info
    val me = listOf(s.saved)
    var picked by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pickZone by remember { mutableStateOf(0) }
    var renaming by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var copying by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf(false) }
    val picker = rememberSendPicker { picked = it }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopBar(s.saved.name, onBack = onBack) {
                IconButton(onClick = { scope.launch { vm.check(s.saved) } }) { Icon(Icons.Filled.Refresh, contentDescription = "تحديث") }
            }
        },
    ) { padding ->
        if (info == null) {
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(s.problem ?: "الشاشة غير متصلة الحين", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(
                    if (s.problem != null) "اكتب نفس رمز التحكم اللي في الشاشة من الإعدادات في الصفحة الرئيسية."
                    else "تأكد أن الشاشة شغالة وعلى نفس الواي فاي، وأن التطبيق مفتوح عليها. آخر عنوان معروف: ${s.saved.host}",
                )
                Button(onClick = { scope.launch { vm.check(s.saved) } }) { Text("حاول مرة ثانية") }
                OutlinedButton(onClick = { forgetting = true }) { Text("حذف الشاشة من القائمة") }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    DisplaySettings(
                        info,
                        onChange = { o -> vm.act(me, "حفظ الإعدادات") { it.settings(o) } },
                        onRename = { renaming = true },
                    )
                }
                val split = info.layout != "full"
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { copying = true },
                            enabled = info.items.isNotEmpty() && all.size > 1,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("نسخ نفس العرض لشاشات ثانية") }
                        Text(
                            "المساحة الفاضية في الشاشة ${info.freeMb} ميجا",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val zones = if (split) listOf(0, 1) else listOf(0)
                for (zone in zones) {
                    val list = if (split) info.items.filter { it.zone == zone } else info.items
                    item(span = { GridItemSpan(maxLineSpan) }, key = "zone-$zone") {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (split) zoneName(info.layout, zone) else "اللي يعرض",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                )
                                Text(
                                    when {
                                        list.isEmpty() -> "فاضي. اضغط «إضافة»."
                                        list.size == 1 -> "ملف واحد: ثابت ما يتغير"
                                        else -> "${list.size} ملف تتقلب بالترتيب"
                                    },
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Button(onClick = { pickZone = zone; picker.launch(pickAll) }) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("إضافة")
                            }
                        }
                    }
                    itemsIndexed(list, key = { _, it -> it.id }) { i, item ->
                        ItemTile(
                            vm, s.saved, item, i, list.size,
                            onMove = { delta ->
                                val ids = list.map { it.id }.toMutableList()
                                val j = (i + delta).coerceIn(0, ids.lastIndex)
                                ids.add(j, ids.removeAt(i))
                                // Order inside this part changes; the other part keeps its order.
                                val others = info.items.filter { it.id !in ids }.map { it.id }
                                vm.act(me, "تغيير الترتيب") { it.order(ids + others) }
                            },
                            onDelete = { vm.act(me, "حذف") { it.delete(item.id) } },
                            otherZone = if (split) zoneName(info.layout, 1 - zone) else null,
                            onOtherZone = {
                                vm.act(me, "نقل") { it.settings(JSONObject().put("zones", JSONObject().put(item.id, 1 - zone))) }
                            },
                        )
                    }
                }
                if (info.items.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        TextButton(onClick = { confirmClear = true }) {
                            Text("مسح كل المعروض", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (picked.isNotEmpty()) {
        AddOrReplaceDialog(
            picked.size, 1,
            onChoose = { replace, _ -> vm.send(picked, me, replace, pickZone); picked = emptyList() },
            onCancel = { picked = emptyList() },
            zone = pickZone,
            zoneLabel = if (info?.layout.let { it != null && it != "full" }) zoneName(info!!.layout, pickZone) else null,
        )
    }
    if (renaming && info != null) {
        var name by remember { mutableStateOf(info.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("اسم الشاشة") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("مثل: فوق الكاشير") }) },
            confirmButton = {
                Button(onClick = {
                    vm.act(me, "تغيير الاسم") { it.settings(JSONObject().put("name", name)) }
                    renaming = false
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("إلغاء") } },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            text = { Text("تمسح كل الصور والفيديوهات من «${s.saved.name}»؟") },
            confirmButton = {
                Button(onClick = { vm.act(me, "مسح") { it.clear() }; confirmClear = false }) { Text("مسح") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("إلغاء") } },
        )
    }
    if (forgetting) {
        AlertDialog(
            onDismissRequest = { forgetting = false },
            text = { Text("تحذف «${s.saved.name}» من القائمة؟ إذا رجعت تشتغل بتظهر في البحث من جديد.") },
            confirmButton = { Button(onClick = { vm.forget(s.saved.id); forgetting = false; onBack() }) { Text("حذف") } },
            dismissButton = { TextButton(onClick = { forgetting = false }) { Text("إلغاء") } },
        )
    }
    if (copying && info != null) {
        CopyDialog(
            others = all.filter { it.saved.id != s.saved.id && it.info != null },
            onCopy = { to, replace -> vm.copy(s.saved, info.items, to, replace, info.layout); copying = false },
            onCancel = { copying = false },
        )
    }
}

@Composable
private fun DisplaySettings(info: ScreenInfo, onChange: (JSONObject) -> Unit, onRename: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(info.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onRename) { Text("تغيير الاسم") }
            }
            Text("مدة كل صورة", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Chips(listOf(5, 8, 10, 15, 20, 30, 60), info.interval, { "$it ث" }) { onChange(JSONObject().put("interval", it)) }
            Text("اتجاه الشاشة", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Chips(listOf(0, 90, 270, 180), info.rotation, {
                when (it) { 0 -> "عادي"; 90 -> "طولي ↻"; 270 -> "طولي ↺"; else -> "مقلوب" }
            }) { onChange(JSONObject().put("rotation", it)) }
            Text("تقسيم الشاشة", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Chips(listOf("full", "lr", "tb", "big"), info.layout, {
                when (it) { "full" -> "ملء الشاشة"; "lr" -> "يمين ويسار"; "tb" -> "فوق وتحت"; else -> "كبير وصغير" }
            }) { onChange(JSONObject().put("layout", it).put("ratio", if (it == "big") 67 else 50)) }
            if (info.layout != "full") SplitControls(info, onChange)
            Text("حجم الصورة", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Chips(listOf("fill", "fit"), info.fit, { if (it == "fill") "ملء الشاشة" else "الصورة كاملة" }) {
                onChange(JSONObject().put("fit", it))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("يشتغل العرض تلقائياً لما تنفتح الشاشة", Modifier.weight(1f), fontSize = 14.sp)
                Switch(info.autoStart, { onChange(JSONObject().put("autoStart", it)) })
            }
        }
    }
}

@Composable
private fun <T> Chips(options: List<T>, current: T, label: (T) -> String, onPick: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o ->
            FilterChip(selected = o == current, onClick = { if (o != current) onPick(o) }, label = { Text(label(o)) })
        }
    }
}

@Composable
private fun ItemTile(
    vm: ControllerViewModel,
    screen: SavedScreen,
    item: RemoteItem,
    index: Int,
    count: Int,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    otherZone: String? = null,
    onOtherZone: () -> Unit = {},
) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).background(Color(0xFF1C2B29))) {
            AsyncImage(
                model = vm.client(screen).thumbUrl(item.id),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Text(
                "${index + 1}",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                    .background(Teal, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
            )
            if (item.isVideo) {
                Icon(
                    Icons.Filled.PlayArrow, contentDescription = "فيديو", tint = Color.White,
                    modifier = Modifier.align(Alignment.Center).size(40.dp).background(Color(0x88000000), CircleShape),
                )
            }
        }
        Row(Modifier.fillMaxWidth().background(TealSoft), horizontalArrangement = Arrangement.SpaceEvenly) {
            IconButton(onClick = { onMove(-1) }, enabled = index > 0) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "قبل") }
            IconButton(onClick = { onMove(1) }, enabled = index < count - 1) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "بعد") }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error) }
        }
        if (otherZone != null) {
            TextButton(onClick = onOtherZone, modifier = Modifier.fillMaxWidth()) {
                Text("نقل إلى $otherZone", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CopyDialog(others: List<ScreenUi>, onCopy: (List<SavedScreen>, Boolean) -> Unit, onCancel: () -> Unit) {
    var chosen by remember { mutableStateOf(setOf<String>()) }
    var replace by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("نسخ نفس العرض إلى") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (others.isEmpty()) Text("ما فيه شاشات ثانية متصلة الحين.")
                others.forEach { o ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                        chosen = if (o.saved.id in chosen) chosen - o.saved.id else chosen + o.saved.id
                    }) {
                        Checkbox(o.saved.id in chosen, { on -> chosen = if (on) chosen + o.saved.id else chosen - o.saved.id })
                        Text(o.saved.name)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("مسح القديم في الشاشات الثانية", Modifier.weight(1f))
                    Switch(replace, { replace = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCopy(others.filter { it.saved.id in chosen }.map { it.saved }, replace) }, enabled = chosen.isNotEmpty()) {
                Text("نسخ")
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("إلغاء") } },
    )
}

/** The name of a part of a split screen, as the owner sees it (the first part is on the right in Arabic). */
fun zoneName(layout: String, zone: Int): String = when (layout) {
    "lr" -> if (zone == 0) "القسم اليمين" else "القسم اليسار"
    "tb" -> if (zone == 0) "القسم اللي فوق" else "القسم اللي تحت"
    "big" -> if (zone == 0) "القسم الكبير" else "القسم الصغير"
    else -> if (zone == 0) "القسم الأول" else "القسم الثاني"
}

private val DIVIDER_COLORS = listOf(
    "#000000" to "أسود",
    "#FFFFFF" to "أبيض",
    "#E39B2D" to "ذهبي",
    "#0E6E62" to "أخضر",
    "#C62828" to "أحمر",
)

/** Where the line between the two parts sits, and how thick and what colour it is. */
@Composable
private fun SplitControls(info: ScreenInfo, onChange: (JSONObject) -> Unit) {
    // Local while dragging; sent to the screen when the finger lifts.
    var ratio by remember(info.ratio) { mutableStateOf(info.ratio.toFloat()) }
    var size by remember(info.dividerSize) { mutableStateOf(info.dividerSize.toFloat()) }
    val sideBySide = info.layout != "tb" && !(info.layout == "big" && (info.rotation == 90 || info.rotation == 270))
    val lineColor = runCatching { Color(android.graphics.Color.parseColor(info.dividerColor)) }.getOrDefault(Color.Black)

    Column(
        Modifier.fillMaxWidth().background(TealSoft, RoundedCornerShape(12.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // A small picture of the screen, so the owner sees the split before looking up at the TV.
        Box(
            Modifier.fillMaxWidth().aspectRatio(if (sideBySide) 16f / 9f else 9f / 12f).clip(RoundedCornerShape(8.dp)),
        ) {
            @Composable
            fun Part(label: String, color: Color, modifier: Modifier) {
                Box(modifier.fillMaxSize().background(color), contentAlignment = Alignment.Center) {
                    Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            val first = ratio / 100f
            val line = (size / 2f).dp
            if (sideBySide) {
                Row(Modifier.fillMaxSize()) {
                    Part("${ratio.toInt()}%", Teal, Modifier.weight(first))
                    if (size > 0) Box(Modifier.fillMaxHeight().width(line).background(lineColor))
                    Part("${100 - ratio.toInt()}%", Saffron, Modifier.weight(1f - first))
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Part("${ratio.toInt()}%", Teal, Modifier.weight(first))
                    if (size > 0) Box(Modifier.fillMaxWidth().height(line).background(lineColor))
                    Part("${100 - ratio.toInt()}%", Saffron, Modifier.weight(1f - first))
                }
            }
        }
        Text(
            (if (sideBySide) "عرض " else "طول ") + zoneName(info.layout, 0) + ": ${ratio.toInt()}% · " +
                zoneName(info.layout, 1) + ": ${100 - ratio.toInt()}%",
            fontSize = 13.sp,
        )
        Slider(
            value = ratio,
            onValueChange = { ratio = (it / 5f).roundToInt() * 5f },
            onValueChangeFinished = { onChange(JSONObject().put("ratio", ratio.toInt())) },
            valueRange = 10f..90f,
            steps = 15,
        )
        Text(if (size <= 0f) "خط الفاصل: بدون" else "سماكة خط الفاصل: ${size.toInt()}", fontSize = 13.sp)
        Slider(
            value = size,
            onValueChange = { size = (it / 2f).roundToInt() * 2f },
            onValueChangeFinished = { onChange(JSONObject().put("dividerSize", size.toInt())) },
            valueRange = 0f..40f,
            steps = 19,
        )
        if (size > 0f) {
            Text("لون الخط", fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DIVIDER_COLORS.forEach { (hex, name) ->
                    FilterChip(
                        selected = info.dividerColor.equals(hex, ignoreCase = true),
                        onClick = { onChange(JSONObject().put("dividerColor", hex)) },
                        label = { Text(name) },
                        leadingIcon = {
                            Box(
                                Modifier.size(14.dp).clip(CircleShape)
                                    .background(Color(android.graphics.Color.parseColor(hex)))
                                    .border(1.dp, Color.Gray, CircleShape),
                            )
                        },
                    )
                }
            }
        }
    }
}
