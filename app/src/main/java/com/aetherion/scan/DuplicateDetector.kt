package com.aetherion.fileguard.scan

import android.content.Context
import android.net.Uri
import com.aetherion.fileguard.core.KeeperSelector
import com.aetherion.fileguard.core.ProtectionConfig
import com.aetherion.fileguard.data.AppDatabase
import com.aetherion.fileguard.data.DuplicateEntity
import com.aetherion.fileguard.data.FileEntity
import com.aetherion.fileguard.data.HashEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * Tahap: (A) kelompokkan berdasarkan ukuran, (B) hash SHA-256 streaming hanya untuk ukuran yang sama,
 * (C) kelompokkan berdasarkan hash. Nama sama + hash beda TIDAK dianggap duplikat.
 */
class DuplicateDetector(private val ctx: Context, private val db: AppDatabase) {

    suspend fun run(cfg: ProtectionConfig, onProgress: (String) -> Unit = {}) {
        val sizes = db.files().sizesWithDuplicates()
        val groups = HashMap<String, MutableList<FileEntity>>()
        var i = 0
        for (size in sizes) {
            val candidates = db.files().bySize(size)
            for (f in candidates) {
                val h = hashOf(f) ?: continue
                groups.getOrPut(h) { mutableListOf() }.add(f)
            }
            i++
            if (i % 5 == 0 || i == sizes.size) onProgress("Menghitung SHA-256 $i/${sizes.size}")
        }
        val rows = ArrayList<DuplicateEntity>()
        for ((hash, list) in groups) {
            if (list.size < 2) continue
            val keeper = KeeperSelector.choose(list, cfg)
            for (f in list) rows.add(DuplicateEntity(f.uri, hash, f.uri == keeper.uri, list.size))
        }
        db.duplicates().replaceAll(rows)
        db.hashes().pruneOrphans()
    }

    /** SHA-256 dengan cache (berlaku selama ukuran & waktu modifikasi tidak berubah). */
    suspend fun hashOf(f: FileEntity): String? {
        val cached = db.hashes().get(f.uri)
        if (cached != null && cached.size == f.size && cached.modified == f.modified) return cached.sha256
        val h = sha256(Uri.parse(f.uri), f.size) ?: return null
        db.hashes().upsert(HashEntity(f.uri, f.size, f.modified, h))
        return h
    }

    private suspend fun sha256(uri: Uri, expectedSize: Long): String? = withContext(Dispatchers.IO) {
        try {
            ctx.contentResolver.openInputStream(uri)?.use { ins ->
                val md = MessageDigest.getInstance("SHA-256")
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = ins.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                    total += n
                    ensureActive()
                }
                if (total != expectedSize) null
                else md.digest().joinToString("") { "%02x".format(it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
}
