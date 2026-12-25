package com.aetherion.fileguard.delete

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.aetherion.fileguard.core.Perms
import com.aetherion.fileguard.core.Protection
import com.aetherion.fileguard.core.ProtectionConfig
import com.aetherion.fileguard.core.Recommendation
import com.aetherion.fileguard.data.AppDatabase
import com.aetherion.fileguard.data.FileCategory
import com.aetherion.fileguard.data.FileEntity
import com.aetherion.fileguard.data.Risk
import com.aetherion.fileguard.data.TrashEntity
import com.aetherion.fileguard.scan.DuplicateDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed class Validation {
    object Ok : Validation()
    data class Stale(val reasons: List<String>) : Validation()
}

data class DeleteReport(
    val trashed: Int,
    val permanent: Int,
    val skipped: Int,
    val failed: Int,
    val bytesFreed: Long,
    val deletedUris: Set<String>
)

private class Staged(val file: FileEntity, val trashId: Long, val trashFile: File)

/**
 * Alur: validasi ulang -> salin ke Recycle Bin internal (diverifikasi ukuran) -> hapus asli lewat API
 * Android (persetujuan sistem bila perlu) -> bila gagal/ditolak, salinan Recycle Bin dibatalkan.
 * Tidak pernah berpura-pura file masuk Recycle Bin.
 */
class SafeDeleteEngine(
    private val ctx: Context,
    private val db: AppDatabase,
    private val detector: DuplicateDetector
) {
    private val resolver = ctx.contentResolver
    val trashDir = File(ctx.filesDir, "trash").apply { mkdirs() }

    // ------------------------------------------------------------------ validasi
    suspend fun validate(recs: List<Recommendation>, cfg: ProtectionConfig): Validation =
        withContext(Dispatchers.IO) {
            val bad = mutableListOf<String>()
            val batch = recs.map { it.file.uri }.toSet()
            for (r in recs) {
                ensureActive()
                val f = r.file
                if (r.risk == Risk.PROTECTED || Protection.reason(f, cfg) != null) {
                    bad += "${f.name}: kini dilindungi"; continue
                }
                val cur = stat(f)
                if (cur == null || cur.first != f.size || cur.second != f.modified) {
                    bad += "${f.name}: berubah atau hilang sejak pemindaian"; continue
                }
                val k = r.keeper
                if (k != null) {
                    if (k.uri in batch) { bad += "${f.name}: file utama ikut terpilih"; continue }
                    val kc = stat(k)
                    if (kc == null || kc.first != k.size || kc.second != k.modified) {
                        bad += "${f.name}: file utama tidak valid"; continue
                    }
                    val h1 = detector.hashOf(f)
                    val h2 = detector.hashOf(k)
                    if (h1 == null || h1 != h2) bad += "${f.name}: hash tidak cocok dengan file utama"
                }
            }
            if (bad.isEmpty()) Validation.Ok else Validation.Stale(bad)
        }

    private fun stat(f: FileEntity): Pair<Long, Long?>? = try {
        val uri = Uri.parse(f.uri)
        if (f.source == "SAF") {
            resolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    c.getLong(0) to (if (c.isNull(1)) null else c.getLong(1).takeIf { it > 0 })
                } else null
            }
        } else {
            resolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val sec = c.getLong(1)
                    c.getLong(0) to (if (sec > 0) sec * 1000 else null)
                } else null
            }
        }
    } catch (e: Exception) {
        null
    }

    private fun exists(f: FileEntity): Boolean = try {
        resolver.query(Uri.parse(f.uri), arrayOf("_id"), null, null, null)?.use { it.count > 0 } ?: false
    } catch (e: Exception) {
        false
    }

    // ------------------------------------------------------------------ rencana
    /** Berapa file yang muat di Recycle Bin internal (ruang kosong + cadangan 100 MB). */
    fun trashFitCount(files: List<FileEntity>): Int {
        var free = trashDir.usableSpace - 100L * 1024 * 1024
        var n = 0
        for (f in files) {
            if (f.size <= free) { free -= f.size; n++ }
        }
        return n
    }

    // ------------------------------------------------------------------ eksekusi
    suspend fun deleteApproved(
        recs: List<Recommendation>,
        allowPermanent: Boolean,
        requestConsent: suspend (IntentSender) -> Boolean
    ): DeleteReport {
        val staged = mutableListOf<Staged>()
        val direct = mutableListOf<FileEntity>()
        var skipped = 0
        for (r in recs) {
            val s = stage(r.file)
            when {
                s != null -> staged += s
                allowPermanent -> direct += r.file
                else -> skipped++
            }
        }
        val toDelete = staged.map { it.file } + direct
        val gone = if (toDelete.isEmpty()) emptySet() else deleteOriginals(toDelete, requestConsent)

        var failed = 0
        var trashed = 0
        for (s in staged) {
            if (s.file.uri in gone) trashed++ else {
                rollback(s); failed++
            }
        }
        var permanent = 0
        for (f in direct) if (f.uri in gone) permanent++ else failed++

        gone.toList().chunked(500).forEach {
            db.files().deleteByUris(it)
            db.duplicates().deleteByUris(it)
        }
        val freed = toDelete.filter { it.uri in gone }.sumOf { it.size }
        return DeleteReport(trashed, permanent, skipped, failed, freed, gone)
    }

    private suspend fun stage(f: FileEntity): Staged? = withContext(Dispatchers.IO) {
        val dest = File(trashDir, UUID.randomUUID().toString())
        try {
            val copied = resolver.openInputStream(Uri.parse(f.uri))?.use { ins ->
                dest.outputStream().use { out -> ins.copyTo(out) }
                true
            } ?: false
            if (!copied || dest.length() != f.size) {
                dest.delete()
                return@withContext null
            }
            val id = db.trash().insert(
                TrashEntity(
                    trashFile = dest.name, originalName = f.name, originalLocation = f.location,
                    source = f.source, relativePath = f.relativePath, absolutePath = f.absolutePath,
                    parentUri = f.parentUri, category = f.category, mime = f.mime, size = f.size,
                    modified = f.modified, created = f.created, deletedAt = System.currentTimeMillis()
                )
            )
            Staged(f, id, dest)
        } catch (e: CancellationException) {
            dest.delete()
            throw e
        } catch (e: Exception) {
            dest.delete()
            null
        }
    }

    private suspend fun rollback(s: Staged) {
        s.trashFile.delete()
        db.trash().delete(s.trashId)
    }

    private suspend fun deleteOriginals(
        files: List<FileEntity>,
        requestConsent: suspend (IntentSender) -> Boolean
    ): Set<String> {
        val gone = mutableSetOf<String>()
        val (saf, media0) = files.partition { it.source == "SAF" }
        for (f in saf) {
            val ok = try {
                DocumentsContract.deleteDocument(resolver, Uri.parse(f.uri))
            } catch (e: Exception) {
                false
            }
            if (ok) gone += f.uri
        }
        // Dengan izin Akses Semua File: hapus langsung dari penyimpanan (internal & kartu SD),
        // tanpa dialog sistem yang sering menolak file non-media seperti APK/ZIP.
        val rest = mutableListOf<FileEntity>()
        for (f in media0) {
            val path = f.absolutePath
            var done = false
            if (path != null && Perms.hasAllFiles()) {
                val file = File(path)
                done = try {
                    file.isFile && file.length() == f.size && file.delete()
                } catch (e: Exception) {
                    false
                }
                if (done) {
                    try { MediaScannerConnection.scanFile(ctx, arrayOf(path), null, null) } catch (_: Exception) {}
                    gone += f.uri
                }
            }
            if (!done) rest += f
        }
        val media = rest
        if (media.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val uris = media.map { Uri.parse(it.uri) }
                try {
                    val sender = MediaStore.createDeleteRequest(resolver, uris).intentSender
                    requestConsent(sender)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                }
                for (f in media) if (!exists(f)) gone += f.uri
            } else {
                for (f in media) if (deleteLegacy(Uri.parse(f.uri), requestConsent)) gone += f.uri
            }
        }
        return gone
    }

    private suspend fun deleteLegacy(uri: Uri, requestConsent: suspend (IntentSender) -> Boolean): Boolean {
        try {
            return resolver.delete(uri, null, null) > 0
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= 29 && e is RecoverableSecurityException) {
                val ok = requestConsent(e.userAction.actionIntent.intentSender)
                if (ok) return try {
                    resolver.delete(uri, null, null) > 0
                } catch (e2: Exception) {
                    false
                }
            }
            return false
        } catch (e: Exception) {
            return false
        }
    }

    // ------------------------------------------------------------------ restore / hapus permanen
    suspend fun restore(t: TrashEntity): Result<String> = withContext(Dispatchers.IO) {
        val src = File(trashDir, t.trashFile)
        if (!src.exists()) return@withContext Result.failure(IllegalStateException("File di Recycle Bin tidak ditemukan"))
        try {
            val where = when {
                t.source == "FILE" -> restoreFile(t, src)
                t.source == "SAF" -> restoreSaf(t, src)
                Build.VERSION.SDK_INT >= 29 -> restoreMediaStore(t, src)
                else -> restoreLegacy(t, src)
            }
            src.delete()
            db.trash().delete(t.id)
            Result.success(where)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mimeOf(t: TrashEntity): String =
        t.mime ?: MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(t.originalName.substringAfterLast('.', "").lowercase())
        ?: "application/octet-stream"

    private fun restoreSaf(t: TrashEntity, src: File): String {
        val parent = Uri.parse(requireNotNull(t.parentUri) { "Lokasi asli tidak diketahui" })
        val newUri = DocumentsContract.createDocument(resolver, parent, mimeOf(t), t.originalName)
            ?: error("Gagal membuat file di lokasi asli (izin folder mungkin dicabut)")
        copyVerified(src, newUri, t.size)
        return t.originalLocation
    }

    /** File yang dihapus lewat Explorer: dikembalikan ke jalur aslinya (butuh Akses Semua File). */
    private fun restoreFile(t: TrashEntity, src: File): String {
        val path = requireNotNull(t.absolutePath) { "Lokasi asli tidak diketahui" }
        val orig = File(path)
        val parent = orig.parentFile ?: error("Folder asal tidak valid")
        if (!parent.isDirectory && !parent.mkdirs()) error("Tidak dapat membuat folder asal")
        var target = orig
        if (target.exists()) target = File(parent, "restored_" + orig.name)
        src.copyTo(target, overwrite = false)
        if (target.length() != t.size) {
            target.delete()
            error("Ukuran hasil pemulihan tidak cocok")
        }
        t.modified?.let { target.setLastModified(it) }
        MediaScannerConnection.scanFile(ctx, arrayOf(target.path), null, null)
        return parent.path
    }

    private fun restoreMediaStore(t: TrashEntity, src: File): String {
        val category = FileCategory.parse(t.category)
        val base = when (category) {
            FileCategory.IMAGES -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            FileCategory.VIDEOS -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            FileCategory.AUDIO -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val fallbackDir = when (category) {
            FileCategory.IMAGES -> "Pictures/Restored/"
            FileCategory.VIDEOS -> "Movies/Restored/"
            FileCategory.AUDIO -> "Music/Restored/"
            else -> "Download/Restored/"
        }
        fun insert(rel: String): Uri? {
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, t.originalName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(t))
                put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            return try {
                resolver.insert(base, v)
            } catch (e: IllegalArgumentException) {
                null
            }
        }
        val originalRel = t.relativePath?.let { if (it.endsWith("/")) it else "$it/" }
        var used = originalRel
        var uri = originalRel?.let { insert(it) }
        if (uri == null) {
            used = fallbackDir
            uri = insert(fallbackDir)
        }
        uri ?: error("MediaStore menolak pemulihan")
        copyVerified(src, uri, t.size)
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return used ?: fallbackDir
    }

    @Suppress("DEPRECATION")
    private fun restoreLegacy(t: TrashEntity, src: File): String {
        val path = requireNotNull(t.absolutePath) { "Lokasi asli tidak diketahui" }
        var target = File(path)
        target.parentFile?.mkdirs()
        if (target.exists()) {
            target = File(target.parentFile, "restored_" + target.name)
        }
        src.copyTo(target, overwrite = false)
        if (target.length() != t.size) {
            target.delete()
            error("Ukuran hasil pemulihan tidak cocok")
        }
        t.modified?.let { target.setLastModified(it) }
        MediaScannerConnection.scanFile(ctx, arrayOf(target.path), null, null)
        return target.parent ?: path
    }

    private fun copyVerified(src: File, dest: Uri, expected: Long) {
        resolver.openOutputStream(dest, "w")?.use { out -> src.inputStream().use { it.copyTo(out) } }
            ?: error("Tidak dapat menulis ke lokasi tujuan")
        val written = resolver.openInputStream(dest)?.use { ins ->
            var n = 0L
            val buf = ByteArray(64 * 1024)
            while (true) {
                val r = ins.read(buf)
                if (r < 0) break
                n += r
            }
            n
        } ?: -1L
        if (written != expected) {
            try { resolver.delete(dest, null, null) } catch (_: Exception) {}
            error("Ukuran hasil pemulihan tidak cocok")
        }
    }

    suspend fun permanentDelete(t: TrashEntity) = withContext(Dispatchers.IO) {
        File(trashDir, t.trashFile).delete()
        db.trash().delete(t.id)
    }
}
