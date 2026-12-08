package com.aetherion.fileguard.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Format {
    fun bytes(b: Long): String {
        if (b < 1024) return "$b B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var v = b.toDouble()
        var i = -1
        while (v >= 1024 && i < units.lastIndex) {
            v /= 1024
            i++
        }
        return String.format(Locale.US, "%.2f %s", v, units[i])
    }

    fun day(ms: Long?): String =
        if (ms == null || ms <= 0) "Tidak tersedia"
        else SimpleDateFormat("EEEE, dd MMM yyyy", Locale.getDefault()).format(Date(ms))

    /** Timestamp nyata dari metadata; null/0 -> "Tidak tersedia". */
    fun time(ms: Long?): String =
        if (ms == null || ms <= 0) "Tidak tersedia"
        else SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.getDefault()).format(Date(ms))
}

object Meta {
    fun mediaMillis(sec: Long): Long? = if (sec > 0) sec * 1000 else null
    fun safMillis(ms: Long): Long? = if (ms > 0) ms else null

    /** "primary:Download/x" -> "/storage/emulated/0/Download/x" ; "ABCD-1234:Foo" -> "/storage/ABCD-1234/Foo" */
    fun docIdToLocation(docId: String): String {
        val a = docId.replaceFirst(Regex("^primary:"), "/storage/emulated/0/")
        return a.replaceFirst(Regex("^([^/:]+):"), "/storage/$1/")
    }
}
