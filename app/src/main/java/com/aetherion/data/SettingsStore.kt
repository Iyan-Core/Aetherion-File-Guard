package com.aetherion.fileguard.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aetherion.fileguard.core.ProtectionConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore(name = "fileguard_settings")

data class Settings(
    val trees: Set<String> = emptySet(),
    val protectedFolders: Set<String> = emptySet(),
    val protectedExtensions: Set<String> = emptySet(),
    val protectedFiles: Set<String> = emptySet(),
    val largeMb: Int = 100,
    val oldDays: Int = 90
) {
    fun protection() = ProtectionConfig(
        folders = protectedFolders,
        extensions = protectedExtensions.map { it.lowercase() }.toSet(),
        files = protectedFiles
    )
}

class SettingsStore(private val ctx: Context) {
    private object K {
        val trees = stringSetPreferencesKey("trees")
        val folders = stringSetPreferencesKey("protected_folders")
        val exts = stringSetPreferencesKey("protected_exts")
        val files = stringSetPreferencesKey("protected_files")
        val largeMb = intPreferencesKey("large_mb")
        val oldDays = intPreferencesKey("old_days")
    }

    val flow: Flow<Settings> = ctx.store.data.map { p ->
        Settings(
            trees = p[K.trees] ?: emptySet(),
            protectedFolders = p[K.folders] ?: emptySet(),
            protectedExtensions = p[K.exts] ?: emptySet(),
            protectedFiles = p[K.files] ?: emptySet(),
            largeMb = p[K.largeMb] ?: 100,
            oldDays = p[K.oldDays] ?: 90
        )
    }

    suspend fun current(): Settings = flow.first()

    private suspend fun edit(key: Preferences.Key<Set<String>>, f: (Set<String>) -> Set<String>) {
        ctx.store.edit { it[key] = f(it[key] ?: emptySet()) }
    }

    suspend fun addTree(v: String) = edit(K.trees) { it + v }
    suspend fun removeTree(v: String) = edit(K.trees) { it - v }
    suspend fun addFolder(v: String) = edit(K.folders) { it + v }
    suspend fun removeFolder(v: String) = edit(K.folders) { it - v }
    suspend fun addExt(v: String) = edit(K.exts) { it + v }
    suspend fun removeExt(v: String) = edit(K.exts) { it - v }
    suspend fun addFile(v: String) = edit(K.files) { it + v }
    suspend fun removeFile(v: String) = edit(K.files) { it - v }
    suspend fun setLargeMb(v: Int) { ctx.store.edit { it[K.largeMb] = v } }
    suspend fun setOldDays(v: Int) { ctx.store.edit { it[K.oldDays] = v } }
}
