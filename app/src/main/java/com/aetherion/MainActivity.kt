package com.aetherion.fileguard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.background
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.aetherion.fileguard.ui.theme.appBackground
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.ui.AppViewModel
import com.aetherion.fileguard.ui.screens.AppsScreen
import com.aetherion.fileguard.ui.screens.FilesScreen
import com.aetherion.fileguard.ui.screens.HomeScreen
import com.aetherion.fileguard.ui.screens.SettingsScreen
import com.aetherion.fileguard.ui.screens.SmartCleanScreen
import com.aetherion.fileguard.ui.theme.Cyan
import com.aetherion.fileguard.ui.theme.FileGuardTheme

private data class Dest(val route: String, val label: String, val icon: ImageVector)

private val DESTS = listOf(
    Dest("home", "Home", Icons.Filled.Home),
    Dest("files", "Files", Icons.Filled.Folder),
    Dest("clean", "Smart Clean", Icons.Filled.CleaningServices),
    Dest("apps", "Apps", Icons.Filled.Apps),
    Dest("settings", "Settings", Icons.Filled.Settings)
)

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FileGuardTheme { Root(vm) } }
    }
}

@Composable
private fun Root(vm: AppViewModel) {
    val nav = rememberNavController()
    val snack = remember { SnackbarHostState() }
    val msg by vm.message.collectAsState()
    val plan by vm.pendingPlan.collectAsState()
    val deleting by vm.deleting.collectAsState()
    val result by vm.resultInfo.collectAsState()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route

    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onAppStart() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.stopMonitoring() }

    LaunchedEffect(msg) {
        msg?.let { snack.showSnackbar(it); vm.message.value = null }
    }

    // Persetujuan sistem untuk penghapusan (Android 11+: createDeleteRequest; 10: RecoverableSecurityException)
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        vm.onConsentResult(it.resultCode == android.app.Activity.RESULT_OK)
    }
    LaunchedEffect(Unit) {
        vm.consentRequests.collect { sender ->
            try {
                consentLauncher.launch(IntentSenderRequest.Builder(sender).build())
            } catch (e: Exception) {
                vm.onConsentResult(false)
            }
        }
    }

    Scaffold(
        modifier = Modifier.background(appBackground()),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                DESTS.forEach { d ->
                    NavigationBarItem(
                        selected = current == d.route,
                        onClick = {
                            nav.navigate(d.route) {
                                popUpTo("home") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(d.icon, contentDescription = d.label) },
                        label = { Text(d.label, fontSize = 11.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.Center) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            NavHost(nav, startDestination = "home") {
                composable("home") {
                    HomeScreen(vm, onOpenClean = {
                        nav.navigate("clean") {
                            popUpTo("home") { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    })
                }
                composable("files") { FilesScreen(vm) }
                composable("clean") { SmartCleanScreen(vm) }
                composable("apps") { AppsScreen(vm) }
                composable("settings") { SettingsScreen(vm) }
            }
            if (deleting) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Cyan)
                }
            }
        }
    }

    plan?.let { p ->
        var permanent by remember(p) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = vm::cancelPlan,
            title = { Text("Konfirmasi penghapusan") },
            text = {
                Column {
                    Text("Total file: ${p.recs.size}")
                    Text("Kapasitas yang akan dibebaskan: ${Format.bytes(p.bytes)}")
                    Text(
                        "File disalin ke Recycle Bin internal (dapat di-Restore), lalu file asli dihapus dengan persetujuan sistem Android. " +
                            "Validasi ulang dijalankan sebelum penghapusan; jika ada file yang berubah, seluruh proses dibatalkan.",
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    if (p.notTrashable > 0) {
                        Text(
                            "${p.notTrashable} file tidak muat di Recycle Bin (ruang tidak cukup) dan akan DILEWATI kecuali Anda memilih hapus permanen di bawah.",
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(checked = permanent, onCheckedChange = { permanent = it })
                            Text("Hapus permanen file yang tidak muat (tidak dapat dipulihkan)")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.confirmDelete(permanent) }) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = vm::cancelPlan) { Text("Batal") } }
        )
    }

    result?.let { r ->
        AlertDialog(
            onDismissRequest = vm::dismissResult,
            title = { Text(r.title) },
            text = { Text(r.body) },
            confirmButton = {
                if (r.needsRescan) TextButton(onClick = vm::rescanFromResult) { Text("Pindai Ulang") }
                else TextButton(onClick = vm::dismissResult) { Text("OK") }
            },
            dismissButton = { if (r.needsRescan) TextButton(onClick = vm::dismissResult) { Text("Tutup") } }
        )
    }
}

