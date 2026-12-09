package com.aetherion.fileguard.core

import com.aetherion.fileguard.data.FileCategory
import com.aetherion.fileguard.data.FileEntity
import com.aetherion.fileguard.data.Risk

object Temp {
    val EXT = setOf("tmp", "temp", "crdownload", "part", "partial", "download", "cache")
    val ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")
    val TEXT_EXT = setOf("txt")
}

const val DAY_MS = 24L * 60 * 60 * 1000

data class DupInfo(val groupKey: String, val isKeeper: Boolean, val copies: Int)

data class AdvisorConfig(
    val protection: ProtectionConfig,
    val largeBytes: Long,
    val oldDownloadMs: Long,
    val now: Long
)

data class Recommendation(
    val file: FileEntity,
    val risk: Risk,
    val reason: String,
    val keeper: FileEntity?,
    val categoryLabel: String,
    val dup: Boolean = false
)

object CleanupAdvisor {
    private fun rec(f: FileEntity, risk: Risk, reason: String, keeper: FileEntity? = null) =
        Recommendation(f, risk, reason, keeper, FileCategory.parse(f.category).label)

    /** Null = bukan kandidat. Tidak pernah memutuskan hanya dari nama/umur/ukuran. */
    fun evaluate(f: FileEntity, dup: DupInfo?, keeper: FileEntity?, cfg: AdvisorConfig): Recommendation? {
        Protection.reason(f, cfg.protection)?.let { return rec(f, Risk.PROTECTED, it) }

        if (dup != null) {
            if (dup.isKeeper) {
                return rec(f, Risk.PROTECTED, "Salinan utama duplikat (${dup.copies} salinan) - dipertahankan").copy(dup = true)
            }
            if (keeper == null) return rec(f, Risk.REVIEW, "Duplikat, tetapi file utama tidak ditemukan").copy(dup = true)
            return if (f.category == FileCategory.DOCUMENTS.name) {
                rec(f, Risk.REVIEW, "Duplikat dokumen (SHA-256 identik dengan ${keeper.name})", keeper).copy(dup = true)
            } else {
                rec(f, Risk.SAFE, "Duplikat terverifikasi SHA-256. Salinan utama: ${keeper.name} di ${keeper.location}", keeper).copy(dup = true)
            }
        }

        val ageMs = f.modified?.let { cfg.now - it }
        val ext = f.ext.lowercase()
        if (ext in Temp.EXT || f.name.endsWith("~")) {
            return if (ageMs == null || ageMs < DAY_MS) {
                rec(f, Risk.REVIEW, "File sementara yang baru diubah (<24 jam) atau tanpa tanggal - mungkin masih dipakai")
            } else {
                rec(f, Risk.SAFE, "File sementara (.$ext) tidak diubah >24 jam")
            }
        }
        if (f.size == 0L) return rec(f, Risk.REVIEW, "File kosong (0 byte)")

        if (ext in Temp.ARCHIVE_EXT) {
            return rec(f, Risk.REVIEW, "Arsip .$ext - gunakan Preview untuk memeriksa sebelum menghapus")
        }
        if (ext in Temp.TEXT_EXT) {
            return rec(f, Risk.REVIEW, "File teks .$ext - gunakan Preview untuk memeriksa isinya sebelum menghapus")
        }

        val inDownloads = f.location.lowercase().contains("download")
        if (f.category == FileCategory.DOCUMENTS.name && !inDownloads) {
            return rec(f, Risk.PROTECTED, "Dokumen dilindungi secara default")
        }
        if (f.size >= cfg.largeBytes) {
            return rec(f, Risk.REVIEW, "File besar (${Format.bytes(f.size)}) - kegunaan belum dapat dipastikan")
        }
        if (inDownloads && ageMs != null && ageMs > cfg.oldDownloadMs) {
            return if (f.category == FileCategory.APK.name) {
                rec(f, Risk.REVIEW, "APK lama di Unduhan - mungkin sudah terpasang")
            } else {
                rec(f, Risk.REVIEW, "Unduhan lama (>${cfg.oldDownloadMs / DAY_MS} hari)")
            }
        }
        return null
    }
}

object KeeperSelector {
    private val COPY_PATTERN = Regex("""\(\d+\)|copy|salinan""", RegexOption.IGNORE_CASE)

    /** Pilih satu salinan yang paling aman dipertahankan (deterministik). */
    fun choose(files: List<FileEntity>, cfg: ProtectionConfig): FileEntity {
        fun score(f: FileEntity): Int {
            var s = 0
            if (Protection.reason(f, cfg) != null) s -= 1000
            val loc = f.location.lowercase()
            if (loc.contains("download") || loc.contains("cache") || loc.contains("temp") || loc.contains("tmp")) s += 50
            if (COPY_PATTERN.containsMatchIn(f.name)) s += 30
            return s
        }
        return files.sortedWith(
            compareBy<FileEntity>({ score(it) }, { it.modified ?: Long.MAX_VALUE }, { it.name.length }, { it.uri })
        ).first()
    }
}
