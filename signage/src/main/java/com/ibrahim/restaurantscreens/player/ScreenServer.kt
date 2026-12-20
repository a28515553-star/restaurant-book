package com.ibrahim.restaurantscreens.player

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import com.ibrahim.restaurantscreens.Protocol
import com.ibrahim.restaurantscreens.Updater
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.io.FileInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress

/**
 * The screen's side of the link: a small web server on the restaurant Wi-Fi that the
 * phone uses to send pictures and change settings, and an answer to the phone's "who is there?".
 */
class ScreenServer(private val context: Context) : NanoHTTPD(Protocol.HTTP_PORT) {

    override fun serve(session: IHTTPSession): Response = try {
        route(session)
    } catch (e: Exception) {
        Log.w(TAG, "request failed", e)
        error(Response.Status.INTERNAL_ERROR, e.message ?: "خطأ في الشاشة")
    }

    private fun route(s: IHTTPSession): Response {
        val path = s.uri.trimEnd('/')
        val state = ScreenStore.state.value
        if (path == "/api/ping") return json(ping(state))

        val key = s.headers[Protocol.KEY_HEADER] ?: s.parameters["k"]?.firstOrNull() ?: ""
        if (state.key.isNotEmpty() && key != state.key) {
            return error(Response.Status.UNAUTHORIZED, "رمز التحكم غير صحيح")
        }

        return when {
            s.method == Method.GET && path == "/api/info" -> json(info(state))

            s.method == Method.POST && path == "/api/media" -> {
                val length = s.headers["content-length"]?.toLongOrNull()
                    ?: return error(Response.Status.BAD_REQUEST, "حجم الملف غير معروف")
                if (length > ScreenStore.freeBytes() - 50L * 1024 * 1024) {
                    return error(Response.Status.BAD_REQUEST, "مساحة الشاشة ممتلئة")
                }
                val type = s.parameters["type"]?.firstOrNull() ?: "image"
                val name = s.parameters["name"]?.firstOrNull() ?: ""
                val position = s.parameters["position"]?.firstOrNull()?.toIntOrNull()
                val zone = s.parameters["zone"]?.firstOrNull()?.toIntOrNull() ?: 0
                val item = ScreenStore.add(type, name, s.inputStream, length, position, zone)
                json(item.toJson())
            }

            path.startsWith("/api/media/") -> {
                val id = path.removePrefix("/api/media/")
                when (s.method) {
                    Method.DELETE -> if (ScreenStore.delete(id)) json(JSONObject().put("ok", true))
                    else error(Response.Status.NOT_FOUND, "غير موجود")
                    Method.GET -> {
                        val thumb = s.parameters["thumb"] != null
                        val file = (if (thumb) ScreenStore.thumbnail(id) else null) ?: ScreenStore.mediaFile(id)
                            ?: return error(Response.Status.NOT_FOUND, "غير موجود")
                        val item = state.items.firstOrNull { it.id == id }
                        val mime = when {
                            thumb -> "image/jpeg"
                            item?.isVideo == true -> "video/mp4"
                            else -> "image/*"
                        }
                        newFixedLengthResponse(Response.Status.OK, mime, FileInputStream(file), file.length())
                    }
                    else -> error(Response.Status.METHOD_NOT_ALLOWED, "غير مسموح")
                }
            }

            s.method == Method.POST && path == "/api/settings" -> {
                ScreenStore.applySettings(JSONObject(body(s)))
                json(info(ScreenStore.state.value))
            }

            s.method == Method.POST && path == "/api/update" -> {
                Updater.start(context)
                json(JSONObject().put("ok", true).put("version", Updater.installedVersion))
            }

            s.method == Method.POST && path == "/api/clear" -> {
                ScreenStore.clear(s.parameters["zone"]?.firstOrNull()?.toIntOrNull())
                json(info(ScreenStore.state.value))
            }

            else -> error(Response.Status.NOT_FOUND, "غير موجود")
        }
    }

    private fun body(s: IHTTPSession): String {
        val length = s.headers["content-length"]?.toIntOrNull() ?: 0
        val bytes = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = s.inputStream.read(bytes, read, length - read)
            if (n < 0) break
            read += n
        }
        return String(bytes, 0, read, Charsets.UTF_8)
    }

    private fun json(o: JSONObject): Response =
        newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", o.toString())

    private fun error(status: Response.Status, message: String): Response =
        newFixedLengthResponse(status, "application/json; charset=utf-8", JSONObject().put("error", message).toString())

    companion object {
        private const val TAG = "ScreenServer"

        fun ping(s: ScreenState): JSONObject = JSONObject()
            .put("app", "restaurant-screens")
            .put("id", s.id)
            .put("name", s.name)
            .put("count", s.items.size)
            .put("locked", s.key.isNotEmpty())
            .put("model", Build.MODEL ?: "")
            .put("version", Updater.installedVersion)
            .put("versionName", Updater.installedName)

        fun info(s: ScreenState): JSONObject = ping(s)
            .put("interval", s.interval)
            .put("rotation", s.rotation)
            .put("fit", s.fit)
            .put("autoStart", s.autoStart)
            .put("layout", s.layout)
            .put("ratio", s.ratio)
            .put("dividerSize", s.dividerSize)
            .put("dividerColor", s.dividerColor)
            .put("freeMb", ScreenStore.freeBytes() / (1024 * 1024))
            .put("items", JSONArray().apply { s.items.forEach { put(it.toJson()) } })
    }
}

/** Starts the server and the discovery answer once per process; both outlive the show's screen. */
object ScreenRuntime {
    private var server: ScreenServer? = null
    private var discovery: Thread? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    @Synchronized
    fun start(context: Context) {
        val app = context.applicationContext
        ScreenStore.init(app)
        Updater.init(app)
        if (server == null) {
            server = runCatching { ScreenServer(app).apply { start(30_000, false) } }
                .onFailure { Log.w("ScreenRuntime", "server did not start", it) }
                .getOrNull()
        }
        if (multicastLock == null) {
            // Some boxes drop broadcast packets to save power unless an app holds this.
            multicastLock = runCatching {
                (app.getSystemService(Context.WIFI_SERVICE) as WifiManager)
                    .createMulticastLock("restaurant-screens").apply { setReferenceCounted(false); acquire() }
            }.getOrNull()
        }
        if (discovery == null) {
            discovery = Thread(::answerDiscovery, "discovery").apply { isDaemon = true; start() }
        }
    }

    private fun answerDiscovery() {
        while (true) {
            try {
                DatagramSocket(null).use { socket ->
                    socket.reuseAddress = true
                    socket.broadcast = true
                    socket.bind(InetSocketAddress(Protocol.DISCOVERY_PORT))
                    val buf = ByteArray(512)
                    while (true) {
                        val packet = DatagramPacket(buf, buf.size)
                        socket.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        if (text.trim() != Protocol.DISCOVERY_ASK) continue
                        val reply = ScreenServer.ping(ScreenStore.state.value).toString().toByteArray(Charsets.UTF_8)
                        socket.send(DatagramPacket(reply, reply.size, packet.address, packet.port))
                    }
                }
            } catch (e: Exception) {
                Log.w("ScreenRuntime", "discovery stopped, retrying", e)
                Thread.sleep(3000)
            }
        }
    }
}
