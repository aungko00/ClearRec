package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Zero-permission app-private Trash vault under filesDir/trash/.
 * Moving a file here deletes its MediaStore entry so it IMMEDIATELY disappears
 * from ALL other video player / gallery apps while staying playable & restorable
 * inside ClearRec's Trash for 30 days.
 */
class TrashStorage(
    private val context: Context,
    private val mediaStoreRepo: MediaStoreRepository
) {
    private val trashDir: File by lazy {
        File(context.filesDir, "trash").apply {
            if (!exists()) mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        }
    }

    private val indexFile: File by lazy { File(trashDir, "index.json") }
    private val lock = Any()

    private data class TrashEntry(
        val id: Long,
        val filePath: String,
        val displayName: String,
        val kind: MediaKind,
        val mimeType: String,
        val sizeBytes: Long,
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val dateAddedSec: Long,
        val trashedAtMs: Long,
        val isFavorite: Boolean
    )

    suspend fun moveToTrash(item: MediaItem): Boolean = withContext(Dispatchers.IO) {
        val safeName = item.displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "media" }
        val uniqueFile = File(trashDir, "${UUID.randomUUID()}_$safeName")
        val copied = runCatching {
            context.contentResolver.openInputStream(item.uri)?.use { input ->
                uniqueFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: return@withContext false
            uniqueFile.exists() && uniqueFile.length() > 0L
        }.getOrDefault(false)

        if (!copied) {
            runCatching { uniqueFile.delete() }
            return@withContext false
        }

        // Remove original MediaStore entry so external video players & galleries hide it immediately
        val deletedFromStore = mediaStoreRepo.deleteMedia(item.uri)
        if (!deletedFromStore) {
            // Check if the URI is actually gone; if still present, clean up private copy
            val stillExists = runCatching {
                context.contentResolver.openInputStream(item.uri)?.use { true } ?: false
            }.getOrDefault(false)
            if (stillExists) {
                runCatching { uniqueFile.delete() }
                return@withContext false
            }
        }

        val entry = TrashEntry(
            id = -(System.nanoTime() and 0x7FFFFFFFL).coerceAtLeast(1L),
            filePath = uniqueFile.absolutePath,
            displayName = item.displayName,
            kind = item.kind,
            mimeType = item.mimeType,
            sizeBytes = uniqueFile.length().coerceAtLeast(item.sizeBytes),
            durationMs = item.durationMs,
            width = item.width,
            height = item.height,
            dateAddedSec = item.dateAddedSec,
            trashedAtMs = System.currentTimeMillis(),
            isFavorite = item.isFavorite
        )
        synchronized(lock) {
            val entries = readEntriesLocked().toMutableList()
            entries.add(0, entry)
            writeEntriesLocked(entries)
        }
        true
    }

    suspend fun loadTrashItems(): List<MediaItem> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val raw = readEntriesLocked()
            val valid = raw.filter { File(it.filePath).exists() }
            if (valid.size != raw.size) {
                writeEntriesLocked(valid)
            }
            valid.map { e ->
                MediaItem(
                    id = e.id,
                    uri = Uri.fromFile(File(e.filePath)),
                    displayName = e.displayName,
                    kind = e.kind,
                    mimeType = e.mimeType,
                    sizeBytes = e.sizeBytes,
                    durationMs = e.durationMs,
                    width = e.width,
                    height = e.height,
                    dateAddedSec = e.dateAddedSec,
                    isFavorite = e.isFavorite,
                    trashedAtMs = e.trashedAtMs
                )
            }
        }
    }

    suspend fun restoreItem(item: MediaItem): Uri? = withContext(Dispatchers.IO) {
        val entry = synchronized(lock) {
            readEntriesLocked().firstOrNull { it.id == item.id || Uri.fromFile(File(it.filePath)) == item.uri }
        } ?: return@withContext null

        val sourceFile = File(entry.filePath)
        if (!sourceFile.exists()) {
            removeEntry(entry.filePath)
            return@withContext null
        }

        val targetUri = when (entry.kind) {
            MediaKind.VIDEO -> mediaStoreRepo.createVideoUri(entry.displayName, entry.mimeType)
            MediaKind.SCREENSHOT, MediaKind.GIF -> mediaStoreRepo.createImageUri(entry.displayName, entry.mimeType)
            MediaKind.AUDIO -> mediaStoreRepo.createAudioUri(entry.displayName, entry.mimeType)
        } ?: return@withContext null

        val ok = runCatching {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: return@runCatching false
            mediaStoreRepo.finalizePending(targetUri)
            true
        }.getOrDefault(false)

        if (ok) {
            runCatching { sourceFile.delete() }
            removeEntry(entry.filePath)
            targetUri
        } else {
            runCatching { context.contentResolver.delete(targetUri, null, null) }
            null
        }
    }

    suspend fun deleteForever(item: MediaItem): Boolean = withContext(Dispatchers.IO) {
        val path = item.uri.path
        val matched = synchronized(lock) {
            readEntriesLocked().firstOrNull {
                it.id == item.id || (path != null && it.filePath == path)
            }
        } ?: return@withContext false

        runCatching { File(matched.filePath).delete() }
        removeEntry(matched.filePath)
        true
    }

    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        val entries = synchronized(lock) { readEntriesLocked() }
        entries.forEach { runCatching { File(it.filePath).delete() } }
        synchronized(lock) { writeEntriesLocked(emptyList()) }
    }

    suspend fun purgeExpired(nowMs: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        val cutoff = nowMs - MediaMetadataRepository.TRASH_RETENTION_MS
        synchronized(lock) {
            val entries = readEntriesLocked()
            val (expired, keep) = entries.partition { it.trashedAtMs <= cutoff }
            if (expired.isNotEmpty()) {
                expired.forEach { runCatching { File(it.filePath).delete() } }
                writeEntriesLocked(keep)
            }
        }
    }

    fun isTrashUri(uri: Uri): Boolean {
        val p = uri.path ?: return false
        return uri.scheme == "file" && p.startsWith(trashDir.absolutePath)
    }

    private fun removeEntry(filePath: String) {
        synchronized(lock) {
            val updated = readEntriesLocked().filterNot { it.filePath == filePath }
            writeEntriesLocked(updated)
        }
    }

    private fun readEntriesLocked(): List<TrashEntry> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(indexFile.readText())
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        TrashEntry(
                            id = o.optLong("id", -(i + 1L)),
                            filePath = o.getString("filePath"),
                            displayName = o.optString("displayName", "ClearRec"),
                            kind = runCatching { MediaKind.valueOf(o.getString("kind")) }
                                .getOrDefault(MediaKind.VIDEO),
                            mimeType = o.optString("mimeType", "video/mp4"),
                            sizeBytes = o.optLong("sizeBytes", 0L),
                            durationMs = o.optLong("durationMs", 0L),
                            width = o.optInt("width", 0),
                            height = o.optInt("height", 0),
                            dateAddedSec = o.optLong("dateAddedSec", 0L),
                            trashedAtMs = o.optLong("trashedAtMs", System.currentTimeMillis()),
                            isFavorite = o.optBoolean("isFavorite", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeEntriesLocked(entries: List<TrashEntry>) {
        runCatching {
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("filePath", e.filePath)
                        put("displayName", e.displayName)
                        put("kind", e.kind.name)
                        put("mimeType", e.mimeType)
                        put("sizeBytes", e.sizeBytes)
                        put("durationMs", e.durationMs)
                        put("width", e.width)
                        put("height", e.height)
                        put("dateAddedSec", e.dateAddedSec)
                        put("trashedAtMs", e.trashedAtMs)
                        put("isFavorite", e.isFavorite)
                    }
                )
            }
            indexFile.writeText(arr.toString())
        }
    }
}
