package com.starcommunications.app.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.starcommunications.app.protocol.RoomRules
import java.io.File

/**
 * Saves received files where the user can open them.
 * Android 10+: public Downloads / STAR Communications through MediaStore.
 * Android 8-9: the app's own Download folder, with no storage permission.
 */
object FileSaver {
    private const val FOLDER = "STAR Communications"

    fun save(context: Context, name: String, mime: String, bytes: ByteArray): Boolean {
        val safeName = RoomRules.normalizeFileName(name)
        val safeMime = RoomRules.normalizeMime(mime)
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                saveToDownloads(context, safeName, safeMime, bytes)
            } else {
                saveToAppFolder(context, safeName, bytes)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun saveToDownloads(
        context: Context,
        name: String,
        mime: String,
        bytes: ByteArray,
    ): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: run {
                resolver.delete(uri, null, null)
                return false
            }
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            true
        } catch (_: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    }

    private fun saveToAppFolder(context: Context, name: String, bytes: ByteArray): Boolean {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val dir = File(base, FOLDER).apply { mkdirs() }
        var target = File(dir, name)
        var count = 1
        while (target.exists()) {
            target = File(dir, "$count-$name")
            count += 1
        }
        target.outputStream().use { it.write(bytes) }
        return true
    }
}
