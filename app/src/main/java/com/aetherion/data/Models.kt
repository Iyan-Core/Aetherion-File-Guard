package com.aetherion.fileguard.data

enum class FileCategory(val label: String) {
    IMAGES("Gambar"), VIDEOS("Video"), AUDIO("Audio"), DOCUMENTS("Dokumen"),
    APK("APK"), ARCHIVES("ZIP/RAR"), OTHER("Lainnya");

    companion object {
        private val IMG = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "svg", "dng")
        private val VID = setOf("mp4", "mkv", "avi", "mov", "3gp", "webm", "m4v", "wmv", "flv")
        private val AUD = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "amr", "wma")
        private val DOC = setOf(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "odt", "ods",
            "odp", "csv", "rtf", "epub", "md"
        )
        private val APKS = setOf("apk", "xapk", "apks", "apkm")
        private val ARC = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")

        fun of(ext: String, mime: String?): FileCategory {
            val e = ext.lowercase()
            return when {
                e in IMG -> IMAGES
                e in VID -> VIDEOS
                e in AUD -> AUDIO
                e in DOC -> DOCUMENTS
                e in APKS -> APK
                e in ARC -> ARCHIVES
                mime?.startsWith("image/") == true -> IMAGES
                mime?.startsWith("video/") == true -> VIDEOS
                mime?.startsWith("audio/") == true -> AUDIO
                else -> OTHER
            }
        }

        fun parse(name: String): FileCategory = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

enum class Risk { SAFE, REVIEW, PROTECTED }

enum class FileFilter(val label: String) {
    ALL("Semua"), IMAGES("Gambar"), VIDEOS("Video"), AUDIO("Audio"), DOCUMENTS("Dokumen"),
    APK("APK"), ARCHIVES("ZIP/RAR"), DOWNLOADS("Unduhan"), RECENT("Terbaru"),
    LARGE("File Besar"), DUPLICATES("Duplikat"), EMPTY("Kosong"), TEMP("Sementara")
}
