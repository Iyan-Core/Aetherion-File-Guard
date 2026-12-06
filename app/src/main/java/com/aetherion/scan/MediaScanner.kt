package com.aetherion.fileguard.scan

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import com.aetherion.fileguard.core.Meta
import com.aetherion.fileguard.core.Protection
import com.aetherion.fileguard.data.FileCategory
import com.aetherion.fileguard.data.FileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.attribute.BasicFileAttributes

/** Memindai MediaStore secara streaming (cursor), dikirim per batch agar hemat memori. */
class MediaScanner(private val ctx: Context) {

    suspend fun scan(scanId: Long, onBatch: suspend (List<FileEntity>) -> Unit) =
        withContext(Dispatchers.IO) {
            val filesUri = MediaStore.Files.getContentUri("external")
            val proj = arrayListOf(
                FileColumns._ID, FileColumns.DISPLAY_NAME, FileColumns.SIZE, FileColumns.MIME_TYPE, FileColumns.DATE_ADDED,
                FileColumns.DATE_MODIFIED, FileColumns.MEDIA_TYPE, FileColumns.DATA
            )
            if (Build.VERSION.SDK_INT >= 29) proj.add(FileColumns.RELATIVE_PATH)
            val sel = "${FileColumns.MEDIA_TYPE} != ${FileColumns.MEDIA_TYPE_NONE} OR ${FileColumns.MIME_TYPE} IS NOT NULL"

            val buf = ArrayList<FileEntity>(BATCH)
            ctx.contentResolver.query(filesUri, proj.toTypedArray(), sel, null, "${FileColumns._ID} ASC")?.use { c ->
                val iId = c.getColumnIndexOrThrow(FileColumns._ID)
                val iName = c.getColumnIndexOrThrow(FileColumns.DISPLAY_NAME)
                val iSize = c.getColumnIndexOrThrow(FileColumns.SIZE)
                val iMime = c.getColumnIndexOrThrow(FileColumns.MIME_TYPE)
                val iAdded = c.getColumnIndexOrThrow(FileColumns.DATE_ADDED)
                val iMod = c.getColumnIndexOrThrow(FileColumns.DATE_MODIFIED)
                val iType = c.getColumnIndexOrThrow(FileColumns.MEDIA_TYPE)
                val iData = c.getColumnIndex(FileColumns.DATA)
                val iRel = if (Build.VERSION.SDK_INT >= 29) c.getColumnIndex(FileColumns.RELATIVE_PATH) else -1

                while (c.moveToNext()) {
                    ensureActive()
                    val name = c.getString(iName) ?: continue
                    val id = c.getLong(iId)
                    val mediaType = c.getInt(iType)
                    val mime = c.getString(iMime)
                    val data = if (iData >= 0) c.getString(iData) else null
                    val rel = if (iRel >= 0) c.getString(iRel) else null
                    val location = data?.let { File(it).parent } ?: rel?.trimEnd('/') ?: "Tidak tersedia"
                    if (Protection.isAndroidPrivate(Protection.normalize(location))) continue

                    val ext = name.substringAfterLast('.', "").lowercase()
                    val cat = when (mediaType) {
                        FileColumns.MEDIA_TYPE_IMAGE -> FileCategory.IMAGES
                        FileColumns.MEDIA_TYPE_VIDEO -> FileCategory.VIDEOS
                        FileColumns.MEDIA_TYPE_AUDIO -> FileCategory.AUDIO
                        else -> FileCategory.of(ext, mime)
                    }
                    val base = when (mediaType) {
                        FileColumns.MEDIA_TYPE_IMAGE -> MediaStore.Images.Media.getContentUri("external")
                        FileColumns.MEDIA_TYPE_VIDEO -> MediaStore.Video.Media.getContentUri("external")
                        FileColumns.MEDIA_TYPE_AUDIO -> MediaStore.Audio.Media.getContentUri("external")
                        else -> filesUri
                    }
                    buf.add(
                        FileEntity(
                            uri = ContentUris.withAppendedId(base, id).toString(),
                            name = name,
                            ext = ext,
                            size = c.getLong(iSize),
                            mime = mime,
                            category = cat.name,
                            location = location,
                            source = "MEDIA",
                            sourceKey = "media",
                            relativePath = rel,
                            absolutePath = data,
                            created = Meta.mediaMillis(c.getLong(iAdded)),
                            modified = Meta.mediaMillis(c.getLong(iMod)),
                            accessed = accessedOf(data),
                            scanId = scanId
                        )
                    )
                    if (buf.size >= BATCH) {
                        onBatch(buf.toList())
                        buf.clear()
                    }
                }
            }
            if (buf.isNotEmpty()) onBatch(buf.toList())
        }

    /** Last accessed nyata dari sistem file bila terbaca; selain itu null. */
    private fun accessedOf(path: String?): Long? = try {
        if (path == null) null
        else Files.readAttributes(Paths.get(path), BasicFileAttributes::class.java)
            .lastAccessTime().toMillis().takeIf { it > 0 }
    } catch (e: Throwable) {
        null
    }

    companion object {
        private const val BATCH = 300
    }
}
