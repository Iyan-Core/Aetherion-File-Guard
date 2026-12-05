package com.aetherion.fileguard

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.aetherion.fileguard.apps.CacheManager
import com.aetherion.fileguard.data.AppDatabase
import com.aetherion.fileguard.data.SettingsStore
import com.aetherion.fileguard.delete.SafeDeleteEngine
import com.aetherion.fileguard.scan.DuplicateDetector
import com.aetherion.fileguard.scan.ScanManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(ctx: Context) {
    val db: AppDatabase = Room.databaseBuilder(ctx, AppDatabase::class.java, "fileguard.db").build()
    val settings = SettingsStore(ctx)
    val detector = DuplicateDetector(ctx, db)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val scan = ScanManager(ctx, db, settings, detector, scope)
    val deleter = SafeDeleteEngine(ctx, db, detector)
    val cache = CacheManager(ctx)
}

class FileGuardApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
