package com.aetherion.fileguard.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.core.Recommendation
import com.aetherion.fileguard.core.Temp
import com.aetherion.fileguard.data.Risk
import com.aetherion.fileguard.data.TrashEntity
import com.aetherion.fileguard.ui.AppViewModel
import com.aetherion.fileguard.ui.FileThumb
import com.aetherion.fileguard.ui.RiskChip
import com.aetherion.fileguard.ui.SoftCard
import com.aetherion.fileguard.ui.openFile
import com.aetherion.fileguard.ui.riskColor

@Composable
fun SmartCleanScreen(vm: AppViewModel) {
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Smart Clean Draft") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Recycle Bin") })
        }
        if (tab == 0) DraftTab(vm) else TrashTab(vm)
    }
}

@Composable
private fun RiskFilterChip(risk: Risk, count: Int, selected: Boolean, onClick: () -> Unit) {
    val c = riskColor(risk)
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text("${risk.name} ($count)", fontSize = 12.sp) },
        colors = FilterChipDefaults.filterChipColors(
            labelColor = c,
            selectedContainerColor = c.copy(alpha = 0.28f),
            selectedLabelColor = c
        )
    )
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
    var menu by remember { mutableStateOf(false) }

    val zipCount = all.count { it.file.ext.lowercase() in Temp.ARCHIVE_EXT }
    val dupCount = all.count { it.dup }
    val txtCount = all.count { it.file.ext.lowercase() in Temp.TEXT_EXT }
    val chosen = all.filter { it.file.uri in selected || it.file.uri in approved }
    val approvedRecs = all.filter { it.file.uri in approved }

    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
        // Baris ringkas: menu aksi (kiri) + pencarian
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Filled.Menu, contentDescription = "Menu aksi", tint = MaterialTheme.colorScheme.primary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Select All Safe") },
                        onClick = { menu = false; vm.selectAllSafe() }
                    )
                    DropdownMenuItem(
                        text = { Text("Pilih Duplikat Aman ($dupCount)") },
                        onClick = { menu = false; vm.selectSafeDuplicates() }
                    )
                    DropdownMenuItem(
                        text = { Text("Deselect All") },
                        onClick = { menu = false; vm.deselectAll() }
                    )
                    DropdownMenuItem(
                        text = { Text("Approve Selected (${selected.size})") },
                        onClick = { menu = false; vm.approveSelected() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete Approved (${approvedRecs.size})") },
                        enabled = approvedRecs.isNotEmpty(),
                        onClick = { menu = false; vm.prepareDelete() }
                    )
                }
            }
            OutlinedTextField(
                value = search,
                onValueChange = vm::setDraftSearch,
                singleLine = true,
                placeholder = { Text("Cari nama file di draft", fontSize = 13.sp) },
                modifier = Modifier.weight(1f)
            )
        }
        LazyRow(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(
                    selected = filter == null && kind == null,
                    onClick = { vm.setDraftFilter(null); vm.setDraftKind(null) },
                    label = { Text("Semua (${all.size})", fontSize = 12.sp) }
                )
            }
            items(Risk.entries) { r ->
                RiskFilterChip(r, all.count { it.risk == r }, filter == r) {
                    vm.setDraftFilter(if (filter == r) null else r)
                }
            }
            item {
                FilterChip(
                    selected = kind == "DUP",
                    onClick = { vm.setDraftKind(if (kind == "DUP") null else "DUP") },
                    label = { Text("Duplikat ($dupCount)", fontSize = 12.sp) }
                )
            }
            item {
                FilterChip(
                    selected = kind == "ZIP",
                    onClick = { vm.setDraftKind(if (kind == "ZIP") null else "ZIP") },
                    label = { Text("ZIP/Arsip ($zipCount)", fontSize = 12.sp) }
                )
            }
            item {
                FilterChip(
                    selected = kind == "TXT",
                    onClick = { vm.setDraftKind(if (kind == "TXT") null else "TXT") },
                    label = { Text("TXT ($txtCount)", fontSize = 12.sp) }
                )
            }
        }
        Text(
            "Dipilih ${chosen.size} (${Format.bytes(chosen.sumOf { it.file.size })})  |  Disetujui ${approvedRecs.size} (${Format.bytes(approvedRecs.sumOf { it.file.size })})  |  Tampil ${visible.size}",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )
        if (visible.isEmpty()) {
            Text(
                if (scan.running) "Pemindaian berjalan..." else "Belum ada rekomendasi. Jalankan pemindaian (Refresh Now) atau ubah filter.",
                fontSize = 13.sp, modifier = Modifier.padding(16.dp)
            )
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 6.dp),
            modifier = Modifier.weight(1f)
        ) {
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
        if (chosen.isNotEmpty()) {
            SoftCard(accent = MaterialTheme.colorScheme.error, padding = 8.dp, modifier = Modifier.padding(bottom = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${chosen.size} file dipilih (${Format.bytes(chosen.sumOf { it.file.size })})",
                        fontSize = 12.sp, modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = vm::deselectAll) { Text("Batal", fontSize = 12.sp) }
                    Button(onClick = vm::approveAndDelete) { Text("Hapus ${chosen.size} file", fontSize = 13.sp) }
                }
            }
        }
    }
}

@Composable
private fun SmallButton(text: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        modifier = Modifier.height(32.dp)
    ) { Text(text, fontSize = 12.sp) }
}

@Composable
private fun DraftItem(
    r: Recommendation, checked: Boolean, status: String,
    onToggle: () -> Unit, onKeep: () -> Unit, onRemove: () -> Unit
) {
    val f = r.file
    val ctx = LocalContext.current
    val accent = riskColor(r.risk)
    SoftCard(accent = accent, padding = 10.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Checkbox(checked = checked, onCheckedChange = { onToggle() }, enabled = r.risk != Risk.PROTECTED)
            FileThumb(f, modifier = Modifier.padding(end = 10.dp), onClick = { openFile(ctx, f) })
            Column(Modifier.weight(1f)) {
                Text(f.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${Format.bytes(f.size)}  |  ${r.categoryLabel}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                Text(f.location, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Diubah: ${Format.time(f.modified)}", fontSize = 11.sp)
            }
            RiskChip(r.risk)
        }
        Text("Alasan: ${r.reason}", fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        Text("Status: $status", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = accent)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            SmallButton("Preview") { openFile(ctx, f) }
            r.keeper?.let { k -> SmallButton("Buka File Utama") { openFile(ctx, k) } }
            if (r.risk != Risk.PROTECTED) SmallButton("Jangan Hapus (Keep)", onKeep)
            SmallButton("Sembunyikan dari Draf", onRemove)
        }
    }
}

@Composable
private fun TrashTab(vm: AppViewModel) {
    val items by vm.trashItems.collectAsState()
    var confirmMany by remember { mutableStateOf(false) }
    var sel by remember { mutableStateOf(setOf<Long>()) }
    val chosen = items.filter { it.id in sel }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        if (items.isEmpty()) {
            Text("Recycle Bin kosong. File yang dihapus lewat aplikasi ini disimpan di sini sampai Anda memulihkan atau menghapus permanen.", fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp))
        } else {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = chosen.size == items.size,
                    onCheckedChange = { on -> sel = if (on) items.map { it.id }.toSet() else emptySet() }
                )
                Text("Pilih semua (${items.size})", fontSize = 13.sp, modifier = Modifier.weight(1f))
            }
            if (chosen.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.restoreMany(chosen); sel = emptySet() }, modifier = Modifier.weight(1f)) {
                        Text("Restore (${chosen.size})", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { confirmMany = true }, modifier = Modifier.weight(1f)) {
                        Text("Hapus Permanen (${chosen.size})", fontSize = 12.sp)
                    }
                }
                Text("Total ${Format.bytes(chosen.sumOf { it.size })}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            items(items, key = { it.id }) { t ->
                SoftCard(accent = if (t.id in sel) MaterialTheme.colorScheme.primary else null) {
                    Row(verticalAlignment = Alignment.Top) {
                        Checkbox(
                            checked = t.id in sel,
                            onCheckedChange = { on -> sel = if (on) sel + t.id else sel - t.id }
                        )
                        Column(Modifier.weight(1f)) {
                            Text(t.originalName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(Format.bytes(t.size), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            Text("Lokasi asli: ${t.originalLocation}", fontSize = 11.sp)
                            Text("Diubah (asli): ${Format.time(t.modified)}", fontSize = 11.sp)
                            Text("Dihapus: ${Format.time(t.deletedAt)}", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
    if (confirmMany) {
        AlertDialog(
            onDismissRequest = { confirmMany = false },
            title = { Text("Hapus permanen?") },
            text = { Text("${chosen.size} file (${Format.bytes(chosen.sumOf { it.size })}) akan dihapus selamanya dan tidak dapat dipulihkan.") },
            confirmButton = {
                TextButton(onClick = { vm.permanentDeleteMany(chosen); sel = emptySet(); confirmMany = false }) { Text("Hapus Permanen") }
            },
            dismissButton = { TextButton(onClick = { confirmMany = false }) { Text("Batal") } }
        )
    }
}
