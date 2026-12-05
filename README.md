# Aetherion FileGuard Pro

Aplikasi Android native (Kotlin, Jetpack Compose, MVVM + Repository, Room, DataStore) untuk memindai,
menganalisis, dan membersihkan penyimpanan secara aman. Semua proses berjalan lokal. Developer: **Iyan-Core**.

- Package: `com.aetherion.fileguard` | Versi: 1.0.0 | minSdk 26 | targetSdk/compileSdk 35
- Tanpa API/AI/backend berbayar. Tanpa `MANAGE_EXTERNAL_STORAGE`. Tanpa penghapusan otomatis di latar belakang.

## Build APK via GitHub Actions (manual)
1. Push seluruh isi folder ini ke repository GitHub.
2. Buka tab **Actions** -> workflow **Build APK** -> **Run workflow**.
3. Setelah selesai, unduh artifact **Aetherion-FileGuard-Pro-APK** (file `Aetherion-FileGuard-Pro-1.0.0-release.apk`).
   Workflow menjalankan lint, unit test, lalu `assembleRelease`.

APK release ditandatangani dengan debug keystore otomatis agar bisa langsung dipasang. Untuk distribusi Play Store,
ganti `signingConfig` di `app/build.gradle.kts` dengan keystore milik Iyan-Core.

Gradle Wrapper: workflow membuat `gradlew` otomatis bila belum ada (Gradle 8.9). Anda juga dapat
menjalankan `gradle wrapper --gradle-version 8.9` lokal lalu commit `gradlew`, `gradlew.bat`, dan `gradle/wrapper/gradle-wrapper.jar`.

## Status verifikasi
Proyek ini **belum dikompilasi atau dijalankan** di lingkungan penyusun (tanpa akses jaringan untuk Gradle/Android SDK).
Keberhasilan build baru terbukti setelah workflow benar-benar berjalan hijau. Bila ada galat kompilasi, kirim lognya.

## Fitur yang berfungsi (sesuai desain)
- Pemindaian MediaStore (gambar, video, audio, file lain yang terindeks) + folder pilihan via SAF (dokumen, APK, arsip).
- Metadata nyata: nama, ekstensi, ukuran, lokasi, dibuat/ditambahkan, diubah, diakses (bila terbaca), selain itu "Tidak tersedia".
- Pemantauan perubahan: ContentObserver (saat aplikasi terbuka) memicu refresh MediaStore inkremental; tombol Refresh Now.
- Deteksi duplikat: ukuran -> SHA-256 streaming -> kelompok hash; nama sama + hash beda tidak dianggap duplikat; satu salinan utama selalu dipertahankan.
- Smart Clean Draft: SAFE / REVIEW / PROTECTED, checkbox, Select All Safe, Deselect All, Keep File, Remove From Draft, Approve Selected, Delete Approved.
- Safe Delete: validasi ulang, salin ke Recycle Bin internal (diverifikasi), hapus asli dengan persetujuan sistem; Restore & Permanent Delete (dengan konfirmasi).
- Cache Manager: ukuran app/data/cache (butuh Akses Penggunaan), Open App Settings, Clear Own Cache.
- Dashboard penyimpanan dari pengukuran nyata; riwayat pemindaian; pengaturan proteksi.

## Keterbatasan Android
- Dokumen/APK/arsip tidak terlihat di MediaStore untuk aplikasi tanpa `MANAGE_EXTERNAL_STORAGE` -> perlu memilih folder (SAF). Android 11+ memblokir pemilihan root penyimpanan, `Download`, `Android/data`, `Android/obb`.
- File media milik aplikasi lain: penghapusan selalu meminta dialog persetujuan sistem.
- Restore MediaStore menyimpan file sebagai salinan baru di lokasi asli (jika diizinkan) atau `.../Restored/`; timestamp dibuat/ditambahkan akan menjadi waktu pemulihan.
- Recycle Bin disimpan di penyimpanan internal aplikasi; jika ruang tidak cukup, file dilewati (kecuali pengguna memilih hapus permanen). Menghapus data aplikasi/uninstall akan mengosongkan Recycle Bin.
- Cache aplikasi lain tidak dapat dihapus oleh aplikasi biasa; hanya diarahkan ke App Info -> Storage -> Clear cache.
- Pemantauan real-time hanya selama aplikasi terbuka (tanpa layanan latar belakang demi hemat baterai).
