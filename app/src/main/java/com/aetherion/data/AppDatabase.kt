package com.aetherion.fileguard.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        FileEntity::class, HashEntity::class, DuplicateEntity::class,
        TrashEntity::class, ScanHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun files(): FileDao
    abstract fun hashes(): HashDao
    abstract fun duplicates(): DuplicateDao
    abstract fun trash(): TrashDao
    abstract fun history(): HistoryDao
}
