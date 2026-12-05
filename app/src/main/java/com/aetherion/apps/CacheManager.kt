package com.aetherion.fileguard.apps

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class AppRow(
    val pkg: String,
    val label: String,
    val appBytes: Long?,
    val dataBytes: Long?,
    val cacheBytes: Long?
)

/**
 * Batasan Android: aplikasi biasa tidak boleh menghapus cache app lain. Di sini hanya (1) membaca ukuran
 * (butuh Akses Penggunaan yang diberikan pengguna), (2) membuka App Info, (3) membersihkan cache SENDIRI.
 */
class CacheManager(private val ctx: Context) {

    @Suppress("DEPRECATION")
    fun hasUsageAccess(): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        } else {
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    suspend fun loadApps(): List<AppRow> = withContext(Dispatchers.IO) {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val pkgs = pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != ctx.packageName }
        val ssm = ctx.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
        val usage = hasUsageAccess()
        pkgs.mapNotNull { pkg ->
            runCatching {
                val ai = pm.getApplicationInfo(pkg, 0)
                val stats = if (usage) {
                    runCatching {
                        ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle())
                    }.getOrNull()
                } else null
                AppRow(
                    pkg = pkg,
                    label = pm.getApplicationLabel(ai).toString(),
                    appBytes = stats?.appBytes,
                    dataBytes = stats?.dataBytes,
                    cacheBytes = stats?.cacheBytes
                )
            }.getOrNull()
        }.sortedWith(compareByDescending<AppRow> { it.cacheBytes ?: -1L }.thenBy { it.label.lowercase() })
    }

    private fun dirSize(d: File?): Long {
        if (d == null || !d.exists()) return 0
        return d.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun ownCacheSize(): Long = dirSize(ctx.cacheDir) + dirSize(ctx.externalCacheDir)

    /** Hanya isi cacheDir / externalCacheDir. Database, DataStore, dan Recycle Bin (filesDir) tidak disentuh. */
    suspend fun clearOwnCache(): Long = withContext(Dispatchers.IO) {
        val before = ownCacheSize()
        listOfNotNull(ctx.cacheDir, ctx.externalCacheDir).forEach { dir ->
            dir.listFiles()?.forEach { it.deleteRecursively() }
        }
        (before - ownCacheSize()).coerceAtLeast(0)
    }
}
