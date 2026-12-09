package com.aetherion.fileguard.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.core.Perms
import com.aetherion.fileguard.data.Risk
import com.aetherion.fileguard.ui.AppViewModel
import com.aetherion.fileguard.ui.FileThumb
import com.aetherion.fileguard.ui.openFile
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextOverflow
import com.aetherion.fileguard.ui.LabeledLine
import com.aetherion.fileguard.ui.LegendRow
import com.aetherion.fileguard.ui.SectionTitle
import com.aetherion.fileguard.ui.SoftCard
import com.aetherion.fileguard.ui.StackedBar
import com.aetherion.fileguard.ui.StatTile
import com.aetherion.fileguard.ui.theme.Cyan
import com.aetherion.fileguard.ui.theme.Titanium

private val ColImages = Color(0xFF00B8D9)
private val ColVideos = Color(0xFF5C7CFA)
private val ColAudio = Color(0xFF38D9A9)
private val ColDocs = Color(0xFFFFB84D)
private val ColOther = Color(0xFF9AA5B1)

@Composable
fun HomeScreen(vm: AppViewModel, onOpenClean: () -> Unit) {
    val ctx = LocalContext.current
    val st by vm.storage.collectAsState()
    val scan by vm.scanState.collectAsState()
    val history by vm.history.collectAsState()
    val recent by vm.recentFiles.collectAsState()
    var hasPerm by remember { mutableStateOf(Perms.hasAll(ctx)) }
    var allFiles by remember { mutableStateOf(Perms.hasAllFiles()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasPerm = Perms.hasAll(ctx)
        val now = Perms.hasAllFiles()
        if (now && !allFiles) vm.refreshNow()
        allFiles = now
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPerm = Perms.hasAll(ctx)
        vm.onPermissionResult()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text("Aetherion FileGuard Pro", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Iyan-Core  |  v1.0.0", fontSize = 12.sp, color = Titanium)
        }

        if (!hasPerm) {
            SoftCard {
                SectionTitle("Izin akses media")
                Text(
                    "Agar dapat memindai penyimpanan, aplikasi membutuhkan izin berikut. Semua analisis berjalan lokal di perangkat.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Perms.explanations.forEach { (t, d) ->
                    Text(t, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    Text(d, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = { launcher.launch(Perms.required()) }, Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text("Berikan Izin Media")
                }
            }
        }

        if (hasPerm && !allFiles) {
            SoftCard {
                SectionTitle("File ZIP, TXT, dan dokumen belum terbaca")
                Text(
                    "Android menyembunyikan file non-media milik aplikasi lain. Aktifkan Akses Semua File agar ZIP/RAR, TXT, dokumen, dan APK ikut terdaftar. " +
                        "Izin ini hanya dipakai untuk membaca daftar file dan menghapus file yang Anda setujui. Alternatif: pilih folder di Settings.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Button(onClick = { Perms.openAllFilesSettings(ctx) }, Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Text("Aktifkan Akses Semua File")
                }
            }
        }

        SoftCard {
            SectionTitle("Penyimpanan")
            val usedFrac = if (st.total > 0) st.used.toFloat() / st.total else 0f
            Text(
                "${Format.bytes(st.used)} terpakai dari ${Format.bytes(st.total)}",
                fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
            )
            LinearProgressIndicator(
                progress = { usedFrac }, modifier = Modifier.fillMaxWidth(), color = Cyan,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Total", Format.bytes(st.total), Modifier.weight(1f))
                StatTile("Terpakai", Format.bytes(st.used), Modifier.weight(1f))
                StatTile("Tersedia", Format.bytes(st.free), Modifier.weight(1f))
            }
        }

        SoftCard {
            SectionTitle("Rincian terukur (${st.files} file terindeks)")
            val t = st.total.coerceAtLeast(1).toFloat()
            StackedBar(
                listOf(
                    st.images / t to ColImages, st.videos / t to ColVideos, st.audio / t to ColAudio,
                    st.documents / t to ColDocs, st.other / t to ColOther
                ),
                Modifier.padding(vertical = 10.dp)
            )
            LegendRow(ColImages, "Gambar", st.images)
            LegendRow(ColVideos, "Video", st.videos)
            LegendRow(ColAudio, "Audio", st.audio)
            LegendRow(ColDocs, "Dokumen", st.documents)
            LegendRow(ColOther, "APK / Arsip / Lainnya", st.other)
            LegendRow(Titanium, "Unduhan (lokasi Download)", st.downloads)
        }

        SoftCard {
            SectionTitle("Rekomendasi pembersihan")
            val toDup = { vm.presetDraft(null, "DUP"); onOpenClean() }
            val toSafe = { vm.presetDraft(Risk.SAFE, null); onOpenClean() }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Salinan ekstra (duplikat)", "${st.dupCount} file", Modifier.weight(1f), onClick = toDup)
                StatTile("Ruang terbuang", Format.bytes(st.dupBytes), Modifier.weight(1f), onClick = toDup)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Estimasi pembersihan aman", Format.bytes(st.safeBytes), Modifier.weight(1f), onClick = toSafe)
                StatTile("Item SAFE", "${st.safeCount}", Modifier.weight(1f), onClick = toSafe)
            }
            Text(
                "Ketuk kotak di atas untuk melihat daftarnya di Smart Clean.",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
            Button(onClick = { vm.presetDraft(null, null); onOpenClean() }, Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Buka Smart Clean") }
        }

        SoftCard {
            SectionTitle("Aktivitas file terbaru")
            if (recent.isEmpty()) {
                Text(
                    "Belum ada file terindeks. Jalankan pemindaian atau buka tab Files > Jelajah > File Baru.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            recent.forEach { f ->
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).clickable { openFile(ctx, f) },
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    FileThumb(f, size = 40.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(f.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            Format.bytes(f.size) + "  |  " + (f.modified?.let { Format.time(it) } ?: "-"),
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                        )
                    }
                }
            }
        }

        SoftCard {
            SectionTitle("Pemindaian")
            if (scan.running) {
                Text("${scan.phase} - ${scan.scanned} file", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Cyan)
                OutlinedButton(onClick = vm::cancelScan, Modifier.fillMaxWidth()) { Text("Hentikan Pemindaian") }
            } else {
                val last = history.firstOrNull()
                LabeledLine(
                    "Pemindaian terakhir",
                    last?.finishedAt?.let { Format.time(it) } ?: "Belum pernah"
                )
                Button(onClick = vm::refreshNow, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Refresh Now") }
                Text(
                    "Perubahan file media dipantau otomatis saat aplikasi terbuka. Refresh Now juga memindai folder SAF pilihan Anda.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}
