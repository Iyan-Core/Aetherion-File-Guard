package com.aetherion.fileguard.data

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

private const val ROW =
    "SELECT f.*, d.copies AS copies, d.isKeeper AS isKeeper, d.groupKey AS groupKey " +
        "FROM files f LEFT JOIN duplicates d ON f.uri = d.uri"

@Dao
interface FileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<FileEntity>)

    @Query("DELETE FROM files WHERE sourceKey = :key AND scanId < :scanId")
    suspend fun deleteStale(key: String, scanId: Long)

    @Query("DELETE FROM files WHERE source = 'SAF' AND sourceKey NOT IN (:keys)")
    suspend fun deleteSafNotIn(keys: List<String>)

    @Query("DELETE FROM files WHERE sourceKey = :key")
    suspend fun deleteBySourceKey(key: String)

    @Query("DELETE FROM files WHERE uri IN (:uris)")
    suspend fun deleteByUris(uris: List<String>)

    @Query("SELECT COUNT(*) FROM files")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM files")
    fun observeCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(size),0) FROM files")
    suspend fun totalBytes(): Long

    @Query("SELECT * FROM files WHERE uri = :uri")
    suspend fun get(uri: String): FileEntity?

    // ---- statistik ----
    @Query("SELECT category, COALESCE(SUM(size),0) AS bytes, COUNT(*) AS cnt FROM files GROUP BY category")
    fun categorySizes(): Flow<List<CatSize>>

    @Query("SELECT COALESCE(SUM(size),0) FROM files WHERE location LIKE '%download%'")
    fun downloadsBytes(): Flow<Long>

    @Query(
        "SELECT COUNT(*) AS count, COALESCE(SUM(f.size),0) AS bytes FROM files f " +
            "JOIN duplicates d ON f.uri = d.uri WHERE d.isKeeper = 0"
    )
    fun dupStats(): Flow<DupStat>

    // ---- aktivitas terbaru & kategori (untuk Home dan Explorer) ----
    @Query("SELECT * FROM files ORDER BY COALESCE(modified, created, 0) DESC LIMIT :n")
    fun recent(n: Int): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE category = :cat ORDER BY COALESCE(modified, 0) DESC LIMIT :n")
    fun byCategory(cat: String, n: Int): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE location LIKE '%download%' ORDER BY COALESCE(modified, 0) DESC LIMIT :n")
    fun inDownloads(n: Int): Flow<List<FileEntity>>

    // ---- duplikat ----
    @Query("SELECT size FROM files WHERE size > 0 GROUP BY size HAVING COUNT(*) > 1")
    suspend fun sizesWithDuplicates(): List<Long>

    @Query("SELECT * FROM files WHERE size = :size")
    suspend fun bySize(size: Long): List<FileEntity>

    @Query("SELECT f.* FROM files f JOIN duplicates d ON f.uri = d.uri WHERE d.isKeeper = 1")
    suspend fun keeperFiles(): List<FileEntity>

    // ---- kandidat Smart Clean (tidak memuat seluruh file) ----
    @Query(
        "SELECT * FROM files WHERE size = 0 OR size >= :large OR LOWER(ext) IN (:tempExt) " +
            "OR LOWER(ext) IN (:kindExt) " +
            "OR name LIKE '%~' OR (location LIKE '%download%' AND modified < :oldBefore) " +
            "OR uri IN (SELECT uri FROM duplicates)"
    )
    suspend fun candidates(large: Long, tempExt: List<String>, oldBefore: Long, kindExt: List<String>): List<FileEntity>

    // ---- paging (lazy loading) ----
    @Query(
        "$ROW WHERE (:cat IS NULL OR f.category = :cat) AND f.name LIKE '%' || :q || '%' " +
            "ORDER BY f.modified DESC"
    )
    fun pagedAll(cat: String?, q: String): PagingSource<Int, FileRow>

    @Query("$ROW WHERE f.location LIKE '%download%' AND f.name LIKE '%' || :q || '%' ORDER BY f.modified DESC")
    fun pagedDownloads(q: String): PagingSource<Int, FileRow>

    @Query("$ROW WHERE f.modified >= :since AND f.name LIKE '%' || :q || '%' ORDER BY f.modified DESC")
    fun pagedRecent(since: Long, q: String): PagingSource<Int, FileRow>

    @Query("$ROW WHERE f.size >= :min AND f.name LIKE '%' || :q || '%' ORDER BY f.size DESC")
    fun pagedLarge(min: Long, q: String): PagingSource<Int, FileRow>

    @Query(
        "$ROW WHERE d.uri IS NOT NULL AND f.name LIKE '%' || :q || '%' " +
            "ORDER BY d.groupKey, d.isKeeper DESC"
    )
    fun pagedDuplicates(q: String): PagingSource<Int, FileRow>

    @Query("$ROW WHERE f.size = 0 AND f.name LIKE '%' || :q || '%' ORDER BY f.name COLLATE NOCASE")
    fun pagedEmpty(q: String): PagingSource<Int, FileRow>

    @Query(
        "$ROW WHERE (LOWER(f.ext) IN (:exts) OR f.name LIKE '%~') AND f.name LIKE '%' || :q || '%' " +
            "ORDER BY f.modified DESC"
    )
    fun pagedTemp(exts: List<String>, q: String): PagingSource<Int, FileRow>
}

@Dao
interface HashDao {
    @Query("SELECT * FROM hashes WHERE uri = :uri")
    suspend fun get(uri: String): HashEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(h: HashEntity)

    @Query("DELETE FROM hashes WHERE uri NOT IN (SELECT uri FROM files)")
    suspend fun pruneOrphans()
}

@Dao
abstract class DuplicateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(list: List<DuplicateEntity>)

    @Query("DELETE FROM duplicates")
    abstract suspend fun clear()

    @Transaction
    open suspend fun replaceAll(list: List<DuplicateEntity>) {
        clear()
        insertAll(list)
    }

    @Query("SELECT * FROM duplicates")
    abstract suspend fun all(): List<DuplicateEntity>

    @Query("SELECT COUNT(*) FROM duplicates")
    abstract fun observeCount(): Flow<Int>

    @Query("DELETE FROM duplicates WHERE uri IN (:uris)")
    abstract suspend fun deleteByUris(uris: List<String>)
}

@Dao
interface TrashDao {
    @Insert
    suspend fun insert(t: TrashEntity): Long

    @Query("SELECT * FROM trash ORDER BY deletedAt DESC")
    fun observeAll(): Flow<List<TrashEntity>>

    @Query("DELETE FROM trash WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM trash WHERE id = :id")
    suspend fun get(id: Long): TrashEntity?
}

@Dao
interface HistoryDao {
    @Insert
    suspend fun insert(h: ScanHistoryEntity): Long

    @Query("UPDATE scan_history SET finishedAt = :finished, status = :status, filesScanned = :n, totalBytes = :bytes WHERE id = :id")
    suspend fun finish(id: Long, finished: Long, status: String, n: Int, bytes: Long)

    @Query("SELECT * FROM scan_history ORDER BY startedAt DESC LIMIT 30")
    fun observe(): Flow<List<ScanHistoryEntity>>
}
