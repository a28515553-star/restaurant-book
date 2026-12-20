package com.ibrahim.restaurantscreens.control

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** A picked file, copied once to the phone's cache and ready to go to any number of screens. */
data class Prepared(val file: File, val type: String, val name: String, val zone: Int = 0)

object MediaPrep {
    /** Long side of pictures sent to screens: enough for a Full HD TV and much faster to send. */
    private const val MAX_SIDE = 1920

    fun prepare(context: Context, uri: Uri): Prepared {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty()
        val name = displayName(context, uri)
        val isVideo = mime.startsWith("video/") || name.lowercase().let { n -> listOf(".mp4", ".mkv", ".webm", ".mov", ".3gp").any { n.endsWith(it) } }
        val dir = File(context.cacheDir, "outgoing").apply { mkdirs() }
        val out = File(dir, UUID.randomUUID().toString())

        if (!isVideo) {
            resized(context, uri)?.let { bitmap ->
                FileOutputStream(out).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                bitmap.recycle()
                return Prepared(out, "image", name)
            }
        }
        // Videos, and pictures that are already small, go as they are.
        resolver.openInputStream(uri)?.use { input -> FileOutputStream(out).use { input.copyTo(it) } }
            ?: throw ScreenException("لا يمكن فتح الملف")
        return Prepared(out, if (isVideo) "video" else "image", name)
    }

    /** A smaller, upright copy of a big photo; null when the original is already small enough. */
    private fun resized(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        if (maxOf(w, h) <= MAX_SIDE && orientation == ExifInterface.ORIENTATION_NORMAL) return null

        var sample = 1
        while (maxOf(w, h) / (sample * 2) >= MAX_SIDE) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null

        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            }
        }
        val result = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (result != decoded) decoded.recycle()
        return result
    }

    private fun displayName(context: Context, uri: Uri): String =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "ملف"

    fun cleanUp(context: Context) {
        File(context.cacheDir, "outgoing").listFiles()?.forEach { it.delete() }
    }
}
