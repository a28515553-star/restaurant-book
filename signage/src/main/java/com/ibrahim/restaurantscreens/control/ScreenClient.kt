package com.ibrahim.restaurantscreens.control

import android.content.Context
import android.net.wifi.WifiManager
import com.ibrahim.restaurantscreens.Protocol
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder

data class RemoteItem(val id: String, val type: String, val name: String, val size: Long, val seconds: Int, val zone: Int = 0) {
    val isVideo get() = type == "video"
}

data class ScreenInfo(
    val id: String,
    val name: String,
    val interval: Int,
    val rotation: Int,
    val fit: String,
    val autoStart: Boolean,
    /** "full", "lr", "tb" or "big"; see the screen's ScreenState. */
    val layout: String = "full",
    val ratio: Int = 50,
    val dividerSize: Int = 0,
    val dividerColor: String = "#000000",
    val freeMb: Long,
    val items: List<RemoteItem>,
    /** The app version on the screen; 0 for screens from before updates existed. */
    val version: Long = 0,
    val versionName: String = "",
) {
    companion object {
        fun from(o: JSONObject) = ScreenInfo(
            id = o.getString("id"),
            name = o.optString("name"),
            interval = o.optInt("interval", 8),
            rotation = o.optInt("rotation", 0),
            fit = o.optString("fit", "fill"),
            autoStart = o.optBoolean("autoStart", true),
            layout = o.optString("layout", "full"),
            ratio = o.optInt("ratio", if (o.optString("layout") == "big") 67 else 50),
            dividerSize = o.optInt("dividerSize", 0),
            dividerColor = o.optString("dividerColor", "#000000"),
            freeMb = o.optLong("freeMb", 0),
            items = o.optJSONArray("items")?.let { a ->
                (0 until a.length()).map { i ->
                    val it = a.getJSONObject(i)
                    RemoteItem(it.getString("id"), it.optString("type"), it.optString("name"), it.optLong("size"), it.optInt("seconds"), it.optInt("zone"))
                }
            }.orEmpty(),
            version = o.optLong("version", 0),
            versionName = o.optString("versionName", ""),
        )
    }
}

class ScreenException(message: String) : IOException(message)

/** Talks to one screen over the restaurant Wi-Fi. */
class ScreenClient(private val host: String, private val key: String) {
    private val base = "http://$host:${Protocol.HTTP_PORT}"

    fun info(): ScreenInfo = ScreenInfo.from(request("GET", "/api/info", timeout = 4000))

    fun upload(file: File, type: String, name: String, zone: Int = 0, onProgress: (Float) -> Unit = {}) {
        val path = "/api/media?type=$type&zone=$zone&name=${enc(name)}"
        val conn = open("POST", path, 15_000)
        conn.doOutput = true
        conn.setFixedLengthStreamingMode(file.length())
        conn.setRequestProperty("Content-Type", "application/octet-stream")
        conn.outputStream.use { out ->
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                var sent = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    sent += n
                    onProgress(sent.toFloat() / file.length().coerceAtLeast(1))
                }
            }
        }
        readResponse(conn)
    }

    fun download(id: String, to: File) {
        val conn = open("GET", "/api/media/$id", 15_000)
        try {
            if (conn.responseCode !in 200..299) throw ScreenException("تعذر نسخ الملف")
            conn.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
        } finally {
            conn.disconnect()
        }
    }

    fun delete(id: String) {
        request("DELETE", "/api/media/$id")
    }

    /** Removes everything, or only one part of a split screen. */
    fun clear(zone: Int? = null) {
        request("POST", if (zone == null) "/api/clear" else "/api/clear?zone=$zone")
    }

    /** Asks the screen to download the new version and open the installer. */
    fun update() {
        request("POST", "/api/update")
    }

    fun settings(o: JSONObject): ScreenInfo = ScreenInfo.from(request("POST", "/api/settings", o.toString()))

    fun order(ids: List<String>): ScreenInfo = settings(JSONObject().put("order", JSONArray(ids)))

    fun thumbUrl(id: String) = "$base/api/media/$id?thumb=1&k=${enc(key)}"

    private fun request(method: String, path: String, body: String? = null, timeout: Int = 8000): JSONObject {
        val conn = open(method, path, timeout)
        if (body != null) {
            val bytes = body.toByteArray(Charsets.UTF_8)
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(bytes) }
        }
        return readResponse(conn)
    }

    private fun open(method: String, path: String, timeout: Int): HttpURLConnection =
        (URL(base + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = timeout
            readTimeout = maxOf(timeout, 30_000)
            useCaches = false
            setRequestProperty(Protocol.KEY_HEADER, key)
            setRequestProperty("Connection", "close")
        }

    private fun readResponse(conn: HttpURLConnection): JSONObject {
        try {
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            val o = runCatching { JSONObject(text) }.getOrElse { JSONObject() }
            if (code !in 200..299) throw ScreenException(o.optString("error").ifEmpty { "الشاشة ردت بخطأ $code" })
            return o
        } catch (e: SocketTimeoutException) {
            throw ScreenException("الشاشة لا ترد")
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

data class Found(val id: String, val name: String, val host: String, val count: Int)

/** Asks the whole Wi-Fi "who is a screen?" and collects the answers for a couple of seconds. */
fun discoverScreens(context: Context, waitMs: Int = 2500): List<Found> {
    val found = LinkedHashMap<String, Found>()
    val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    val lock = runCatching { wifi.createMulticastLock("find-screens").apply { acquire() } }.getOrNull()
    try {
        DatagramSocket().use { socket ->
            socket.broadcast = true
            socket.soTimeout = 300
            val ask = Protocol.DISCOVERY_ASK.toByteArray(Charsets.UTF_8)
            val targets = broadcastAddresses(wifi)
            val until = System.currentTimeMillis() + waitMs
            var lastSend = 0L
            val buf = ByteArray(2048)
            while (System.currentTimeMillis() < until) {
                // Asks again every 800 ms: Wi-Fi drops broadcast packets now and then.
                if (System.currentTimeMillis() - lastSend > 800) {
                    targets.forEach { addr ->
                        runCatching { socket.send(DatagramPacket(ask, ask.size, addr, Protocol.DISCOVERY_PORT)) }
                    }
                    lastSend = System.currentTimeMillis()
                }
                val packet = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(packet)
                } catch (e: SocketTimeoutException) {
                    continue
                }
                val o = runCatching { JSONObject(String(packet.data, 0, packet.length, Charsets.UTF_8)) }.getOrNull() ?: continue
                if (o.optString("app") != "restaurant-screens") continue
                val id = o.optString("id")
                val host = packet.address.hostAddress ?: continue
                found[id] = Found(id, o.optString("name"), host, o.optInt("count"))
            }
        }
    } catch (e: Exception) {
        // No network: return what was found.
    } finally {
        runCatching { lock?.release() }
    }
    return found.values.toList()
}

@Suppress("DEPRECATION")
private fun broadcastAddresses(wifi: WifiManager): List<InetAddress> {
    val list = mutableListOf(InetAddress.getByName("255.255.255.255"))
    runCatching {
        val dhcp = wifi.dhcpInfo
        if (dhcp != null && dhcp.ipAddress != 0) {
            val b = (dhcp.ipAddress and dhcp.netmask) or dhcp.netmask.inv()
            val bytes = ByteArray(4) { i -> (b shr (i * 8) and 0xFF).toByte() }
            list += InetAddress.getByAddress(bytes)
        }
    }
    // Subnet broadcast from every interface too (hotspot, Ethernet).
    runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.interfaceAddresses }.mapNotNull { it.broadcast }.forEach { if (it !in list) list += it }
    }
    return list
}
