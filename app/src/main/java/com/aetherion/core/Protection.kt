package com.aetherion.fileguard.core

import com.aetherion.fileguard.data.FileEntity

data class ProtectionConfig(
    val folders: Set<String> = emptySet(),
    val extensions: Set<String> = emptySet(),
    val files: Set<String> = emptySet()
)

object Protection {
    /** Ekstensi yang selalu dilindungi: database, kunci/sertifikat, backup chat terenkripsi, dll. */
    val SYSTEM_EXTENSIONS = setOf(
        "db", "sqlite", "sqlite3", "db-wal", "db-shm", "keystore", "jks", "pem", "key",
        "kdbx", "p12", "pfx", "crypt12", "crypt14", "crypt15", "nomedia", "ovpn"
    )

    fun normalize(raw: String): String {
        var s = raw.replace('\\', '/')
        s = s.replace(Regex("^/storage/(emulated/\\d+|[^/]+)/?"), "")
        s = s.replace(Regex("^[^/:]+:"), "")
        return s.trim('/').lowercase()
    }

    fun isAndroidPrivate(normalized: String): Boolean {
        val first = normalized.substringBefore('/')
        return first == "android" || first == "data"
    }

    /** Mengembalikan alasan proteksi, atau null bila file tidak dilindungi. */
    fun reason(f: FileEntity, cfg: ProtectionConfig): String? {
        val loc = normalize(f.location)
        val ext = f.ext.lowercase()
        if (f.uri in cfg.files) return "Ditandai 'Pertahankan' oleh pengguna"
        if (ext in SYSTEM_EXTENSIONS || ext in cfg.extensions) return "Ekstensi dilindungi (.$ext)"
        if (isAndroidPrivate(loc)) return "Direktori sistem / data aplikasi"
        for (folder in cfg.folders) {
            val n = normalize(folder)
            if (n.isNotEmpty() && (loc == n || loc.startsWith("$n/"))) return "Berada di folder terlindungi"
        }
        if (f.name.startsWith(".")) return "File tersembunyi"
        return null
    }
}
