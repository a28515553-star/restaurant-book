package com.ibrahim.restaurantscreens.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.StatFs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

data class MediaItem(
    val id: String,
    /** "image" or "video". */
    val type: String,
    val name: String,
    val size: Long,
    /** Seconds this image stays up; 0 means the screen's default. Videos always play to the end. */
    val seconds: Int = 0,
    /** Which part of a split screen shows it: 0 the first (right, top or big) part, 1 the second. */
    val zone: Int = 0,
) {
    val isVideo get() = type == "video"

    fun toJson() = JSONObject()
        .put("id", id).put("type", type).put("name", name).put("size", size).put("seconds", seconds).put("zone", zone)

    companion object {
        fun fromJson(o: JSONObject) = MediaItem(
            id = o.getString("id"),
            type = o.optString("type", "image"),
            name = o.optString("name", ""),
            size = o.optLong("size", 0),
            seconds = o.optInt("seconds", 0),
            zone = o.optInt("zone", 0).coerceIn(0, 1),
        )
    }
}

data class ScreenState(
    val id: String,
    val name: String,
    /** Control code: the phone must send the same code. Empty means no code. */
    val key: String,
    /** Seconds each image stays on the screen. */
    val interval: Int,
    /** 0, 90, 180 or 270: for a TV hung on its side. */
    val rotation: Int,
    /** "fill" crops to cover the whole screen; "fit" shows all of the picture. */
    val fit: String,
    val autoStart: Boolean,
    val items: List<MediaItem>,
    /** "full", "lr" (right and left halves), "tb" (top and bottom halves) or "big" (two thirds and one third). */
    val layout: String = "full",
    /** Share of the first part in percent (right or top part); the second gets the rest. */
    val ratio: Int = 50,
    /** Thickness of the line between the parts, in dp; 0 means no line. */
    val dividerSize: Int = 0,
    /** Colour of that line, as #RRGGBB. */
    val dividerColor: String = "#000000",
) {
    val split get() = layout != "full"

    /** What one part shows; on a full screen everything is in the first part. */
    fun zoneItems(zone: Int) = if (!split) (if (zone == 0) items else emptyList()) else items.filter { it.zone == zone }
}

val LAYOUTS = listOf("full", "lr", "tb", "big")
private val COLOR = Regex("#[0-9A-Fa-f]{6}")

/** The screen's playlist and its media files, kept on the device so the show runs without the phone. */
object ScreenStore {
    private lateinit var dir: File
    private lateinit var mediaDir: File
    private lateinit var thumbDir: File
    private val _state = MutableStateFlow(ScreenState("", "", "", 8, 0, "fill", true, emptyList()))
    val state: StateFlow<ScreenState> = _state
    private var ready = false

    @Synchronized
    fun init(context: Context) {
        if (ready) return
        dir = context.filesDir
        mediaDir = File(dir, "media").apply { mkdirs() }
        thumbDir = File(dir, "thumbs").apply { mkdirs() }
        _state.value = load()
        ready = true
        // Clean files left behind by an upload that was cut off.
        val known = _state.value.items.map { it.id }.toSet()
        mediaDir.listFiles()?.forEach { if (it.name !in known) it.delete() }
    }

    private val configFile get() = File(dir, "screen.json")

    private fun load(): ScreenState {
        val o = runCatching { JSONObject(configFile.readText()) }.getOrNull()
        val id = o?.optString("id")?.takeIf { it.isNotEmpty() } ?: UUID.randomUUID().toString()
        val items = o?.optJSONArray("items")?.let { arr ->
            (0 until arr.length()).map { MediaItem.fromJson(arr.getJSONObject(it)) }
        }.orEmpty().filter { File(mediaDir, it.id).exists() }
        val state = ScreenState(
            id = id,
            name = o?.optString("name")?.takeIf { it.isNotEmpty() } ?: defaultName(),
            key = o?.optString("key", "") ?: "",
            interval = o?.optInt("interval", 8) ?: 8,
            rotation = o?.optInt("rotation", 0) ?: 0,
            fit = o?.optString("fit", "fill") ?: "fill",
            autoStart = o?.optBoolean("autoStart", true) ?: true,
            items = items,
            layout = o?.optString("layout", "full")?.takeIf { it in LAYOUTS } ?: "full",
            ratio = o?.optInt("ratio", if (o?.optString("layout") == "big") 67 else 50)?.coerceIn(10, 90) ?: 50,
            dividerSize = o?.optInt("dividerSize", 0)?.coerceIn(0, 60) ?: 0,
            dividerColor = o?.optString("dividerColor", "#000000")?.takeIf { it.matches(COLOR) } ?: "#000000",
        )
        if (o == null) save(state)
        return state
    }

    private fun defaultName() = "شاشة ${Build.MODEL ?: ""}".trim()

    private fun save(s: ScreenState) {
        val o = JSONObject()
            .put("id", s.id).put("name", s.name).put("key", s.key)
            .put("interval", s.interval).put("rotation", s.rotation).put("fit", s.fit)
            .put("autoStart", s.autoStart)
            .put("layout", s.layout)
            .put("ratio", s.ratio)
            .put("dividerSize", s.dividerSize)
            .put("dividerColor", s.dividerColor)
            .put("items", JSONArray().apply { s.items.forEach { put(it.toJson()) } })
        // Write then rename, so a power cut never leaves a half-written playlist.
        val tmp = File(dir, "screen.json.tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(configFile)
    }

    @Synchronized
    private fun update(change: (ScreenState) -> ScreenState) {
        val next = change(_state.value)
        save(next)
        _state.value = next
    }

    fun mediaFile(id: String): File? =
        File(mediaDir, id).takeIf { id.matches(Regex("[A-Za-z0-9-]+")) && it.exists() }

    fun freeBytes(): Long = runCatching { StatFs(dir.path).availableBytes }.getOrDefault(Long.MAX_VALUE)

    /** Saves an upload, then adds it to the end of the playlist (or at [position]). */
    fun add(type: String, name: String, input: InputStream, length: Long, position: Int? = null, zone: Int = 0): MediaItem {
        val id = UUID.randomUUID().toString()
        val file = File(mediaDir, id)
        var written = 0L
        FileOutputStream(file).use { out ->
            val buf = ByteArray(64 * 1024)
            while (written < length) {
                val n = input.read(buf, 0, minOf(buf.size.toLong(), length - written).toInt())
                if (n < 0) break
                out.write(buf, 0, n)
                written += n
            }
        }
        if (written < length) {
            file.delete()
            throw IllegalStateException("انقطع الإرسال قبل أن يكتمل")
        }
        val item = MediaItem(id, if (type == "video") "video" else "image", name, written, zone = zone.coerceIn(0, 1))
        update { s ->
            val list = s.items.toMutableList()
            val at = position?.coerceIn(0, list.size) ?: list.size
            list.add(at, item)
            s.copy(items = list)
        }
        return item
    }

    fun delete(id: String): Boolean {
        val exists = _state.value.items.any { it.id == id }
        if (!exists) return false
        update { s -> s.copy(items = s.items.filterNot { it.id == id }) }
        File(mediaDir, id).delete()
        File(thumbDir, "$id.jpg").delete()
        return true
    }

    /** Removes everything, or only what one part of a split screen shows. */
    fun clear(zone: Int? = null) {
        val old = _state.value.items.filter { zone == null || it.zone == zone }
        val ids = old.map { it.id }.toSet()
        update { s -> s.copy(items = s.items.filterNot { it.id in ids }) }
        old.forEach {
            File(mediaDir, it.id).delete()
            File(thumbDir, "${it.id}.jpg").delete()
        }
    }

    /** Applies the settings the phone sent; anything left out stays as it is. */
    fun applySettings(o: JSONObject) {
        update { s ->
            var n = s
            if (o.has("name")) n = n.copy(name = o.getString("name").trim().ifEmpty { s.name }.take(40))
            if (o.has("key")) n = n.copy(key = o.getString("key").trim())
            if (o.has("interval")) n = n.copy(interval = o.getInt("interval").coerceIn(2, 600))
            if (o.has("rotation")) n = n.copy(rotation = ((o.getInt("rotation") % 360 + 360) % 360 / 90) * 90)
            if (o.has("fit")) n = n.copy(fit = if (o.getString("fit") == "fit") "fit" else "fill")
            if (o.has("autoStart")) n = n.copy(autoStart = o.getBoolean("autoStart"))
            if (o.has("layout")) n = n.copy(layout = o.getString("layout").takeIf { it in LAYOUTS } ?: "full")
            if (o.has("ratio")) n = n.copy(ratio = o.getInt("ratio").coerceIn(10, 90))
            if (o.has("dividerSize")) n = n.copy(dividerSize = o.getInt("dividerSize").coerceIn(0, 60))
            if (o.has("dividerColor")) n = n.copy(dividerColor = o.getString("dividerColor").takeIf { it.matches(COLOR) } ?: n.dividerColor)
            if (o.has("zones")) {
                val z = o.getJSONObject("zones")
                n = n.copy(items = n.items.map { if (z.has(it.id)) it.copy(zone = z.getInt(it.id).coerceIn(0, 1)) else it })
            }
            if (o.has("order")) {
                val order = o.getJSONArray("order").let { a -> (0 until a.length()).map { a.getString(it) } }
                val byId = n.items.associateBy { it.id }
                val sorted = order.mapNotNull { byId[it] }
                n = n.copy(items = sorted + n.items.filter { it.id !in order })
            }
            if (o.has("seconds")) {
                val sec = o.getJSONObject("seconds")
                n = n.copy(items = n.items.map { if (sec.has(it.id)) it.copy(seconds = sec.getInt(it.id).coerceIn(0, 600)) else it })
            }
            n
        }
    }

    /** A small JPEG for the phone's list, made once and kept. */
    fun thumbnail(id: String): File? {
        val item = _state.value.items.firstOrNull { it.id == id } ?: return null
        val source = mediaFile(id) ?: return null
        val thumb = File(thumbDir, "$id.jpg")
        if (thumb.exists()) return thumb
        val bitmap: Bitmap = (if (item.isVideo) videoFrame(source) else smallImage(source, 480)) ?: return null
        FileOutputStream(thumb).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        bitmap.recycle()
        return thumb
    }

    private fun smallImage(file: File, max: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= max || bounds.outHeight / (sample * 2) >= max) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun videoFrame(file: File): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.path)
            val frame = r.getFrameAtTime(1_000_000) ?: return null
            val scale = 480f / maxOf(frame.width, frame.height)
            if (scale >= 1f) frame
            else Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt(), (frame.height * scale).toInt(), true)
                .also { frame.recycle() }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }
}
