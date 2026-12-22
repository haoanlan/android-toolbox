package com.haoanlan.toolbox.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

object MediaFiles {
    const val DIR_NAME = "工具箱"

    data class PickedFile(val uri: Uri, val name: String)

    fun fromUri(context: Context, uri: Uri): PickedFile {
        return PickedFile(uri, queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "已选文件")
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) cursor.getString(index) else null
                    } else {
                        null
                    }
                }
        }.getOrNull()
    }

    fun mimeType(context: Context, uri: Uri): String {
        return context.contentResolver.getType(uri) ?: "application/octet-stream"
    }

    fun extensionFor(context: Context, picked: PickedFile): String {
        val fromName = picked.name.substringAfterLast('.', "")
        if (fromName.length in 1..5 && fromName.all { it.isLetterOrDigit() }) {
            return ".${fromName.lowercase()}"
        }
        val mime = mimeType(context, picked.uri)
        return when {
            mime.contains("mp4") -> ".mp4"
            mime.contains("quicktime") -> ".mov"
            mime.contains("webm") -> ".webm"
            mime.contains("matroska") -> ".mkv"
            mime.contains("gif") -> ".gif"
            mime.contains("png") -> ".png"
            mime.contains("jpeg") -> ".jpg"
            else -> ".bin"
        }
    }

    fun baseName(displayName: String): String {
        val noExt = displayName.substringBeforeLast('.', displayName).trim()
        val cleaned = noExt.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        return cleaned.ifEmpty { "toolbox" }.take(60)
    }

    fun newWorkDir(context: Context): File {
        val dir = File(context.cacheDir, "toolbox_work")
        if (dir.exists()) dir.deleteRecursively()
        dir.mkdirs()
        return dir
    }

    fun copyUriToFile(context: Context, uri: Uri, dest: File): File {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("无法读取所选文件")
        input.use { stream ->
            FileOutputStream(dest).use { out -> stream.copyTo(out, 64 * 1024) }
        }
        return dest
    }

    fun saveFile(
        context: Context,
        source: File,
        mime: String,
        directory: String,
        displayName: String,
    ): Uri {
        return save(context, mime, directory, displayName) { out ->
            source.inputStream().use { it.copyTo(out, 64 * 1024) }
        }
    }

    fun saveStream(
        context: Context,
        mime: String,
        directory: String,
        displayName: String,
        write: (OutputStream) -> Unit,
    ): Uri {
        return save(context, mime, directory, displayName, write)
    }

    fun saveBytes(
        context: Context,
        bytes: ByteArray,
        mime: String,
        directory: String,
        displayName: String,
    ): Uri {
        return save(context, mime, directory, displayName) { out -> out.write(bytes) }
    }

    private fun save(
        context: Context,
        mime: String,
        directory: String,
        displayName: String,
        write: (OutputStream) -> Unit,
    ): Uri {
        if (Build.VERSION.SDK_INT < 29) {
            val base = context.getExternalFilesDir(directory) ?: File(context.filesDir, directory)
            val dir = File(base, DIR_NAME).apply { mkdirs() }
            val outFile = File(dir, displayName)
            FileOutputStream(outFile).use(write)
            MediaScannerConnection.scanFile(
                context,
                arrayOf(outFile.absolutePath),
                arrayOf(mime),
                null,
            )
            return Uri.fromFile(outFile)
        }

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$directory/$DIR_NAME")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = when {
            mime.startsWith("image/") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            mime.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            mime.startsWith("audio/") -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
        }
        val uri = resolver.insert(collection, values)
            ?: throw IOException("无法创建输出文件")
        try {
            val out = resolver.openOutputStream(uri)
                ?: throw IOException("无法写入输出文件")
            out.use(write)
            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
            return uri
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    fun directoryForMime(mime: String): String {
        return when {
            mime.startsWith("image/") -> Environment.DIRECTORY_PICTURES
            mime.startsWith("video/") -> Environment.DIRECTORY_MOVIES
            mime.startsWith("audio/") -> Environment.DIRECTORY_MUSIC
            else -> Environment.DIRECTORY_DOWNLOADS
        }
    }
}
