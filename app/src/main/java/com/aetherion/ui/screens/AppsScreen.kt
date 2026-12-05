package com.aetherion.fileguard.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aetherion.fileguard.apps.AppRow
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.ui.AppViewModel
import com.aetherion.fileguard.ui.SectionTitle
import com.aetherion.fileguard.ui.SoftCard
import com.aetherion.fileguard.ui.theme.Cyan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun openAppSettings(ctx: Context, pkg: String) {
    ctx.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

@Composable
fun AppIcon(pkg: String) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    val b = bmp
    if (b != null) Image(b, contentDescription = null, modifier = Modifier.size(40.dp))
    else Box(Modifier.size(40.dp).background(Color(0xFFE3EAF0), RoundedCornerShape(10.dp)))
}

@Composable
fun AppsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val apps by vm.apps.collectAsState()
    val loading by vm.appsLoading.collectAsState()
    val own by vm.ownCache.collectAsState()
    val usage by vm.usageAccess.collectAsState()
    var manage by remember { mutableStateOf<AppRow?>(null) }

    LaunchedEffect(Unit) { vm.loadApps() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.loadApps() }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text("Apps", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        SoftCard {
            SectionTitle("Cache Aetherion FileGuard")
            Text("Ukuran cache: ${Format.bytes(own)}", fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
            Text(
                "Hanya membersihkan cache aplikasi ini. Database, pengaturan, dan Recycle Bin tidak disentuh.",
                fontSize = 11.sp
            )
            Button(onClick = vm::clearOwnCache, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Clear Own Cache") }
        }
        if (!usage) {
            SoftCard(Modifier.padding(top = 10.dp)) {
                Text("Ukuran app/data/cache aplikasi lain membutuhkan Akses Penggunaan (diberikan manual oleh Anda di Pengaturan sistem). Tanpa itu ditampilkan \"Tidak tersedia\".", fontSize = 12.sp)
                OutlinedButton(
                    onClick = { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                    Modifier.fillMaxWidth().padding(top = 8.dp)
                ) { Text("Buka Pengaturan Akses Penggunaan") }
            }
        }
        if (loading && apps.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Cyan) }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
            items(apps, key = { it.pkg }) { a ->
                SoftCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(a.pkg)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(a.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(a.pkg, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    val na = "Tidak tersedia"
                    Text(
                        "App: ${a.appBytes?.let { Format.bytes(it) } ?: na}  |  Data: ${a.dataBytes?.let { Format.bytes(it) } ?: na}  |  Cache: ${a.cacheBytes?.let { Format.bytes(it) } ?: na}",
                        fontSize = 11.sp, modifier = Modifier.padding(vertical = 6.dp)
                    )
                    OutlinedButton(onClick = { manage = a }) { Text("Manage Cache") }
                }
            }
        }
    }

    manage?.let { a ->
        AlertDialog(
            onDismissRequest = { manage = null },
            title = { Text("Bersihkan cache ${a.label}") },
            text = {
                Text(
                    "Android tidak mengizinkan aplikasi biasa menghapus cache aplikasi lain secara diam-diam.\n\n" +
                        "1. Tekan \"Open App Settings\".\n" +
                        "2. Pilih Penyimpanan (Storage).\n" +
                        "3. Pilih \"Hapus cache\" (Clear cache).\n\n" +
                        "Jangan pilih \"Hapus data\" (Clear data): itu menghapus login dan data aplikasi."
                )
            },
            confirmButton = { TextButton(onClick = { openAppSettings(ctx, a.pkg); manage = null }) { Text("Open App Settings") } },
            dismissButton = { TextButton(onClick = { manage = null }) { Text("Tutup") } }
        )
    }
}
