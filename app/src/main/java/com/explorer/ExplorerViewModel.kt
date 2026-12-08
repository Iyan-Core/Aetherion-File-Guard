package com.aetherion.fileguard.explorer

import android.app.Application
import android.content.Context
import android.media.MediaScannerConnection
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aetherion.fileguard.FileGuardApp
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.data.FileCategory
import com.aetherion.fileguard.data.TrashEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class Clip(val paths: List<String>, val move: Boolean)
data class FsInfo(
    val name: String, val path: String, val isDir: Boolean, val bytes: Long, val files: Int, val modified: Long,
    val parent: String = "", val type: String = "", val folders: Int = 0,
    val canRead: Boolean = true, val canWrite: Boolean = true, val hidden: Boolean = false
)

enum class Section(val label: String) {
    RECENT("File Baru"), IMAGES("Gambar"), VIDEOS("Video"), AUDIO("Audio"),
    DOCS("Dokumen"), DOWNLOADS("Unduhan"), ARCHIVES("ZIP/RAR"), APK("APK")
}
data class FsDeletePlan(val files: List<File>, val blocked: List<String>, val bytes: Long, val count: Int, val hasDirs: Boolean)

class ExplorerViewModel(app: Application) : AndroidViewModel(app) {
    private val c = (app as FileGuardApp).container
    private val ctx: Context get() = getApplication()

    val volumes = MutableStateFlow<List<Vol>>(emptyList())
    val volRoot = MutableStateFlow(Fs.root())
    val home = MutableStateFlow(true)
    val section = MutableStateFlow<Section?>(null)
    val sectionFiles = MutableStateFlow<List<FsItem>>(emptyList())
    val gridView = MutableStateFlow(false)
    val dir = MutableStateFlow(Fs.root())
    val items = MutableStateFlow<List<FsItem>>(emptyList())
    val loading = MutableStateFlow(false)
    val sort = MutableStateFlow(SortBy.NAME)
    val asc = MutableStateFlow(true)
    val showHidden = MutableStateFlow(false)
    val query = MutableStateFlow("")
    val selected = MutableStateFlow<Set<String>>(emptySet())
    val clip = MutableStateFlow<Clip?>(null)
    val busy = MutableStateFlow<String?>(null)
    val message = MutableStateFlow<String?>(null)
    val info = MutableStateFlow<FsInfo?>(null)
    val deletePlan = MutableStateFlow<FsDeletePlan?>(null)

    // ------------------------------------------------------------ navigasi
    fun load() {
        viewModelScope.launch {
            loading.value = true
            val d = dir.value
            items.value = withContext(Dispatchers.IO) { Fs.list(d, showHidden.value, sort.value, asc.value) }
            loading.value = false
        }
    }

    fun openDir(d: File) {
        dir.value = d
        query.value = ""
        selected.value = emptySet()
        load()
    }

    fun up(): Boolean {
        val parent = dir.value.parentFile
        if (dir.value.absolutePath == volRoot.value.absolutePath || parent == null) return false
        openDir(parent)
        return true
    }

    // ------------------------------------------------------------ beranda / penyimpanan / bagian
    fun loadVolumes() {
        viewModelScope.launch {
            volumes.value = withContext(Dispatchers.IO) { Fs.volumes(ctx) }
        }
    }

    fun goHome() {
        home.value = true
        section.value = null
        selected.value = emptySet()
        query.value = ""
        loadVolumes()
    }

    fun openVolume(v: Vol) {
        volRoot.value = v.root
        home.value = false
        section.value = null
        openDir(v.root)
    }

    fun toggleGrid() { gridView.value = !gridView.value }

    fun openSection(sec: Section) {
        home.value = false
        section.value = sec
        selected.value = emptySet()
        query.value = ""
        viewModelScope.launch {
            loading.value = true
            sectionFiles.value = withContext(Dispatchers.IO) { collect(sec) }
            loading.value = false
        }
    }

    /** Dari daftar bagian: buka folder tempat file berada. */
    fun openFolderOf(f: File) {
        val parent = f.parentFile ?: return
        val v = volumes.value.firstOrNull { Fs.isInside(parent, it.root) }
        if (v != null) volRoot.value = v.root
        section.value = null
        home.value = false
        openDir(parent)
    }

    private fun collect(sec: Section): List<FsItem> {
        val out = ArrayList<FsItem>()
        val vols = Fs.volumes(ctx)
        val hiddenOk = showHidden.value
        for (v in vols) {
            val base = v.root
            base.walkTopDown()
                .onEnter { d ->
                    !(d.parentFile == base && d.name == "Android") && (hiddenOk || d == base || !d.name.startsWith("."))
                }
                .forEach { f ->
                    if (!f.isFile) return@forEach
                    if (!hiddenOk && f.name.startsWith(".")) return@forEach
                    val cat = FileCategory.of(f.extension, null)
                    val ok = when (sec) {
                        Section.RECENT -> true
                        Section.IMAGES -> cat == FileCategory.IMAGES
                        Section.VIDEOS -> cat == FileCategory.VIDEOS
                        Section.AUDIO -> cat == FileCategory.AUDIO
                        Section.DOCS -> cat == FileCategory.DOCUMENTS
                        Section.ARCHIVES -> cat == FileCategory.ARCHIVES
                        Section.APK -> cat == FileCategory.APK
                        Section.DOWNLOADS -> f.absolutePath.contains("/Download", ignoreCase = true)
                    }
                    if (ok) out += FsItem(f, false, f.name, f.length(), f.lastModified(), 0)
                }
        }
        out.sortByDescending { it.modified }
        return if (sec == Section.RECENT || out.size > 500) out.take(500) else out
    }

    /** Pilih satu item saja (untuk menu ⋮ per item). */
    fun only(f: File) { selected.value = setOf(f.absolutePath) }
    fun copyOne(f: File) { only(f); toClip(false) }
    fun cutOne(f: File) { only(f); toClip(true) }
    fun deleteOne(f: File) { only(f); requestDelete() }

    fun setSort(s: SortBy) { sort.value = s; load() }
    fun toggleAsc() { asc.value = !asc.value; load() }
    fun toggleHidden() { showHidden.value = !showHidden.value; load() }

    // ------------------------------------------------------------ pilihan
    fun toggle(f: File) {
        val p = f.absolutePath
        selected.value = if (p in selected.value) selected.value - p else selected.value + p
    }

    fun selectAll(list: List<FsItem>) { selected.value = list.map { it.file.absolutePath }.toSet() }
    fun clearSelection() { selected.value = emptySet() }

    // ------------------------------------------------------------ salin / potong / tempel
    fun toClip(move: Boolean) {
        val paths = selected.value.toList()
        if (paths.isEmpty()) return
        clip.value = Clip(paths, move)
        selected.value = emptySet()
        message.value = "${paths.size} item ${if (move) "dipotong" else "disalin"}. Buka folder tujuan lalu ketuk Tempel."
    }

    fun cancelClip() { clip.value = null }

    private fun reload() {
        load()
        section.value?.let { openSection(it) }
    }

    fun paste() {
        val cl = clip.value ?: return
        val target = dir.value
        viewModelScope.launch {
            busy.value = "Menempel..."
            val cfg = c.settings.current().protection()
            var ok = 0
            val errors = mutableListOf<String>()
            val touched = mutableListOf<String>()
            withContext(Dispatchers.IO) {
                for (p in cl.paths) {
                    val src = File(p)
                    var dest: File? = null
                    try {
                        if (!src.exists()) {
                            errors += "${src.name}: tidak ditemukan"
                            continue
                        }
                        if (src.isDirectory && Fs.isInside(target, src)) {
                            errors += "${src.name}: tidak bisa ditempel ke dalam dirinya sendiri"
                            continue
                        }
                        if (cl.move) {
                            val reason = Fs.blockedReason(src, cfg)
                            if (reason != null) {
                                errors += "${src.name}: $reason"
                                continue
                            }
                            if (src.parentFile?.canonicalPath == target.canonicalPath) {
                                errors += "${src.name}: sudah berada di folder ini"
                                continue
                            }
                        }
                        val d = Fs.uniqueTarget(target, src.name, src.isDirectory)
                        dest = d
                        if (cl.move) {
                            if (!src.renameTo(d)) {
                                Fs.copyRecursive(src, d)
                                if (!src.deleteRecursively()) errors += "${src.name}: tersalin, tetapi asli gagal dihapus"
                            }
                        } else {
                            Fs.copyRecursive(src, d)
                        }
                        touched += p
                        touched += d.absolutePath
                        ok++
                    } catch (e: Exception) {
                        errors += "${src.name}: ${e.message}"
                        val partial = dest
                        if (partial != null && partial.exists() && !cl.move) partial.deleteRecursively()
                    }
                }
            }
            rescan(touched)
            clip.value = null
            busy.value = null
            message.value = "Selesai: $ok item" + if (errors.isNotEmpty()) ". Gagal/dilewati: " + errors.take(3).joinToString("; ") else ""
            reload()
        }
    }

    // ------------------------------------------------------------ ganti nama / folder baru
    fun rename(f: File, newName: String) {
        val err = Fs.validName(newName)
        if (err != null) { message.value = err; return }
        viewModelScope.launch {
            val reason = Fs.blockedReason(f, c.settings.current().protection())
            if (reason != null) { message.value = "Tidak dapat mengganti nama: $reason"; return@launch }
            val target = File(f.parentFile, newName.trim())
            val ok = withContext(Dispatchers.IO) { !target.exists() && f.renameTo(target) }
            message.value = if (ok) "Diganti menjadi ${target.name}" else "Gagal: nama sudah ada atau tidak diizinkan"
            if (ok) rescan(listOf(f.absolutePath, target.absolutePath))
            selected.value = emptySet()
            reload()
        }
    }

    fun mkdir(name: String) {
        val err = Fs.validName(name)
        if (err != null) { message.value = err; return }
        viewModelScope.launch {
            val t = File(dir.value, name.trim())
            val ok = withContext(Dispatchers.IO) { !t.exists() && t.mkdir() }
            message.value = if (ok) "Folder dibuat: ${t.name}" else "Gagal: nama sudah ada atau tidak diizinkan"
            reload()
        }
    }

    // ------------------------------------------------------------ info
    fun showInfo(f: File) {
        viewModelScope.launch {
            val i = withContext(Dispatchers.IO) {
                val (b, n) = Fs.sizeOf(f)
                val dirs = if (f.isDirectory) f.walkTopDown().count { it.isDirectory && it != f } else 0
                val mime = if (f.isDirectory) "Folder" else
                    (android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "Tidak diketahui")
                FsInfo(
                    f.name, f.absolutePath, f.isDirectory, b, n, f.lastModified(),
                    parent = f.parent ?: "", type = mime, folders = dirs,
                    canRead = f.canRead(), canWrite = f.canWrite(), hidden = f.name.startsWith(".")
                )
            }
            info.value = i
        }
    }

    fun dismissInfo() { info.value = null }

    // ------------------------------------------------------------ hapus
    fun requestDelete() {
        val files = selected.value.map { File(it) }
        if (files.isEmpty()) return
        viewModelScope.launch {
            busy.value = "Memeriksa..."
            val cfg = c.settings.current().protection()
            val plan = withContext(Dispatchers.IO) {
                val ok = mutableListOf<File>()
                val blocked = mutableListOf<String>()
                var bytes = 0L
                var count = 0
                var dirs = false
                for (f in files) {
                    val r = Fs.firstBlockedInTree(f, cfg)
                    if (r != null) {
                        blocked += r
                        continue
                    }
                    val (b, n) = Fs.sizeOf(f)
                    bytes += b
                    count += n
                    if (f.isDirectory) dirs = true
                    ok += f
                }
                FsDeletePlan(ok, blocked, bytes, count, dirs)
            }
            busy.value = null
            deletePlan.value = plan
        }
    }

    fun cancelDelete() { deletePlan.value = null }

    /** File -> Recycle Bin (dapat di-Restore). Folder -> hapus permanen, hanya bila [permanentDirs]. */
    fun confirmDelete(permanentDirs: Boolean) {
        val plan = deletePlan.value ?: return
        deletePlan.value = null
        viewModelScope.launch {
            busy.value = "Menghapus..."
            var trashed = 0
            var perm = 0
            var skipped = 0
            var failed = 0
            var freed = 0L
            val touched = mutableListOf<String>()
            for (f in plan.files) {
                if (f.isFile) {
                    val sz = f.length()
                    if (trashFile(f)) {
                        trashed++
                        freed += sz
                        touched += f.absolutePath
                    } else failed++
                } else if (permanentDirs) {
                    val (b, _) = withContext(Dispatchers.IO) { Fs.sizeOf(f) }
                    val ok = withContext(Dispatchers.IO) { f.deleteRecursively() }
                    if (ok) {
                        perm++
                        freed += b
                    } else failed++
                } else {
                    skipped++
                }
            }
            rescan(touched)
            selected.value = emptySet()
            busy.value = null
            message.value = "Recycle Bin: $trashed | Folder dihapus permanen: $perm | Dilewati: $skipped | Gagal: $failed | Dibebaskan: ${Format.bytes(freed)}"
            reload()
        }
    }

    private suspend fun trashFile(f: File): Boolean = withContext(Dispatchers.IO) {
        if (!f.isFile) return@withContext false
        val dest = File(c.deleter.trashDir, UUID.randomUUID().toString())
        try {
            val size = f.length()
            f.inputStream().use { i -> dest.outputStream().use { o -> i.copyTo(o) } }
            if (dest.length() != size) {
                dest.delete()
                return@withContext false
            }
            val id = c.db.trash().insert(
                TrashEntity(
                    trashFile = dest.name,
                    originalName = f.name,
                    originalLocation = f.parent ?: "",
                    source = "FILE",
                    relativePath = null,
                    absolutePath = f.absolutePath,
                    parentUri = null,
                    category = FileCategory.of(f.extension, null).name,
                    mime = null,
                    size = size,
                    modified = f.lastModified().takeIf { it > 0 },
                    created = null,
                    deletedAt = System.currentTimeMillis()
                )
            )
            if (f.delete()) {
                true
            } else {
                dest.delete()
                c.db.trash().delete(id)
                false
            }
        } catch (e: CancellationException) {
            dest.delete()
            throw e
        } catch (e: Exception) {
            dest.delete()
            false
        }
    }

    /** Memberi tahu MediaStore tentang file yang berubah (hanya file, bukan folder). */
    private fun rescan(paths: List<String>) {
        val files = paths.filter { !File(it).isDirectory }.distinct()
        if (files.isEmpty()) return
        try {
            MediaScannerConnection.scanFile(ctx, files.toTypedArray(), null, null)
        } catch (_: Exception) {
        }
    }
}
