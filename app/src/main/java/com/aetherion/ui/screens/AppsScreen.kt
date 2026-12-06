package com.aetherion.fileguard.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aetherion.fileguard.apps.AppRow
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.ui.AppViewModel
import com.aetherion.fileguard.ui.SoftCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MB = 1024L * 1024L

fun openAppSettings(ctx: Context, pkg: String) {
    ctx.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

@Composable
fun AppIcon(pkg: String, size: Dp = 40.dp) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    val b = bmp
    if (b != null) Image(b, contentDescription = null, modifier = Modifier.size(size))
    else Box(Modifier.size(size).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)))
}

/** Warna aksen kartu berdasarkan besar cache: merah >=100MB, kuning >=20MB, cyan >=1MB, selain itu netral. */
private fun cacheAccent(bytes: Long?, dark: Boolean): Color? = when {
    bytes == null -> null
    bytes >= 100 * MB -> if (dark) Color(0xFFFF8A8A) else Color(0xFFD64545)
    bytes >= 20 * MB -> if (dark) Color(0xFFFFC04D) else Color(0xFFE08A00)
    bytes >= 1 * MB -> if (dark) Color(0xFF4DD8F0) else Color(0xFF00A6C8)
    else -> null
}

@Composable
fun AppsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    val apps by vm.apps.collectAsState()
    val loading by vm.appsLoading.collectAsState()
    val own by vm.ownCache.collectAsState()
    val usage by vm.usageAccess.collectAsState()
    var search by remember { mutableStateOf("") }
    var queue by remember { mutableStateOf(emptyList<AppRow>()) }

    LaunchedEffect(Unit) { vm.loadApps() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.loadApps() }

    val q = search.trim()
    // Bila ukuran terbaca, aplikasi dengan cache 0 tidak ditampilkan (otomatis hilang setelah dibersihkan).
    val base = if (usage) apps.filter { it.cacheBytes != 0L } else apps
    val hiddenZero = apps.size - base.size
    val shown = if (q.isEmpty()) base else base.filter {
        it.label.contains(q, ignoreCase = true) || it.pkg.contains(q, ignoreCase = true)
    }
    val totalCache = apps.sumOf { it.cacheBytes ?: 0L }

    // Android tidak mengizinkan aplikasi biasa menghapus cache app lain: buka App Info langsung.
    fun openManage(a: AppRow) {
        Toast.makeText(
            ctx,
            "Pilih Penyimpanan > Hapus cache. Jangan pilih Hapus data.",
            Toast.LENGTH_LONG
        ).show()
        openAppSettings(ctx, a.pkg)
    }

    fun openNextInQueue() {
        val next = queue.firstOrNull() ?: return
        queue = queue.drop(1)
        openManage(next)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
        SoftCard(Modifier.padding(top = 8.dp), accent = MaterialTheme.colorScheme.primary, padding = 10.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Cache FileGuard: ${Format.bytes(own)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Hanya cache aplikasi ini. Database, pengaturan, dan Recycle Bin aman.", fontSize = 10.sp)
                }
                Button(
                    onClick = vm::clearOwnCache,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) { Text("Clear Own Cache", fontSize = 11.sp) }
            }
        }

        if (!usage) {
            SoftCard(Modifier.padding(top = 6.dp), accent = if (dark) Color(0xFFFFC04D) else Color(0xFFE08A00), padding = 10.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Akses Penggunaan belum aktif, jadi ukuran App/Data/Cache tidak terbaca. Ketuk Izinkan, pilih Aetherion FileGuard Pro, lalu aktifkan.",
                        fontSize = 11.sp, modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) { Text("Izinkan", fontSize = 11.sp) }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                singleLine = true,
                placeholder = { Text("Cari aplikasi", fontSize = 13.sp) },
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val targets = apps.filter { (it.cacheBytes ?: 0L) >= MB }.sortedByDescending { it.cacheBytes ?: 0L }
                    if (!usage) {
                        Toast.makeText(ctx, "Aktifkan Akses Penggunaan dulu agar ukuran cache terbaca.", Toast.LENGTH_LONG).show()
                    } else if (targets.isEmpty()) {
                        Toast.makeText(ctx, "Tidak ada aplikasi dengan cache di atas 1 MB.", Toast.LENGTH_LONG).show()
                    } else {
                        queue = targets
                        openNextInQueue()
                    }
                },
                modifier = Modifier.padding(start = 8.dp).height(52.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) { Text("Bersihkan\nBerurutan", fontSize = 11.sp, lineHeight = 13.sp) }
        }

        if (queue.isNotEmpty()) {
            val nxt = queue.first()
            SoftCard(Modifier.padding(top = 6.dp), accent = MaterialTheme.colorScheme.primary, padding = 10.dp) {
                Text(
                    "Antrean: sisa ${queue.size} app. Berikutnya: ${nxt.label} (cache ${nxt.cacheBytes?.let { Format.bytes(it) } ?: "-"})",
                    fontSize = 12.sp, fontWeight = FontWeight.Medium
                )
                Row {
                    Button(
                        onClick = { openNextInQueue() },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) { Text("Buka ${nxt.label}".take(24), fontSize = 11.sp, maxLines = 1) }
                    TextButton(onClick = { queue = queue.drop(1) }, modifier = Modifier.height(32.dp)) { Text("Lewati", fontSize = 11.sp) }
                    TextButton(onClick = { queue = emptyList() }, modifier = Modifier.height(32.dp)) { Text("Stop", fontSize = 11.sp) }
                }
            }
        }

        Text(
            "${shown.size} aplikasi  |  Total cache: ${Format.bytes(totalCache)}" + if (hiddenZero > 0) "  |  $hiddenZero disembunyikan (cache 0)" else "",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )

        if (loading && apps.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(shown, key = { it.pkg }) { a ->
                val accent = cacheAccent(a.cacheBytes, dark)
                val na = "\u2014"
                SoftCard(accent = accent, padding = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(a.pkg, 38.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(a.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(a.pkg, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = { openManage(a) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) { Text("Manage Cache", fontSize = 11.sp) }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("App: ${a.appBytes?.let { Format.bytes(it) } ?: na}", fontSize = 11.sp)
                        Text("Data: ${a.dataBytes?.let { Format.bytes(it) } ?: na}", fontSize = 11.sp)
                        Text(
                            "Cache: ${a.cacheBytes?.let { Format.bytes(it) } ?: na}",
                            fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            color = accent ?: MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
