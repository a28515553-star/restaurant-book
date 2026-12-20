package com.ibrahim.restaurantscreens.control

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ibrahim.restaurantscreens.Updater
import org.json.JSONArray
import org.json.JSONObject

/** A screen the phone knows: kept even while it is off, so it shows as "غير متصلة". */
data class SavedScreen(val id: String, val name: String, val host: String)

data class ScreenUi(
    val saved: SavedScreen,
    /** null while checking. */
    val online: Boolean? = null,
    val info: ScreenInfo? = null,
    val problem: String? = null,
)

data class Progress(val title: String, val detail: String, val fraction: Float)

data class SendResult(val ok: List<String>, val failed: List<Pair<String, String>>)

class ControllerViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("controller", Context.MODE_PRIVATE)

    private val _screens = MutableStateFlow(loadSaved().map { ScreenUi(it) })
    val screens: StateFlow<List<ScreenUi>> = _screens

    private val _key = MutableStateFlow(prefs.getString("key", "") ?: "")
    val key: StateFlow<String> = _key

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    /** Newest version on GitHub, once checked. */
    private val _latest = MutableStateFlow<Long?>(null)
    val latest: StateFlow<Long?> = _latest

    init {
        Updater.init(app)
        refresh(search = true)
        viewModelScope.launch { _latest.value = withContext(Dispatchers.IO) { Updater.latestVersion() } }
    }

    /** Sends "update yourself" to every connected screen that is behind; each one then opens its installer. */
    fun updateScreens() {
        viewModelScope.launch {
            _progress.value = Progress("البحث عن تحديث", "", 0f)
            val latest = withContext(Dispatchers.IO) { Updater.latestVersion() }
            _latest.value = latest ?: _latest.value
            if (latest == null) {
                _progress.value = null
                _message.value = "ما قدرت أوصل لـ GitHub. تأكد أن فيه نت."
                return@launch
            }
            val all = _screens.value.filter { it.info != null && it.info.version < latest }
            // Screens still on the first version have no update button yet: they need the link once.
            val manual = all.filter { it.info?.version == 0L }
            val behind = all - manual.toSet()
            val errors = withContext(Dispatchers.IO) {
                behind.mapIndexedNotNull { i, s ->
                    _progress.value = Progress("إرسال أمر التحديث", s.saved.name, i.toFloat() / behind.size.coerceAtLeast(1))
                    runCatching { client(s.saved).update() }.exceptionOrNull()?.let { "${s.saved.name}: ${it.message}" }
                }
            }
            _progress.value = null
            val offline = _screens.value.count { it.info == null }
            _message.value = buildString {
                if (all.isEmpty()) append("كل الشاشات المتصلة عندها آخر نسخة.")
                else if (behind.isNotEmpty()) {
                    append("بدأ التحديث في ${behind.size - errors.size} شاشة. ")
                    append("على كل شاشة بيطلع «تثبيت» أو «تحديث»: اضغطه بالريموت، وبعدها يرجع العرض لحاله.")
                }
                if (manual.isNotEmpty()) {
                    if (isNotEmpty()) append("\n")
                    append("هذي الشاشات عليها النسخة الأولى، حدّثها مرة وحدة بفتح is.gd/mattv عليها، وبعدها يصير التحديث من الجوال: ")
                    append(manual.joinToString("، ") { it.saved.name })
                }
                if (errors.isNotEmpty()) append("\nما وصل الأمر: " + errors.joinToString("، "))
                if (offline > 0) append("\n$offline شاشة غير متصلة، حدّثها لما تشتغل.")
            }
        }
    }

    /** Updates the app on this phone. */
    fun updateSelf() {
        val app = getApplication<Application>()
        Updater.start(app)
    }

    fun client(s: SavedScreen) = ScreenClient(s.host, _key.value)

    fun dismissMessage() {
        _message.value = null
    }

    fun setKey(value: String) {
        _key.value = value
        prefs.edit().putString("key", value).apply()
        refresh(search = false)
    }

    /** Looks for screens on the Wi-Fi, then asks each known screen what it is showing. */
    fun refresh(search: Boolean = true) {
        viewModelScope.launch {
            if (search) {
                _searching.value = true
                val found = withContext(Dispatchers.IO) { discoverScreens(getApplication()) }
                merge(found)
                _searching.value = false
            }
            checkAll()
        }
    }

    private fun merge(found: List<Found>) {
        if (found.isEmpty()) return
        _screens.update { current ->
            val list = current.toMutableList()
            for (f in found) {
                // Same screen at a new address (the router gave it another IP): update it.
                val i = list.indexOfFirst { it.saved.id == f.id || it.saved.host == f.host }
                val saved = SavedScreen(f.id, f.name, f.host)
                if (i >= 0) list[i] = list[i].copy(saved = saved) else list += ScreenUi(saved)
            }
            list.distinctBy { it.saved.id }
        }
        save()
    }

    private suspend fun checkAll() {
        val list = _screens.value
        withContext(Dispatchers.IO) {
            list.map { s -> async { check(s.saved) } }.awaitAll()
        }
    }

    suspend fun check(s: SavedScreen) {
        val result = withContext(Dispatchers.IO) { runCatching { client(s).info() } }
        _screens.update { list ->
            list.map { ui ->
                if (ui.saved.id != s.id) ui
                else result.fold(
                    onSuccess = { info ->
                        ScreenUi(ui.saved.copy(id = info.id, name = info.name), online = true, info = info)
                    },
                    onFailure = { e ->
                        val locked = e is ScreenException && e.message?.contains("رمز") == true
                        ui.copy(online = locked, info = null, problem = if (locked) e.message else null)
                    },
                )
            }
        }
        save()
    }

    fun addByAddress(host: String) {
        val clean = host.trim().removePrefix("http://").substringBefore(":").substringBefore("/")
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { runCatching { ScreenClient(clean, _key.value).info() } }
            info.onSuccess { i ->
                merge(listOf(Found(i.id, i.name, clean, i.items.size)))
                checkAll()
            }.onFailure { e ->
                _message.value = "ما قدرت أوصل للشاشة $clean: ${e.message ?: "تأكد أنها على نفس الواي فاي"}"
            }
        }
    }

    fun forget(id: String) {
        _screens.update { list -> list.filterNot { it.saved.id == id } }
        save()
    }

    /** Sends the picked files to every chosen screen, one screen after another. */
    /** [zone] is the part of a split screen to fill; on a full screen it is ignored by the screen. */
    fun send(uris: List<Uri>, targets: List<SavedScreen>, replace: Boolean, zone: Int = 0, onDone: (SendResult) -> Unit = {}) {
        if (uris.isEmpty() || targets.isEmpty()) return
        viewModelScope.launch {
            val ok = mutableListOf<String>()
            val failed = mutableListOf<Pair<String, String>>()
            withContext(Dispatchers.IO) {
                val prepared = mutableListOf<Prepared>()
                uris.forEachIndexed { i, uri ->
                    _progress.value = Progress("تجهيز الملفات", "${i + 1} من ${uris.size}", i.toFloat() / uris.size)
                    runCatching { MediaPrep.prepare(getApplication(), uri) }
                        .onSuccess { prepared += it }
                        .onFailure { failed += "ملف ${i + 1}" to (it.message ?: "تعذر فتحه") }
                }
                targets.forEachIndexed { t, screen ->
                    try {
                        val c = client(screen)
                        // On a split screen "replace" only empties the part being filled.
                        if (replace) c.clear(if (isSplit(screen)) zone else null)
                        prepared.forEachIndexed { i, p ->
                            c.upload(p.file, p.type, p.name, zone) { f ->
                                val done = (t + (i + f) / prepared.size) / targets.size
                                _progress.value = Progress(
                                    "الإرسال إلى ${screen.name}",
                                    "شاشة ${t + 1} من ${targets.size} · ملف ${i + 1} من ${prepared.size}",
                                    done,
                                )
                            }
                        }
                        ok += screen.name
                    } catch (e: Exception) {
                        failed += screen.name to (e.message ?: "لم يكتمل")
                    }
                }
                MediaPrep.cleanUp(getApplication())
            }
            _progress.value = null
            checkAll()
            val result = SendResult(ok, failed)
            _message.value = buildString {
                if (ok.isNotEmpty()) append("تم الإرسال إلى: ${ok.joinToString("، ")}")
                if (failed.isNotEmpty()) {
                    if (isNotEmpty()) append("\n")
                    append("لم يكتمل: " + failed.joinToString("، ") { "${it.first} (${it.second})" })
                }
            }
            onDone(result)
        }
    }

    /** Runs a change on one or more screens and refreshes them afterwards. */
    fun act(targets: List<SavedScreen>, label: String, action: (ScreenClient) -> Unit) {
        viewModelScope.launch {
            _progress.value = Progress(label, "", 0f)
            val errors = withContext(Dispatchers.IO) {
                targets.mapIndexedNotNull { i, s ->
                    _progress.value = Progress(label, s.name, i.toFloat() / targets.size)
                    runCatching { action(client(s)) }.exceptionOrNull()?.let { "${s.name}: ${it.message}" }
                }
            }
            _progress.value = null
            if (errors.isNotEmpty()) _message.value = errors.joinToString("\n")
            targets.forEach { check(it) }
        }
    }

    /** Copies what one screen shows to other screens (through the phone). */
    fun copy(from: SavedScreen, items: List<RemoteItem>, to: List<SavedScreen>, replace: Boolean, layout: String = "full") {
        if (items.isEmpty() || to.isEmpty()) return
        viewModelScope.launch {
            val failed = mutableListOf<String>()
            withContext(Dispatchers.IO) {
                val dir = java.io.File(getApplication<Application>().cacheDir, "outgoing").apply { mkdirs() }
                val files = items.mapIndexedNotNull { i, item ->
                    _progress.value = Progress("نسخ من ${from.name}", "ملف ${i + 1} من ${items.size}", i.toFloat() / items.size / 2)
                    runCatching {
                        val out = java.io.File(dir, item.id)
                        client(from).download(item.id, out)
                        Prepared(out, item.type, item.name, item.zone)
                    }.getOrNull()
                }
                to.forEachIndexed { t, screen ->
                    try {
                        val c = client(screen)
                        if (replace) c.clear()
                        // The copies keep their part, so the other screens split the same way.
                        if (replace || layout != "full") c.settings(JSONObject().put("layout", layout))
                        files.forEachIndexed { i, p ->
                            _progress.value = Progress(
                                "الإرسال إلى ${screen.name}",
                                "ملف ${i + 1} من ${files.size}",
                                0.5f + (t + i.toFloat() / files.size) / to.size / 2,
                            )
                            c.upload(p.file, p.type, p.name, p.zone)
                        }
                    } catch (e: Exception) {
                        failed += "${screen.name} (${e.message})"
                    }
                }
                MediaPrep.cleanUp(getApplication())
            }
            _progress.value = null
            _message.value = if (failed.isEmpty()) "تم النسخ" else "لم يكتمل: " + failed.joinToString("، ")
            checkAll()
        }
    }

    private fun isSplit(s: SavedScreen) = _screens.value.firstOrNull { it.saved.id == s.id }?.info?.layout.let { it != null && it != "full" }

    private fun loadSaved(): List<SavedScreen> = runCatching {
        val a = JSONArray(prefs.getString("screens", "[]"))
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            SavedScreen(o.getString("id"), o.optString("name"), o.getString("host"))
        }
    }.getOrDefault(emptyList())

    private fun save() {
        val a = JSONArray()
        _screens.value.forEach { a.put(JSONObject().put("id", it.saved.id).put("name", it.saved.name).put("host", it.saved.host)) }
        prefs.edit().putString("screens", a.toString()).apply()
    }
}
