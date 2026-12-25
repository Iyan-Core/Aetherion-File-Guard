package com.aetherion.fileguard.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.database.ContentObserver
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.aetherion.fileguard.FileGuardApp
import com.aetherion.fileguard.apps.AppRow
import com.aetherion.fileguard.core.AdvisorConfig
import com.aetherion.fileguard.core.DAY_MS
import com.aetherion.fileguard.core.DupInfo
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.core.Meta
import com.aetherion.fileguard.core.Perms
import com.aetherion.fileguard.core.Protection
import com.aetherion.fileguard.core.Recommendation
import com.aetherion.fileguard.core.CleanupAdvisor
import com.aetherion.fileguard.core.Temp
import com.aetherion.fileguard.data.FileCategory
import com.aetherion.fileguard.data.FileEntity
import com.aetherion.fileguard.data.FileFilter
import com.aetherion.fileguard.data.FileRow
import com.aetherion.fileguard.data.Risk
import com.aetherion.fileguard.data.ScanHistoryEntity
import com.aetherion.fileguard.data.Settings
import com.aetherion.fileguard.data.TrashEntity
import com.aetherion.fileguard.delete.Validation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FilesQuery(val filter: FileFilter = FileFilter.ALL, val search: String = "")

data class StorageStats(
    val total: Long = 0, val free: Long = 0,
    val images: Long = 0, val videos: Long = 0, val audio: Long = 0, val documents: Long = 0,
    val downloads: Long = 0, val other: Long = 0,
    val dupCount: Int = 0, val dupBytes: Long = 0, val safeBytes: Long = 0, val safeCount: Int = 0,
    val files: Int = 0
) {
    val used: Long get() = (total - free).coerceAtLeast(0)
}

data class DeletePlan(val recs: List<Recommendation>, val bytes: Long, val notTrashable: Int)
data class ResultInfo(val title: String, val body: String, val needsRescan: Boolean = false)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val c = (app as FileGuardApp).container
    private val dao = c.db.files()
    private val ctx: Context get() = getApplication()

    val settings: StateFlow<Settings> = c.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val scanState = c.scan.state
    val message = MutableStateFlow<String?>(null)
    val resultInfo = MutableStateFlow<ResultInfo?>(null)
    val history: StateFlow<List<ScanHistoryEntity>> =
        c.db.history().observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val trashItems: StateFlow<List<TrashEntity>> =
        c.db.trash().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ------------------------------------------------------------ Files (paging)
    val filesQuery = MutableStateFlow(FilesQuery())
    fun setFilter(f: FileFilter) { filesQuery.value = filesQuery.value.copy(filter = f) }
    fun setSearch(s: String) { filesQuery.value = filesQuery.value.copy(search = s.trim()) }

    val pagedFiles: Flow<PagingData<FileRow>> =
        combine(filesQuery, settings.map { it.largeMb }.distinctUntilChanged()) { q, large -> q to large }
            .flatMapLatest { (q, large) ->
                Pager(PagingConfig(pageSize = 40, enablePlaceholders = false)) {
                    val s = q.search
                    when (q.filter) {
                        FileFilter.ALL -> dao.pagedAll(null, s)
                        FileFilter.IMAGES -> dao.pagedAll(FileCategory.IMAGES.name, s)
                        FileFilter.VIDEOS -> dao.pagedAll(FileCategory.VIDEOS.name, s)
                        FileFilter.AUDIO -> dao.pagedAll(FileCategory.AUDIO.name, s)
                        FileFilter.DOCUMENTS -> dao.pagedAll(FileCategory.DOCUMENTS.name, s)
                        FileFilter.APK -> dao.pagedAll(FileCategory.APK.name, s)
                        FileFilter.ARCHIVES -> dao.pagedAll(FileCategory.ARCHIVES.name, s)
                        FileFilter.DOWNLOADS -> dao.pagedDownloads(s)
                        FileFilter.RECENT -> dao.pagedRecent(System.currentTimeMillis() - 7 * DAY_MS, s)
                        FileFilter.LARGE -> dao.pagedLarge(large * 1024L * 1024L, s)
                        FileFilter.DUPLICATES -> dao.pagedDuplicates(s)
                        FileFilter.EMPTY -> dao.pagedEmpty(s)
                        FileFilter.TEMP -> dao.pagedTemp(Temp.EXT.toList(), s)
                    }
                }.flow
            }.cachedIn(viewModelScope)

    // ------------------------------------------------------------ Smart Clean draft
    val selected = MutableStateFlow<Set<String>>(emptySet())
    val approved = MutableStateFlow<Set<String>>(emptySet())
    val hidden = MutableStateFlow<Set<String>>(emptySet())
    val draftFilter = MutableStateFlow<Risk?>(null)
    private val refreshDraft = MutableStateFlow(0)

    val draft: StateFlow<List<Recommendation>> =
        combine(c.settings.flow, dao.observeCount(), c.db.duplicates().observeCount(), refreshDraft) { s, _, _, _ -> s }
            .debounce(600)
            .mapLatest { buildDraft(it) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private suspend fun buildDraft(s: Settings): List<Recommendation> {
        val now = System.currentTimeMillis()
        val cfg = AdvisorConfig(s.protection(), s.largeMb * 1024L * 1024L, s.oldDays * DAY_MS, now)
        val cands = dao.candidates(
            cfg.largeBytes, Temp.EXT.toList(), now - cfg.oldDownloadMs,
            (Temp.ARCHIVE_EXT + Temp.TEXT_EXT).toList()
        )
        val dups = c.db.duplicates().all().associateBy { it.uri }
        val keeperByGroup = dups.values.filter { it.isKeeper }.associate { it.groupKey to it.uri }
        val keeperFiles = dao.keeperFiles().associateBy { it.uri }
        return cands.mapNotNull { f ->
            val d = dups[f.uri]
            val keeper = d?.let { keeperFiles[keeperByGroup[it.groupKey]] }
            CleanupAdvisor.evaluate(f, d?.let { DupInfo(it.groupKey, it.isKeeper, it.copies) }, keeper, cfg)
        }.sortedWith(compareBy<Recommendation> { it.risk.ordinal }.thenByDescending { it.file.size })
    }

    /** Filter jenis: "ZIP" (arsip) atau "TXT" (file teks); null = semua. */
    val draftKind = MutableStateFlow<String?>(null)
    val draftSearch = MutableStateFlow("")

    private fun kindMatches(kind: String?, r: Recommendation): Boolean = when (kind) {
        "ZIP" -> r.file.ext.lowercase() in Temp.ARCHIVE_EXT
        "TXT" -> r.file.ext.lowercase() in Temp.TEXT_EXT
        "DUP" -> r.dup
        else -> true
    }

    val visibleDraft: StateFlow<List<Recommendation>> =
        combine(draft, hidden, draftFilter, draftKind, draftSearch) { d, h, f, k, q ->
            d.filter {
                it.file.uri !in h && (f == null || it.risk == f) && kindMatches(k, it) &&
                    (q.isBlank() || it.file.name.contains(q.trim(), ignoreCase = true))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setDraftKind(k: String?) { draftKind.value = k }
    fun setDraftSearch(q: String) { draftSearch.value = q }

    fun toggleSelect(r: Recommendation) {
        if (r.risk == Risk.PROTECTED) return
        val u = r.file.uri
        if (u in selected.value || u in approved.value) {
            selected.value = selected.value - u
            approved.value = approved.value - u
        } else selected.value = selected.value + u
    }

    fun selectAllSafe() {
        selected.value = selected.value +
            draft.value.filter { it.risk == Risk.SAFE && it.file.uri !in hidden.value }.map { it.file.uri }
    }

    /** Pilih cerdas: hanya duplikat berstatus SAFE (salinan utama selalu dipertahankan). */
    fun selectSafeDuplicates() {
        val ids = draft.value.filter { it.dup && it.risk == Risk.SAFE && it.file.uri !in hidden.value }.map { it.file.uri }
        selected.value = selected.value + ids
        message.value = "${ids.size} duplikat aman dipilih. Lanjutkan dengan Approve Selected."
    }

    /** Dipanggil dari Home: buka Smart Clean dengan filter tertentu. */
    fun presetDraft(risk: Risk?, kind: String?) {
        draftFilter.value = risk
        draftKind.value = kind
        draftSearch.value = ""
    }

    fun deselectAll() { selected.value = emptySet(); approved.value = emptySet() }

    fun approveSelected() {
        val ok = draft.value.filter { it.risk != Risk.PROTECTED && it.file.uri in selected.value }.map { it.file.uri }.toSet()
        if (ok.isEmpty()) { message.value = "Pilih item terlebih dahulu."; return }
        approved.value = approved.value + ok
        selected.value = selected.value - ok
        message.value = "${ok.size} item disetujui."
    }

    fun keepFile(r: Recommendation) {
        viewModelScope.launch { c.settings.addFile(r.file.uri) }
        selected.value = selected.value - r.file.uri
        approved.value = approved.value - r.file.uri
        message.value = "${r.file.name} dilindungi dan tidak akan disentuh."
    }

    fun removeFromDraft(r: Recommendation) {
        hidden.value = hidden.value + r.file.uri
        selected.value = selected.value - r.file.uri
        approved.value = approved.value - r.file.uri
    }

    fun setDraftFilter(r: Risk?) { draftFilter.value = r }

    // ------------------------------------------------------------ hapus
    val pendingPlan = MutableStateFlow<DeletePlan?>(null)
    val deleting = MutableStateFlow(false)
    private val consentChannel = Channel<IntentSender>(Channel.BUFFERED)
    val consentRequests: Flow<IntentSender> = consentChannel.receiveAsFlow()
    private var consentDeferred: CompletableDeferred<Boolean>? = null

    private suspend fun askConsent(sender: IntentSender): Boolean {
        val d = CompletableDeferred<Boolean>()
        consentDeferred = d
        consentChannel.send(sender)
        return d.await()
    }

    fun onConsentResult(ok: Boolean) { consentDeferred?.complete(ok) }

    private fun makePlan(recs: List<Recommendation>) = DeletePlan(
        recs, recs.sumOf { it.file.size }, recs.size - c.deleter.trashFitCount(recs.map { it.file })
    )

    fun prepareDelete() {
        val recs = draft.value.filter {
            it.file.uri in approved.value && it.risk != Risk.PROTECTED && it.file.uri !in hidden.value
        }
        if (recs.isEmpty()) { message.value = "Belum ada item yang disetujui (gunakan Approve Selected)."; return }
        pendingPlan.value = makePlan(recs)
    }

    /** Satu tombol: setujui semua yang dipilih lalu tampilkan rencana hapus (tetap ada konfirmasi). */
    fun approveAndDelete() {
        approveSelectedQuiet()
        prepareDelete()
    }

    private fun approveSelectedQuiet() {
        val ok = draft.value.filter { it.risk != Risk.PROTECTED && it.file.uri in selected.value }.map { it.file.uri }.toSet()
        approved.value = approved.value + ok
        selected.value = selected.value - ok
    }

    fun manualDelete(f: FileEntity) {
        viewModelScope.launch {
            val reason = Protection.reason(f, c.settings.current().protection())
            if (reason != null) { message.value = "Tidak dapat dihapus: $reason"; return@launch }
            pendingPlan.value = makePlan(
                listOf(Recommendation(f, Risk.REVIEW, "Dipilih manual oleh pengguna", null, FileCategory.parse(f.category).label))
            )
        }
    }

    fun cancelPlan() { pendingPlan.value = null }

    fun confirmDelete(allowPermanent: Boolean) {
        val plan = pendingPlan.value ?: return
        pendingPlan.value = null
        viewModelScope.launch {
            deleting.value = true
            try {
                val cfg = c.settings.current().protection()
                when (val v = c.deleter.validate(plan.recs, cfg)) {
                    is Validation.Stale -> resultInfo.value = ResultInfo(
                        "Penghapusan dibatalkan",
                        "Beberapa file berubah sejak pemindaian atau tidak lagi valid. Tidak ada file yang dihapus. " +
                            "Jalankan pemindaian ulang.\n\n" + v.reasons.take(8).joinToString("\n") { "- $it" },
                        needsRescan = true
                    )
                    Validation.Ok -> {
                        val rep = c.deleter.deleteApproved(plan.recs, allowPermanent, ::askConsent)
                        selected.value = selected.value - rep.deletedUris
                        approved.value = approved.value - rep.deletedUris
                        resultInfo.value = ResultInfo(
                            "Selesai",
                            "Dipindahkan ke Recycle Bin: ${rep.trashed}\n" +
                                "Dihapus permanen: ${rep.permanent}\n" +
                                "Dilewati (tidak muat di Recycle Bin): ${rep.skipped}\n" +
                                "Gagal / ditolak sistem: ${rep.failed}\n" +
                                "Kapasitas dibebaskan: ${Format.bytes(rep.bytesFreed)}"
                        )
                        c.scan.rebuildDuplicates()
                    }
                }
            } finally {
                deleting.value = false
            }
        }
    }

    fun dismissResult() { resultInfo.value = null }

    fun rescanFromResult() { resultInfo.value = null; refreshNow() }

    // ------------------------------------------------------------ Recycle Bin
    fun restore(t: TrashEntity) {
        viewModelScope.launch {
            c.deleter.restore(t)
                .onSuccess { message.value = "${t.originalName} dipulihkan ke: $it"; c.scan.refreshMedia() }
                .onFailure { message.value = "Gagal memulihkan: ${it.message}" }
        }
    }

    fun restoreMany(list: List<TrashEntity>) {
        viewModelScope.launch {
            var ok = 0
            var fail = 0
            for (t in list) c.deleter.restore(t).onSuccess { ok++ }.onFailure { fail++ }
            if (ok > 0) c.scan.refreshMedia()
            message.value = "Dipulihkan: $ok" + if (fail > 0) " | Gagal: $fail" else ""
        }
    }

    fun permanentDeleteMany(list: List<TrashEntity>) {
        viewModelScope.launch {
            for (t in list) c.deleter.permanentDelete(t)
            message.value = "${list.size} file dihapus permanen dari Recycle Bin."
        }
    }

    fun permanentDelete(t: TrashEntity) {
        viewModelScope.launch {
            c.deleter.permanentDelete(t)
            message.value = "${t.originalName} dihapus permanen."
        }
    }

    // ------------------------------------------------------------ aktivitas terbaru
    val recentFiles: StateFlow<List<FileEntity>> =
        dao.recent(6).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ------------------------------------------------------------ statistik
    val storage: StateFlow<StorageStats> =
        combine(dao.categorySizes(), dao.downloadsBytes(), dao.dupStats(), draft) { cats, dl, dup, d ->
            val m = cats.associate { it.category to it.bytes }
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val safe = d.filter { it.risk == Risk.SAFE }
            StorageStats(
                total = stat.totalBytes, free = stat.availableBytes,
                images = m[FileCategory.IMAGES.name] ?: 0, videos = m[FileCategory.VIDEOS.name] ?: 0,
                audio = m[FileCategory.AUDIO.name] ?: 0, documents = m[FileCategory.DOCUMENTS.name] ?: 0,
                downloads = dl,
                other = (m[FileCategory.APK.name] ?: 0) + (m[FileCategory.ARCHIVES.name] ?: 0) + (m[FileCategory.OTHER.name] ?: 0),
                dupCount = dup.count, dupBytes = dup.bytes,
                safeBytes = safe.sumOf { it.file.size }, safeCount = safe.size,
                files = cats.sumOf { it.cnt }
            )
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StorageStats())

    // ------------------------------------------------------------ scan & monitoring
    private var observer: ContentObserver? = null
    private val changeTick = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            changeTick.drop(1).debounce(2000).collect {
                if (Perms.hasAny(ctx) && !c.scan.state.value.running) c.scan.refreshMedia()
            }
        }
    }

    fun startMonitoring() {
        if (observer != null) return
        val o = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { changeTick.value = changeTick.value + 1 }
        }
        ctx.contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, o)
        observer = o
    }

    fun stopMonitoring() {
        observer?.let { ctx.contentResolver.unregisterContentObserver(it) }
        observer = null
    }

    override fun onCleared() { stopMonitoring() }

    fun onAppStart() {
        viewModelScope.launch {
            if (Perms.hasAny(ctx)) {
                startMonitoring()
                if (dao.count() == 0) c.scan.startFull() else c.scan.refreshMedia()
            }
        }
    }

    fun onPermissionResult() {
        if (Perms.hasAny(ctx)) { startMonitoring(); c.scan.startFull() }
    }

    fun refreshNow() {
        refreshDraft.value = refreshDraft.value + 1
        c.scan.startFull()
    }

    fun cancelScan() = c.scan.cancel()

    // ------------------------------------------------------------ pengaturan
    fun addScanTree(uri: Uri) {
        try {
            ctx.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: Exception) {
            message.value = "Folder tidak dapat diberi izin permanen: ${e.message}"
            return
        }
        viewModelScope.launch { c.settings.addTree(uri.toString()); c.scan.startFull() }
    }

    fun removeScanTree(tree: String) {
        viewModelScope.launch {
            c.settings.removeTree(tree)
            dao.deleteBySourceKey(tree)
            try {
                ctx.contentResolver.releasePersistableUriPermission(Uri.parse(tree), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (_: Exception) {}
            c.scan.rebuildDuplicates()
        }
    }

    fun addProtectedFolder(uri: Uri) {
        val path = Meta.docIdToLocation(DocumentsContract.getTreeDocumentId(uri))
        viewModelScope.launch { c.settings.addFolder(path); message.value = "Folder dilindungi: $path" }
    }

    fun removeProtectedFolder(s: String) = viewModelScope.launch { c.settings.removeFolder(s) }

    fun addProtectedExt(raw: String) {
        val e = raw.trim().trimStart('.').lowercase()
        if (e.isEmpty()) return
        viewModelScope.launch { c.settings.addExt(e) }
    }

    fun removeProtectedExt(s: String) = viewModelScope.launch { c.settings.removeExt(s) }

    fun toggleProtectFile(uri: String) {
        viewModelScope.launch {
            if (uri in c.settings.current().protectedFiles) c.settings.removeFile(uri) else c.settings.addFile(uri)
        }
    }

    fun removeProtectedFile(uri: String) = viewModelScope.launch { c.settings.removeFile(uri) }
    fun setLargeMb(v: Int) = viewModelScope.launch { c.settings.setLargeMb(v) }
    fun setOldDays(v: Int) = viewModelScope.launch { c.settings.setOldDays(v) }

    // ------------------------------------------------------------ Apps / cache
    val apps = MutableStateFlow<List<AppRow>>(emptyList())
    val appsLoading = MutableStateFlow(false)
    val ownCache = MutableStateFlow(0L)
    val usageAccess = MutableStateFlow(false)

    fun loadApps() {
        viewModelScope.launch {
            appsLoading.value = true
            usageAccess.value = c.cache.hasUsageAccess()
            ownCache.value = c.cache.ownCacheSize()
            apps.value = c.cache.loadApps()
            appsLoading.value = false
        }
    }

    fun clearOwnCache() {
        viewModelScope.launch {
            val freed = c.cache.clearOwnCache()
            ownCache.value = c.cache.ownCacheSize()
            message.value = "Cache aplikasi ini dibersihkan: ${Format.bytes(freed)}"
        }
    }
}
