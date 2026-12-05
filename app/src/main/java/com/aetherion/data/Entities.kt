package com.aetherion.fileguard.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Satu file hasil pemindaian. Semua metadata berasal dari MediaStore / SAF; null = tidak tersedia. */
@Entity(
    tableName = "files",
    indices = [Index("category"), Index("size"), Index("modified"), Index("sourceKey", "scanId")]
)
data class FileEntity(
    @PrimaryKey val uri: String,
    val name: String,
    val ext: String,
    val size: Long,
    val mime: String?,
    val category: String,
    val location: String,
    /** "MEDIA" atau "SAF" */
    val source: String,
    val sourceKey: String,
    val relativePath: String? = null,
    val absolutePath: String? = null,
    val parentUri: String? = null,
    val created: Long? = null,
    val modified: Long? = null,
    val accessed: Long? = null,
    val scanId: Long = 0
)

@Entity(tableName = "hashes")
data class HashEntity(
    @PrimaryKey val uri: String,
    val size: Long,
    val modified: Long?,
    val sha256: String
)

@Entity(tableName = "duplicates", indices = [Index("groupKey")])
data class DuplicateEntity(
    @PrimaryKey val uri: String,
    val groupKey: String,
    val isKeeper: Boolean,
    val copies: Int
)

@Entity(tableName = "trash")
data class TrashEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trashFile: String,
    val originalName: String,
    val originalLocation: String,
    val source: String,
    val relativePath: String?,
    val absolutePath: String?,
    val parentUri: String?,
    val category: String,
    val mime: String?,
    val size: Long,
    val modified: Long?,
    val created: Long?,
    val deletedAt: Long
)

@Entity(tableName = "scan_history")
data class ScanHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val finishedAt: Long?,
    val status: String,
    val filesScanned: Int,
    val totalBytes: Long
)

data class FileRow(
    @Embedded val file: FileEntity,
    val copies: Int?,
    val isKeeper: Boolean?,
    val groupKey: String?
)

data class CatSize(val category: String, val bytes: Long, val cnt: Int)

data class DupStat(val count: Int, val bytes: Long)
