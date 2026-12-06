package com.aetherion.fileguard.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.core.Meta
import com.aetherion.fileguard.core.Perms
import com.aetherion.fileguard.core.Protection
import com.aetherion.fileguard.ui.AppViewModel
import com.aetherion.fileguard.ui.SectionTitle
import com.aetherion.fileguard.ui.SoftCard

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val s by vm.settings.collectAsState()
    val history by vm.history.collectAsState()
    var extInput by remember { mutableStateOf("") }

    val scanPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.addScanTree(uri)
    }
    val protectPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.addProtectedFolder(uri)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Bold)

        SoftCard {
            SectionTitle("Folder yang dipindai (SAF)")
            Text(
                "Dokumen, APK, dan arsip hanya dapat dipindai pada folder yang Anda pilih. Catatan: Android 11+ tidak mengizinkan memilih folder Download utama atau Android/data; pilih subfolder atau folder lain.",
                fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp)
            )
            if (s.trees.isEmpty()) Text("Belum ada folder dipilih.", fontSize = 12.sp)
            s.trees.forEach { t ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val label = runCatching {
                        Meta.docIdToLocation(android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(t)))
                    }.getOrDefault(t)
                    Text(label, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.removeScanTree(t) }) { Text("Hapus") }
                }
            }
            Button(onClick = { scanPicker.launch(null) }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Tambah Folder untuk Dipindai") }
        }

        SoftCard {
            SectionTitle("Folder terlindungi")
            Text("File di folder ini tidak akan pernah masuk antrean penghapusan.", fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
            s.protectedFolders.forEach { f ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(f, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.removeProtectedFolder(f) }) { Text("Hapus") }
                }
            }
            OutlinedButton(onClick = { protectPicker.launch(null) }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Tambah Folder Terlindungi") }
        }

        SoftCard {
            SectionTitle("Ekstensi terlindungi")
            Text(
                "Selalu dilindungi (sistem): ${Protection.SYSTEM_EXTENSIONS.sorted().joinToString(", ")}",
                fontSize = 11.sp, modifier = Modifier.padding(vertical = 6.dp)
            )
            s.protectedExtensions.sorted().forEach { e ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(".$e", fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.removeProtectedExt(e) }) { Text("Hapus") }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = extInput, onValueChange = { extInput = it }, singleLine = true,
                    label = { Text("Ekstensi, mis. pdf") }, modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { vm.addProtectedExt(extInput); extInput = "" }) { Text("Tambah") }
            }
        }

        SoftCard {
            SectionTitle("File terlindungi (${s.protectedFiles.size})")
            Text("Ditandai lewat \"Keep File\" atau menu file.", fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
            s.protectedFiles.take(30).forEach { u ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(Uri.decode(u).substringAfterLast('/'), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.removeProtectedFile(u) }) { Text("Lepas") }
                }
            }
        }

        SoftCard {
            SectionTitle("Ambang rekomendasi REVIEW")
            Text("File besar mulai dari:", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(50, 100, 250, 500, 1000)) { mb ->
                    FilterChip(selected = s.largeMb == mb, onClick = { vm.setLargeMb(mb) }, label = { Text("$mb MB") })
                }
            }
            Text("Unduhan dianggap lama setelah:", fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(30, 90, 180, 365)) { d ->
                    FilterChip(selected = s.oldDays == d, onClick = { vm.setOldDays(d) }, label = { Text("$d hari") })
                }
            }
            Text("Ambang hanya menghasilkan REVIEW (menunggu keputusan Anda), tidak pernah menghapus otomatis.", fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }

        SoftCard {
            SectionTitle("Izin & alasannya")
            Button(onClick = { Perms.openAllFilesSettings(ctx) }, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("Akses Semua File (ZIP, TXT, dokumen)")
            }
            Perms.explanations.forEach { (t, d) ->
                Text(t, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                Text(d, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                Modifier.fillMaxWidth().padding(top = 10.dp)
            ) { Text("Buka Pengaturan Aplikasi") }
        }

        SoftCard {
            SectionTitle("Riwayat pemindaian")
            if (history.isEmpty()) Text("Belum ada.", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            history.take(10).forEach { h ->
                Column(Modifier.padding(top = 8.dp)) {
                    Text("${Format.time(h.startedAt)}  -  ${h.status}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "${h.filesScanned} file diproses | selesai: ${Format.time(h.finishedAt)} | total terindeks: ${Format.bytes(h.totalBytes)}",
                        fontSize = 11.sp
                    )
                }
            }
        }

        SoftCard {
            SectionTitle("Tentang")
            Text("Aetherion FileGuard Pro 1.0.0\nDeveloper: Iyan-Core\nSemua pemindaian berjalan lokal. Tidak ada penghapusan otomatis di latar belakang.", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
