package com.aetherion.fileguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.core.Temp
import androidx.compose.material3.OutlinedTextField
import com.aetherion.fileguard.core.Recommendation
import com.aetherion.fileguard.data.Risk
import com.aetherion.fileguard.data.TrashEntity
import androidx.compose.ui.platform.LocalContext
import com.aetherion.fileguard.ui.AppViewModel
import com.aetherion.fileguard.ui.FileThumb
import com.aetherion.fileguard.ui.openFile
import com.aetherion.fileguard.ui.RiskChip
import com.aetherion.fileguard.ui.SoftCard
import com.aetherion.fileguard.ui.StatTile
import com.aetherion.fileguard.ui.theme.Cyan

@Composable
fun SmartCleanScreen(vm: AppViewModel) {
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Text("Smart Clean", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp))
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Draft") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Recycle Bin") })
        }
        if (tab == 0) DraftTab(vm) else TrashTab(vm)
    }
}

@Composable
private fun DraftTab(vm: AppViewModel) {
    val all by vm.draft.collectAsState()
    val visible by vm.visibleDraft.collectAsState()
    val selected by vm.selected.collectAsState()
    val approved by vm.approved.collectAsState()
    val filter by vm.draftFilter.collectAsState()
    val scan by vm.scanState.collectAsState()
    val kind by vm.draftKind.collectAsState()
    val search by vm.draftSearch.collectAsState()
    val zipCount = all.count { it.file.ext.lowercase() in Temp.ARCHIVE_EXT }
    val txtCount = all.count { it.file.ext.lowercase() in Temp.TEXT_EXT }

    val chosen = all.filter { it.file.uri in selected || it.file.uri in approved }
    val approvedRecs = all.filter { it.file.uri in approved }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("SAFE", "${all.count { it.risk == Risk.SAFE }}", Modifier.weight(1f))
            StatTile("REVIEW", "${all.count { it.risk == Risk.REVIEW }}", Modifier.weight(1f))
            StatTile("PROTECTED", "${all.count { it.risk == Risk.PROTECTED }}", Modifier.weight(1f))
        }
        Text(
            "Dipilih: ${chosen.size} file (${Format.bytes(chosen.sumOf { it.file.size })})  |  Disetujui: ${approvedRecs.size} file (${Format.bytes(approvedRecs.sumOf { it.file.size })})",
            fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = vm::selectAllSafe, Modifier.weight(1f)) { Text("Select All Safe", fontSize = 12.sp) }
            OutlinedButton(onClick = vm::deselectAll, Modifier.weight(1f)) { Text("Deselect All", fontSize = 12.sp) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = vm::approveSelected, Modifier.weight(1f)) { Text("Approve Selected", fontSize = 12.sp) }
            Button(onClick = vm::prepareDelete, Modifier.weight(1f), enabled = approvedRecs.isNotEmpty()) {
                Text("Delete Approved", fontSize = 12.sp)
            }
        }
        OutlinedTextField(
            value = search,
            onValueChange = vm::setDraftSearch,
            singleLine = true,
            label = { Text("Cari nama file di draft") },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        LazyRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = filter == null && kind == null,
                    onClick = { vm.setDraftFilter(null); vm.setDraftKind(null) },
                    label = { Text("Semua") }
                )
            }
            items(Risk.entries) { r ->
                FilterChip(selected = filter == r, onClick = { vm.setDraftFilter(if (filter == r) null else r) }, label = { Text(r.name) })
            }
            item {
                FilterChip(
                    selected = kind == "ZIP",
                    onClick = { vm.setDraftKind(if (kind == "ZIP") null else "ZIP") },
                    label = { Text("ZIP/Arsip ($zipCount)") }
                )
            }
            item {
                FilterChip(
                    selected = kind == "TXT",
                    onClick = { vm.setDraftKind(if (kind == "TXT") null else "TXT") },
                    label = { Text("TXT ($txtCount)") }
                )
            }
        }
        if (visible.isEmpty()) {
            Text(
                if (scan.running) "Pemindaian berjalan..." else "Belum ada rekomendasi. Jalankan pemindaian (Refresh Now) atau ubah filter.",
                fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp)
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            items(visible, key = { it.file.uri }) { r ->
                DraftItem(
                    r,
                    checked = r.file.uri in selected || r.file.uri in approved,
                    status = when {
                        r.file.uri in approved -> "Disetujui"
                        r.file.uri in selected -> "Dipilih"
                        r.risk == Risk.SAFE -> "Direkomendasikan"
                        r.risk == Risk.REVIEW -> "Menunggu keputusan Anda"
                        else -> "Dilindungi - tidak dapat dihapus"
                    },
                    onToggle = { vm.toggleSelect(r) },
                    onKeep = { vm.keepFile(r) },
                    onRemove = { vm.removeFromDraft(r) }
                )
            }
        }
    }
}

@Composable
private fun DraftItem(
    r: Recommendation, checked: Boolean, status: String,
    onToggle: () -> Unit, onKeep: () -> Unit, onRemove: () -> Unit
) {
    val f = r.file
    val ctx = LocalContext.current
    SoftCard {
        Row(verticalAlignment = Alignment.Top) {
            Checkbox(checked = checked, onCheckedChange = { onToggle() }, enabled = r.risk != Risk.PROTECTED)
            FileThumb(f, modifier = Modifier.padding(end = 10.dp), onClick = { openFile(ctx, f) })
            Column(Modifier.weight(1f)) {
                Text(f.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${Format.bytes(f.size)}  |  ${r.categoryLabel}", fontSize = 12.sp, color = Cyan)
                Text(f.location, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Diubah: ${Format.time(f.modified)}", fontSize = 11.sp)
            }
            RiskChip(r.risk)
        }
        Text("Alasan: ${r.reason}", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Text("Status: $status", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { openFile(ctx, f) }) { Text("Preview") }
            r.keeper?.let { k -> TextButton(onClick = { openFile(ctx, k) }) { Text("Buka File Utama") } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (r.risk != Risk.PROTECTED) TextButton(onClick = onKeep) { Text("Keep File") }
            TextButton(onClick = onRemove) { Text("Remove From Draft") }
        }
    }
}

@Composable
private fun TrashTab(vm: AppViewModel) {
    val items by vm.trashItems.collectAsState()
    var confirm by remember { mutableStateOf<TrashEntity?>(null) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (items.isEmpty()) {
            Text("Recycle Bin kosong. File yang dihapus lewat aplikasi ini disimpan di sini sampai Anda memulihkan atau menghapus permanen.", fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp))
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
            items(items, key = { it.id }) { t ->
                SoftCard {
                    Text(t.originalName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(Format.bytes(t.size), fontSize = 12.sp, color = Cyan)
                    Text("Lokasi asli: ${t.originalLocation}", fontSize = 11.sp)
                    Text("Diubah (asli): ${Format.time(t.modified)}", fontSize = 11.sp)
                    Text("Dibuat/ditambahkan (asli): ${Format.time(t.created)}", fontSize = 11.sp)
                    Text("Dihapus: ${Format.time(t.deletedAt)}", fontSize = 11.sp)
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.restore(t) }) { Text("Restore") }
                        OutlinedButton(onClick = { confirm = t }) { Text("Permanent Delete") }
                    }
                }
            }
        }
    }
    confirm?.let { t ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Hapus permanen?") },
            text = { Text("${t.originalName} (${Format.bytes(t.size)}) akan dihapus selamanya dan tidak dapat dipulihkan.") },
            confirmButton = { TextButton(onClick = { vm.permanentDelete(t); confirm = null }) { Text("Hapus Permanen") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Batal") } }
        )
    }
}
