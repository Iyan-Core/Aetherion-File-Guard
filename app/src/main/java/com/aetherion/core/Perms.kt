package com.aetherion.fileguard.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat

object Perms {
    fun required(): Array<String> = when {
        Build.VERSION.SDK_INT >= 33 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO
        )
        Build.VERSION.SDK_INT >= 29 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        else -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
    }

    private fun granted(ctx: Context, p: String) =
        ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    fun hasAll(ctx: Context) = required().all { granted(ctx, it) }
    fun hasAny(ctx: Context) = required().any { granted(ctx, it) }

    /** Akses Semua File (Android 11+). Di Android 10 ke bawah tidak diperlukan. */
    fun hasAllFiles(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager() else true

    fun openAllFilesSettings(ctx: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Alasan setiap permission, ditampilkan kepada pengguna. */
    val explanations = listOf(
        "Baca Gambar / Video / Audio" to "Untuk mendaftar, mengukur ukuran, dan mendeteksi duplikat file media. Tidak ada data yang dikirim keluar perangkat.",
        "Tulis penyimpanan (Android 8-9)" to "Hanya untuk menghapus dan memulihkan file media di Android versi lama.",
        "Akses Semua File (opsional)" to "Agar file ZIP/RAR, TXT, dokumen, dan APK milik aplikasi lain dapat terdaftar. Hanya dipakai untuk membaca daftar dan menghapus file yang Anda setujui. Boleh dilewati; alternatifnya pilih folder lewat Settings.",
        "Akses Penggunaan (opsional)" to "Hanya untuk menampilkan ukuran aplikasi/data/cache di halaman Apps. Diberikan manual di Pengaturan sistem.",
        "Pilih Folder (SAF)" to "Alternatif tanpa Akses Semua File: dokumen, APK, dan arsip dipindai hanya pada folder yang Anda pilih sendiri."
    )
}
