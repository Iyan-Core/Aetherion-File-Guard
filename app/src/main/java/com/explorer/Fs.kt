package com.aetherion.fileguard.explorer

import android.content.Context
import android.os.Environment
import android.os.StatFs
import com.aetherion.fileguard.core.Protection
import com.aetherion.fileguard.core.ProtectionConfig
import java.io.File
import java.io.IOException

data class FsItem(
    val file: File,
    val isDir: Boolean,
    val name: String,
    val size: Long,
    val modified: Long,
    val childCount: Int
)

data class Vol(val name: String, val root: File, val total: Long, val free: Long, val removable: Boolean)

enum class SortBy(val label: String) { NAME("Nama"), SIZE("Ukuran"), DATE("Tanggal") }

object Fs {
    fun root(): File = Environment.getExternalStorageDirectory()

    /** Penyimpanan internal + kartu SD (bila terpasang), beserta kapasitas nyata dari StatFs. */
    fun volumes(ctx: Context): List<Vol> {
        val primary = root()
        val roots = LinkedHashMap<String, File>()
        roots[primary.absolutePath] = primary
        try {
            ctx.getExternalFilesDirs(null).filterNotNull().forEach { f ->
                val p = f.absolutePath
                val i = p.indexOf("/Android/data")
                if (i > 0) {
                    val r = File(p.substring(0, i))
                    if (!roots.containsKey(r.absolutePath)) roots[r.absolutePath] = r
                }
            }
        } catch (_: Exception) {
        }
        var sd = 0
        return roots.values.map { r ->
            val isPrimary = r.absolutePath == primary.absolutePath
            val st = try { StatFs(r.absolutePath) } catch (e: Exception) { null }
            val name = if (isPrimary) "Penyimpanan Internal" else {
                sd++
                if (sd == 1) "Kartu SD" else "Kartu SD $sd"
            }
            Vol(name, r, st?.totalBytes ?: 0L, st?.availableBytes ?: 0L, !isPrimary)
        }
    }

    /** Daftar isi folder; folder selalu di atas file. */
    fun list(dir: File, showHidden: Boolean, sort: SortBy, asc: Boolean): List<FsItem> {
        val children = dir.listFiles() ?: return emptyList()
        val items = children
            .filter { showHidden || !it.name.startsWith(".") }
            .map { f ->
                val d = f.isDirectory
                FsItem(f, d, f.name, if (d) 0L else f.length(), f.lastModified(), if (d) (f.list()?.size ?: 0) else 0)
            }
        val cmp: Comparator<FsItem> = when (sort) {
            SortBy.NAME -> compareBy<FsItem, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortBy.SIZE -> compareBy<FsItem> { it.size }
            SortBy.DATE -> compareBy<FsItem> { it.modified }
        }
        val sorted = items.sortedWith(if (asc) cmp else cmp.reversed())
        return sorted.sortedByDescending { it.isDir }
    }

    /** Nama tujuan yang belum dipakai: "nama (1).ext". */
    fun uniqueTarget(dir: File, name: String, isDir: Boolean): File {
        var t = File(dir, name)
        if (!t.exists()) return t
        val dot = name.lastIndexOf('.')
        val base = if (!isDir && dot > 0) name.substring(0, dot) else name
        val ext = if (!isDir && dot > 0) name.substring(dot) else ""
        var i = 1
        while (true) {
            t = File(dir, "$base ($i)$ext")
            if (!t.exists()) return t
            i++
        }
    }

    fun isInside(child: File, parent: File): Boolean {
        val c = child.canonicalPath
        val p = parent.canonicalPath
        return c == p || c.startsWith(p + File.separator)
    }

    /** Salin rekursif; ukuran setiap file diverifikasi. */
    fun copyRecursive(src: File, dest: File) {
        if (src.isDirectory) {
            if (!dest.mkdirs() && !dest.isDirectory) throw IOException("Gagal membuat folder ${dest.name}")
            src.listFiles()?.forEach { copyRecursive(it, File(dest, it.name)) }
        } else {
            src.inputStream().use { i -> dest.outputStream().use { o -> i.copyTo(o) } }
            if (dest.length() != src.length()) {
                dest.delete()
                throw IOException("Ukuran salinan tidak cocok: ${src.name}")
            }
            dest.setLastModified(src.lastModified())
        }
    }

    /** (total byte, jumlah file) */
    fun sizeOf(f: File): Pair<Long, Int> {
        if (f.isFile) return f.length() to 1
        var bytes = 0L
        var n = 0
        f.walkTopDown().forEach { c ->
            if (c.isFile) {
                bytes += c.length()
                n++
            }
        }
        return bytes to n
    }

    fun validName(name: String): String? {
        val n = name.trim()
        return when {
            n.isEmpty() -> "Nama tidak boleh kosong"
            n == "." || n == ".." -> "Nama tidak valid"
            n.contains('/') || n.contains('\\') || n.contains('\u0000') -> "Nama tidak boleh mengandung / atau \\"
            n.length > 255 -> "Nama terlalu panjang"
            else -> null
        }
    }

    /** Alasan item tidak boleh dihapus/dipindah/diganti namanya; null bila boleh. */
    fun blockedReason(f: File, cfg: ProtectionConfig): String? {
        val n = Protection.normalize(f.absolutePath)
        if (n.isEmpty()) return "Root penyimpanan"
        if (!n.contains('/') && f.isDirectory) return "Folder inti sistem (${f.name})"
        if (Protection.isAndroidPrivate(n)) return "Direktori sistem / data aplikasi"
        for (folder in cfg.folders) {
            val p = Protection.normalize(folder)
            if (p.isNotEmpty() && (n == p || n.startsWith("$p/"))) return "Folder terlindungi"
        }
        val ext = f.extension.lowercase()
        if (!f.isDirectory && (ext in Protection.SYSTEM_EXTENSIONS || ext in cfg.extensions)) {
            return "Ekstensi dilindungi (.$ext)"
        }
        return null
    }

    /** Memeriksa item beserta isinya bila folder. */
    fun firstBlockedInTree(f: File, cfg: ProtectionConfig): String? {
        blockedReason(f, cfg)?.let { return "${f.name}: $it" }
        if (f.isDirectory) {
            val n = Protection.normalize(f.absolutePath)
            for (folder in cfg.folders) {
                val p = Protection.normalize(folder)
                if (p.isNotEmpty() && p.startsWith("$n/")) return "${f.name}: berisi folder terlindungi"
            }
            for (child in f.walkTopDown()) {
                if (child.isFile) {
                    val ext = child.extension.lowercase()
                    if (ext in Protection.SYSTEM_EXTENSIONS || ext in cfg.extensions) {
                        return "${f.name}: berisi file dilindungi (${child.name})"
                    }
                }
            }
        }
        return null
    }
}
