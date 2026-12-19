package com.ibrahim.restaurantscreens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** What the update is doing, so the screen (or phone) can say it. */
sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data class UpToDate(val version: Long) : UpdateStatus
    data class Downloading(val fraction: Float) : UpdateStatus
    /** The installer is open: someone presses "تثبيت" or "تحديث" on the device. */
    data object Installing : UpdateStatus
    /** Android must allow this app to install updates first; its settings page is open. */
    data object NeedsPermission : UpdateStatus
    data class Failed(val message: String) : UpdateStatus
}

/**
 * Updates the app from the same GitHub release the short link (is.gd/mattv) points to.
 * Android always asks a person to confirm the install; this only saves typing the link.
 */
object Updater {
    private const val RELEASE = "https://github.com/a28515553-star/restaurant-book/releases/download/latest/"
    private const val APK = RELEASE + "restaurant-screens.apk"
    private const val VERSION = RELEASE + "restaurant-screens.version"

    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val status: StateFlow<UpdateStatus> = _status

    @Volatile
    var installedVersion: Long = 0
        private set
    @Volatile
    var installedName: String = ""
        private set

    @Volatile
    private var running = false

    fun init(c: Context) {
        if (installedVersion > 0) return
        runCatching {
            @Suppress("DEPRECATION")
            val info = c.packageManager.getPackageInfo(c.packageName, 0)
            installedVersion = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
            installedName = info.versionName ?: ""
        }
    }

    /** The newest version number on GitHub, or null when it cannot be read. */
    fun latestVersion(): Long? = runCatching {
        val conn = (URL(VERSION).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            useCaches = false
        }
        try {
            if (conn.responseCode !in 200..299) null
            else conn.inputStream.bufferedReader().use { it.readText() }.trim().toLongOrNull()
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    fun canInstall(c: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()

    private fun askPermission(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { c.startActivity(intent) }
    }

    /** Starts the whole update in the background; does nothing if one is already running. */
    fun start(context: Context, force: Boolean = false) {
        val c = context.applicationContext
        init(c)
        synchronized(this) {
            if (running) return
            running = true
        }
        Thread({
            try {
                run(c, force)
            } finally {
                running = false
            }
        }, "update").start()
    }

    private fun run(c: Context, force: Boolean) {
        _status.value = UpdateStatus.Checking
        val latest = latestVersion()
        if (latest != null && latest <= installedVersion && !force) {
            _status.value = UpdateStatus.UpToDate(installedVersion)
            return
        }
        if (!canInstall(c)) {
            _status.value = UpdateStatus.NeedsPermission
            askPermission(c)
            return
        }
        try {
            val file = download(c)
            _status.value = UpdateStatus.Installing
            install(c, file)
        } catch (e: Exception) {
            _status.value = UpdateStatus.Failed(e.message ?: "تعذر تنزيل التحديث")
        }
    }

    fun clearStatus() {
        if (!running) _status.value = UpdateStatus.Idle
    }

    private fun download(c: Context): File {
        // Before Android 7 the installer cannot read the app's private files, so use the shared cache.
        val dir = File(if (Build.VERSION.SDK_INT < 24) c.externalCacheDir ?: c.cacheDir else c.cacheDir, "update")
            .apply { mkdirs() }
        val file = File(dir, "restaurant-screens.apk")
        val part = File(dir, "download.part")
        _status.value = UpdateStatus.Downloading(0f)
        val conn = (URL(APK).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            useCaches = false
        }
        try {
            if (conn.responseCode !in 200..299) throw IllegalStateException("الرابط ما رد (${conn.responseCode})")
            val total = conn.contentLength.toLong()
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) _status.value = UpdateStatus.Downloading(done.toFloat() / total)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        file.delete()
        if (!part.renameTo(file)) throw IllegalStateException("تعذر حفظ التحديث")
        return file
    }

    private fun install(c: Context, file: File) {
        val uri = if (Build.VERSION.SDK_INT >= 24) {
            FileProvider.getUriForFile(c, "${c.packageName}.update", file)
        } else {
            file.setReadable(true, false)
            Uri.fromFile(file)
        }
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            c.startActivity(intent)
        } catch (e: Exception) {
            c.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
        }
    }
}
