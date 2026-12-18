package com.mikhaylacom.stbrepair.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import java.io.IOException
import java.security.MessageDigest

class StorageHelper(private val context: Context) {

    fun createDocument(treeUri: Uri, mimeType: String, displayName: String): Uri? {
        return try {
            val parent = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri),
            )
            DocumentsContract.createDocument(context.contentResolver, parent, mimeType, displayName)
        } catch (_: Exception) {
            null
        }
    }

    fun deleteDocument(uri: Uri): Boolean {
        return try {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        } catch (_: Exception) {
            false
        }
    }

    fun openOutput(uri: Uri) = context.contentResolver.openOutputStream(uri, "wt")
        ?: throw IOException("Tidak dapat membuka file tujuan")

    fun openInput(uri: Uri) = context.contentResolver.openInputStream(uri)
        ?: throw IOException("Tidak dapat membuka file sumber")

    fun readText(uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        } catch (_: Exception) {
            null
        }
    }

    fun writeText(uri: Uri, text: String) {
        context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use {
            it.write(text)
        } ?: throw IOException("Tidak dapat menulis file")
    }

    fun displayName(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: uri.lastPathSegment ?: "file"
        } catch (_: Exception) {
            uri.lastPathSegment ?: "file"
        }
    }

    fun sizeOf(uri: Uri): Long? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun treeLabel(uri: Uri): String {
        return try {
            DocumentFile.fromTreeUri(context, uri)?.name
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: "Folder"
        } catch (_: Exception) {
            "Folder"
        }
    }

    /**
     * Best-effort free-space query for SAF tree URIs backed by local storage.
     * Returns null for providers whose free space cannot be determined (for
     * example cloud providers), so callers can warn instead of guessing.
     */
    fun availableBytes(treeUri: Uri): Long? {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val volume = docId.substringBefore(':', "")
            val path = when {
                docId.startsWith("raw:/") -> docId.removePrefix("raw:")
                volume.equals("primary", ignoreCase = true) -> Environment.getExternalStorageDirectory().absolutePath
                volume.isNotBlank() && volume.matches(Regex("[A-Za-z0-9-]+")) -> "/storage/$volume"
                else -> return null
            }
            if (!path.startsWith("/")) return null
            StatFs(path).availableBytes
        } catch (_: Exception) {
            null
        }
    }

    fun hashUri(uri: Uri, onProgress: (Long) -> Unit = {}): Pair<Long, String> {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        openInput(uri).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                digest.update(buffer, 0, read)
                total += read
                onProgress(total)
            }
        }
        return total to digest.digest().toHex()
    }
}

fun ByteArray.toHex(): String {
    val chars = "0123456789abcdef"
    val out = CharArray(size * 2)
    for (i in indices) {
        val v = this[i].toInt() and 0xff
        out[i * 2] = chars[v ushr 4]
        out[i * 2 + 1] = chars[v and 0x0f]
    }
    return String(out)
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var index = 0
    while (value >= 1024.0 && index < units.size - 1) {
        value /= 1024.0
        index++
    }
    return if (index == 0) "${value.toLong()} ${units[index]}"
    else String.format(java.util.Locale.US, "%.1f %s", value, units[index])
}

fun formatKb(kb: Long): String = formatBytes(kb * 1024)
