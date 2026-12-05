package com.aetherion.fileguard.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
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

    /** Alasan setiap permission, ditampilkan kepada pengguna. */
    val explanations = listOf(
        "Baca Gambar / Video / Audio" to "Untuk mendaftar, mengukur ukuran, dan mendeteksi duplikat file media. Tidak ada data yang dikirim keluar perangkat.",
        "Tulis penyimpanan (Android 8-9)" to "Hanya untuk menghapus dan memulihkan file media di Android versi lama.",
        "Akses Penggunaan (opsional)" to "Hanya untuk menampilkan ukuran aplikasi/data/cache di halaman Apps. Diberikan manual di Pengaturan sistem.",
        "Pilih Folder (SAF)" to "Dokumen, APK, dan arsip hanya dapat dipindai pada folder yang Anda pilih sendiri."
    )
}
