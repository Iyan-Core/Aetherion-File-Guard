package com.aetherion.fileguard.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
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
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.core.Protection
import com.aetherion.fileguard.core.ProtectionConfig
import com.aetherion.fileguard.data.FileFilter
import com.aetherion.fileguard.data.FileRow
import androidx.compose.ui.platform.LocalContext
import com.aetherion.fileguard.ui.AppViewModel
import com.aetherion.fileguard.ui.FileThumb
import com.aetherion.fileguard.ui.openFile
import com.aetherion.fileguard.ui.LabeledLine
import com.aetherion.fileguard.ui.Pill
import com.aetherion.fileguard.ui.SoftCard
import com.aetherion.fileguard.ui.theme.Cyan
import com.aetherion.fileguard.ui.theme.RiskProtected
import com.aetherion.fileguard.ui.theme.RiskReview
import com.aetherion.fileguard.ui.theme.RiskSafe

@Composable
fun FilesScreen(vm: AppViewModel) {
    var mode by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = mode, containerColor = Color.Transparent) {
            Tab(selected = mode == 0, onClick = { mode = 0 }, text = { Text("Terindeks") })
            Tab(selected = mode == 1, onClick = { mode = 1 }, text = { Text("Jelajah (Explorer)") })
        }
        if (mode == 0) IndexedFilesScreen(vm) else ExplorerScreen()
    }
}

@Composable
fun IndexedFilesScreen(vm: AppViewModel) {
    val q by vm.filesQuery.collectAsState()
    val items = vm.pagedFiles.collectAsLazyPagingItems()
    val settings by vm.settings.collectAsState()
    val cfg = remember(settings) { settings.protection() }
    var detail by remember { mutableStateOf<FileRow?>(null) }
    var search by remember { mutableStateOf(q.search) }
    val ctx = LocalContext.current

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Files", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = vm::refreshNow) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh Now") }
        }
        OutlinedTextField(
            value = search,
            onValueChange = { search = it; vm.setSearch(it) },
            singleLine = true,
            label = { Text("Cari nama file") },
            modifier = Modifier.fillMaxWidth()
        )
        LazyRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(FileFilter.entries) { f ->
                FilterChip(selected = q.filter == f, onClick = { vm.setFilter(f) }, label = { Text(f.label) })
            }
        }
        if (items.itemCount == 0 && items.loadState.refresh !is LoadState.Loading) {
            Text(
                "Tidak ada file untuk filter ini. Berikan izin media, tambahkan folder di Pengaturan, lalu Refresh Now.",
                fontSize = 13.sp, modifier = Modifier.padding(top = 24.dp)
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            items(count = items.itemCount, key = items.itemKey { it.file.uri }) { i ->
                items[i]?.let { row ->
                    FileRowCard(
                        row, cfg,
                        onClick = { detail = row },
                        onProtect = { vm.toggleProtectFile(row.file.uri) },
                        onDelete = { vm.manualDelete(row.file) }
                    )
                }
            }
        }
    }

    detail?.let { row ->
        val f = row.file
        AlertDialog(
            onDismissRequest = { detail = null },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("Tutup") } },
            dismissButton = { TextButton(onClick = { openFile(ctx, f) }) { Text("Buka / Preview") } },
            title = { Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    LabeledLine("Ekstensi", f.ext.ifEmpty { "-" })
                    LabeledLine("Ukuran", Format.bytes(f.size))
                    LabeledLine("Lokasi", f.location)
                    LabeledLine("Dibuat / ditambahkan", Format.time(f.created))
                    LabeledLine("Terakhir diubah", Format.time(f.modified))
                    LabeledLine("Terakhir diakses", Format.time(f.accessed))
                    LabeledLine("Sumber", if (f.source == "SAF") "Folder pilihan (SAF)" else "MediaStore")
                    LabeledLine("Status", statusOf(row, cfg).first)
                }
            }
        )
    }
}

private fun statusOf(row: FileRow, cfg: ProtectionConfig): Pair<String, androidx.compose.ui.graphics.Color> {
    val prot = Protection.reason(row.file, cfg)
    return when {
        prot != null -> "Dilindungi" to RiskProtected
        row.copies != null && row.isKeeper == true -> "Duplikat - file utama (${row.copies} salinan)" to RiskSafe
        row.copies != null -> "Duplikat - salinan (${row.copies} salinan)" to RiskReview
        else -> "Normal" to Cyan
    }
}

@Composable
fun FileRowCard(row: FileRow, cfg: ProtectionConfig, onClick: () -> Unit, onProtect: () -> Unit, onDelete: () -> Unit) {
    val f = row.file
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val (status, color) = remember(row, cfg) { statusOf(row, cfg) }
    SoftCard(Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.Top) {
            FileThumb(f, modifier = Modifier.padding(end = 10.dp), onClick = { openFile(ctx, f) })
            Column(Modifier.weight(1f)) {
                Text(f.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${Format.bytes(f.size)}  |  .${f.ext.ifEmpty { "-" }}",
                    fontSize = 12.sp, color = Cyan, modifier = Modifier.padding(top = 2.dp)
                )
                Text(f.location, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Tindakan") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Buka / Preview") },
                        onClick = { menu = false; openFile(ctx, f) }
                    )
                    DropdownMenuItem(
                        text = { Text(if (f.uri in cfg.files) "Lepas perlindungan" else "Lindungi file ini") },
                        onClick = { menu = false; onProtect() }
                    )
                    DropdownMenuItem(
                        text = { Text("Hapus (ke Recycle Bin)") },
                        onClick = { menu = false; onDelete() }
                    )
                }
            }
        }
        Text("Diubah: ${Format.time(f.modified)}", fontSize = 11.sp)
        Text("Dibuat/ditambahkan: ${Format.time(f.created)}", fontSize = 11.sp)
        Text("Diakses: ${Format.time(f.accessed)}", fontSize = 11.sp)
        Pill(status, color, Modifier.padding(top = 6.dp))
    }
}
