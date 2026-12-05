package com.aetherion.fileguard.scan

import android.content.Context
import android.net.Uri
import com.aetherion.fileguard.data.AppDatabase
import com.aetherion.fileguard.data.ScanHistoryEntity
import com.aetherion.fileguard.data.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ScanState(
    val running: Boolean = false,
    val phase: String = "",
    val scanned: Int = 0
)

/**
 * Pemindaian dapat dihentikan (cancel) kapan saja. Baris basi baru dihapus setelah satu sumber
 * selesai penuh, dan hash dipakai ulang, sehingga memulai lagi aman dan cepat (resume).
 */
class ScanManager(
    private val ctx: Context,
    private val db: AppDatabase,
    private val settings: SettingsStore,
    private val detector: DuplicateDetector,
    private val scope: CoroutineScope
) {
    val state = MutableStateFlow(ScanState())
    private var job: Job? = null
    private val media = MediaScanner(ctx)
    private val saf = SafScanner(ctx)

    /** Media + semua folder SAF. */
    fun startFull() = launch(full = true)

    /** Hanya MediaStore (murah): dipakai observer & saat aplikasi dibuka. */
    fun refreshMedia() = launch(full = false)

    fun cancel() {
        job?.cancel()
    }

    fun rebuildDuplicates() {
        synchronized(this) {
            if (job?.isActive == true) return
            job = scope.launch(Dispatchers.Default) {
                state.value = ScanState(true, "Mendeteksi duplikat")
                try {
                    detector.run(settings.current().protection()) { p -> state.update { it.copy(phase = p) } }
                } finally {
                    state.value = ScanState()
                }
            }
        }
    }

    private fun launch(full: Boolean) {
        synchronized(this) {
            if (job?.isActive == true) return
            job = scope.launch(Dispatchers.Default) { run(full) }
        }
    }

    private fun hasPersistedRead(tree: String) =
        ctx.contentResolver.persistedUriPermissions.any { it.uri.toString() == tree && it.isReadPermission }

    private suspend fun run(full: Boolean) {
        val started = System.currentTimeMillis()
        val histId = db.history().insert(ScanHistoryEntity(startedAt = started, finishedAt = null, status = "RUNNING", filesScanned = 0, totalBytes = 0))
        var status = "CANCELLED"
        var count = 0
        state.value = ScanState(true, "Memindai MediaStore", 0)
        try {
            val s = settings.current()
            val scanId = started
            media.scan(scanId) { batch ->
                db.files().insertAll(batch)
                count += batch.size
                state.update { it.copy(scanned = count) }
            }
            db.files().deleteStale("media", scanId)

            if (full) {
                db.files().deleteSafNotIn(s.trees.toList())
                for (tree in s.trees) {
                    if (!hasPersistedRead(tree)) continue
                    state.update { it.copy(phase = "Memindai folder pilihan") }
                    try {
                        saf.scan(Uri.parse(tree), scanId) { batch ->
                            db.files().insertAll(batch)
                            count += batch.size
                            state.update { it.copy(scanned = count) }
                        }
                        db.files().deleteStale(tree, scanId)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                    }
                }
            }
            state.update { it.copy(phase = "Mendeteksi duplikat") }
            detector.run(s.protection()) { p -> state.update { it.copy(phase = p) } }
            status = "COMPLETED"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            status = "FAILED"
        } finally {
            withContext(NonCancellable) {
                db.history().finish(histId, System.currentTimeMillis(), status, count, db.files().totalBytes())
                state.value = ScanState()
            }
        }
    }
}
