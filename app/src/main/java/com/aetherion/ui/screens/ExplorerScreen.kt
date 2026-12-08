package com.aetherion.fileguard.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.core.Perms
import com.aetherion.fileguard.data.FileCategory
import com.aetherion.fileguard.data.FileEntity
import com.aetherion.fileguard.explorer.ExplorerViewModel
import com.aetherion.fileguard.explorer.Fs
import com.aetherion.fileguard.explorer.FsItem
import com.aetherion.fileguard.explorer.SortBy
import com.aetherion.fileguard.ui.FileThumb
import com.aetherion.fileguard.ui.LabeledLine
import com.aetherion.fileguard.ui.SectionTitle
import com.aetherion.fileguard.ui.SoftCard
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.ui.text.style.TextAlign
import com.aetherion.fileguard.explorer.Section
import java.io.File

private fun canBrowse(ctx: Context): Boolean =
    if (Build.VERSION.SDK_INT >= 30) Perms.hasAllFiles() else Perms.hasAll(ctx)

private val APK_EXT = setOf("apk", "xapk", "apks", "apkm")

private fun fileUri(ctx: Context, f: File): Uri =
    FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)

private fun mimeOf(f: File): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"

private fun openFsFile(ctx: Context, f: File) {
    if (f.extension.lowercase() in APK_EXT) {
        Toast.makeText(ctx, "File APK tidak dibuka dari sini demi keamanan.", Toast.LENGTH_LONG).show()
        return
    }
    try {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(fileUri(ctx, f), mimeOf(f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(ctx, "Tidak ada aplikasi yang dapat membuka file ini.", Toast.LENGTH_LONG).show()
    }
}

private fun shareFsFile(ctx: Context, f: File) {
    try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeOf(f)
            putExtra(Intent.EXTRA_STREAM, fileUri(ctx, f))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(intent, "Bagikan"))
    } catch (e: Exception) {
        Toast.makeText(ctx, "File ini tidak dapat dibagikan.", Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun BarButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)) {
        Text(text, fontSize = 12.sp)
    }
}


private class Acts(
    val open: (FsItem) -> Unit,
    val copy: (File) -> Unit,
    val cut: (File) -> Unit,
    val rename: (File) -> Unit,
    val delete: (File) -> Unit,
    val info: (File) -> Unit,
    val share: (File) -> Unit,
    val showFolder: ((File) -> Unit)?
)

@Composable
private fun ItemMenu(item: FsItem, acts: Acts) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Opsi ${item.name}")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun entry(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, run: () -> Unit) {
                DropdownMenuItem(
                    text = { Text(label) },
                    leadingIcon = { Icon(icon, contentDescription = null) },
                    onClick = { open = false; run() }
                )
            }
            entry("Buka", Icons.Filled.FolderOpen) { acts.open(item) }
            entry("Salin", Icons.Filled.ContentCopy) { acts.copy(item.file) }
            entry("Potong", Icons.Filled.ContentCut) { acts.cut(item.file) }
            entry("Ganti nama", Icons.Filled.Edit) { acts.rename(item.file) }
            entry("Hapus", Icons.Filled.Delete) { acts.delete(item.file) }
            entry("Properti", Icons.Filled.Info) { acts.info(item.file) }
            if (!item.isDir) entry("Bagikan", Icons.Filled.Share) { acts.share(item.file) }
            acts.showFolder?.let { sf -> entry("Buka folder file", Icons.Filled.Folder) { sf(item.file) } }
        }
    }
}

private fun entityOf(item: FsItem) = FileEntity(
    uri = Uri.fromFile(item.file).toString(),
    name = item.name,
    ext = item.file.extension.lowercase(),
    size = item.size,
    mime = null,
    category = FileCategory.of(item.file.extension, null).name,
    location = item.file.parent ?: "",
    source = "FILE",
    sourceKey = "fs"
)

@Composable
private fun Leading(item: FsItem, size: androidx.compose.ui.unit.Dp) {
    if (item.isDir) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(Color(0x33FFB300)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Folder, contentDescription = null, tint = Color(0xFFFFA000), modifier = Modifier.size(size * 0.6f)) }
    } else {
        val ent = remember(item.file.absolutePath, item.modified) { entityOf(item) }
        FileThumb(ent, size = size)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FsRow(
    item: FsItem, checked: Boolean, selecting: Boolean, extra: String?,
    acts: Acts, onClick: () -> Unit, onLong: () -> Unit
) {
    SoftCard(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLong),
        accent = if (checked) MaterialTheme.colorScheme.primary else null,
        padding = 8.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selecting) Checkbox(checked = checked, onCheckedChange = { onClick() })
            Leading(item, 44.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(item.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    (if (item.isDir) "${item.childCount} item" else Format.bytes(item.size)) + "  |  " + Format.time(item.modified),
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                )
                if (extra != null) {
                    Text(extra, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (!selecting) ItemMenu(item, acts)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FsCell(
    item: FsItem, checked: Boolean, selecting: Boolean,
    acts: Acts, onClick: () -> Unit, onLong: () -> Unit
) {
    SoftCard(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLong),
        accent = if (checked) MaterialTheme.colorScheme.primary else null,
        padding = 6.dp
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (selecting) Checkbox(checked = checked, onCheckedChange = { onClick() }, modifier = Modifier.size(32.dp))
                Box(Modifier.weight(1f))
                if (!selecting) ItemMenu(item, acts)
            }
            Leading(item, 64.dp)
            Text(
                item.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 2,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp)
            )
            Text(
                if (item.isDir) "${item.childCount} item" else Format.bytes(item.size),
                fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
            )
        }
    }
}

private sealed interface Row2 {
    data class Head(val text: String) : Row2
    data class It(val item: FsItem) : Row2
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExplorerScreen() {
    val ctx = LocalContext.current
    val evm: ExplorerViewModel = viewModel()
    val dir by evm.dir.collectAsState()
    val items by evm.items.collectAsState()
    val loading by evm.loading.collectAsState()
    val selected by evm.selected.collectAsState()
    val clip by evm.clip.collectAsState()
    val busy by evm.busy.collectAsState()
    val query by evm.query.collectAsState()
    val sort by evm.sort.collectAsState()
    val asc by evm.asc.collectAsState()
    val hidden by evm.showHidden.collectAsState()
    val msg by evm.message.collectAsState()
    val info by evm.info.collectAsState()
    val plan by evm.deletePlan.collectAsState()
    val home by evm.home.collectAsState()
    val section by evm.section.collectAsState()
    val secFiles by evm.sectionFiles.collectAsState()
    val volumes by evm.volumes.collectAsState()
    val volRoot by evm.volRoot.collectAsState()
    val grid by evm.gridView.collectAsState()
    var allowed by remember { mutableStateOf(canBrowse(ctx)) }
    var menu by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<File?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        allowed = canBrowse(ctx)
        if (allowed) {
            evm.loadVolumes()
            if (!evm.home.value && evm.section.value == null) evm.load()
        }
    }
    LaunchedEffect(msg) {
        msg?.let {
            Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
            evm.message.value = null
        }
    }
    BackHandler(enabled = allowed && (selected.isNotEmpty() || !home)) {
        when {
            selected.isNotEmpty() -> evm.clearSelection()
            section != null -> evm.goHome()
            !evm.up() -> evm.goHome()
        }
    }

    if (!allowed) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            SoftCard(accent = MaterialTheme.colorScheme.primary) {
                SectionTitle("Akses file diperlukan")
                Text(
                    "Untuk menjelajah penyimpanan internal dan kartu SD serta mengelola file (salin, pindah, ganti nama, hapus) Android mewajibkan izin Akses Semua File. " +
                        "Izin ini hanya dipakai di layar ini dan untuk file yang Anda pilih sendiri.",
                    fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)
                )
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= 30) Perms.openAllFilesSettings(ctx)
                        else Toast.makeText(ctx, "Berikan izin media di tab Home terlebih dahulu.", Toast.LENGTH_LONG).show()
                    },
                    Modifier.fillMaxWidth().padding(top = 10.dp)
                ) { Text("Aktifkan Akses Semua File") }
            }
        }
        return
    }

    val selecting = selected.isNotEmpty()
    val inFolder = !home && section == null
    val q = query.trim()

    val acts = remember(evm, ctx, section) {
        Acts(
            open = { it0 -> if (it0.isDir) evm.openDir(it0.file) else openFsFile(ctx, it0.file) },
            copy = evm::copyOne, cut = evm::cutOne,
            rename = { renameTarget = it },
            delete = evm::deleteOne, info = evm::showInfo,
            share = { shareFsFile(ctx, it) },
            showFolder = if (section != null) { f -> evm.openFolderOf(f) } else null
        )
    }

    val pasteBar: @Composable () -> Unit = {
        if (!selecting) {
            clip?.let { cl ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    tonalElevation = 3.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${cl.paths.size} item (${if (cl.move) "pindah" else "salin"})" + if (!inFolder) " - buka folder tujuan" else "",
                            fontSize = 12.sp, modifier = Modifier.weight(1f)
                        )
                        if (inFolder) {
                            Button(onClick = { evm.paste() }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)) {
                                Text("Tempel di sini", fontSize = 12.sp)
                            }
                        }
                        TextButton(onClick = { evm.cancelClip() }) { Text("Batal", fontSize = 12.sp) }
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = if (home) 0.dp else 10.dp)) {
        if (home) {
            Box(Modifier.weight(1f)) {
                ExplorerHome(volumes, onVolume = evm::openVolume, onSection = evm::openSection)
            }
            pasteBar()
            return@Column
        }

        // ---- bilah atas (breadcrumb / judul bagian)
        val vol = volumes.firstOrNull { it.root.absolutePath == volRoot.absolutePath }
        val volName = vol?.name?.let { if (it.startsWith("Penyimpanan")) "Internal" else it } ?: "Internal"
        val rootPath = volRoot.absolutePath
        val rel = dir.absolutePath.removePrefix(rootPath).trim('/')
        val segments = if (rel.isEmpty() || section != null) emptyList() else rel.split('/')
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (section != null || !evm.up()) evm.goHome() }) {
                Icon(Icons.Filled.ArrowUpward, contentDescription = "Kembali")
            }
            IconButton(onClick = { evm.goHome() }) { Icon(Icons.Filled.Home, contentDescription = "Beranda") }
            if (section != null) {
                Text(section!!.label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            } else {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { evm.openDir(volRoot) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text(volName) }
                    segments.forEachIndexed { i, seg ->
                        Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(
                            onClick = { evm.openDir(File(rootPath + "/" + segments.take(i + 1).joinToString("/"))) },
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) { Text(seg) }
                    }
                }
            }
            IconButton(onClick = evm::toggleGrid) {
                Icon(
                    if (grid) Icons.Filled.ViewList else Icons.Filled.GridView,
                    contentDescription = if (grid) "Tampilan daftar" else "Tampilan kotak"
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Menu") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (inFolder) {
                        SortBy.entries.forEach { s ->
                            DropdownMenuItem(
                                text = { Text((if (sort == s) "✓ " else "") + "Urutkan: ${s.label}") },
                                onClick = { menu = false; evm.setSort(s) }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (asc) "Urutan: Naik (A-Z)" else "Urutan: Turun (Z-A)") },
                            onClick = { menu = false; evm.toggleAsc() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text((if (hidden) "✓ " else "") + "Tampilkan file tersembunyi") },
                        onClick = { menu = false; evm.toggleHidden(); section?.let { evm.openSection(it) } }
                    )
                    if (inFolder) {
                        DropdownMenuItem(text = { Text("Folder baru") }, onClick = { menu = false; newFolder = true })
                    }
                    DropdownMenuItem(
                        text = { Text("Muat ulang") },
                        onClick = { menu = false; if (section != null) evm.openSection(section!!) else evm.load() }
                    )
                }
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { evm.query.value = it },
            singleLine = true,
            placeholder = { Text(if (inFolder) "Cari di folder ini" else "Cari di daftar ini", fontSize = 13.sp) },
            modifier = Modifier.fillMaxWidth()
        )
        if (loading || busy != null) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp), color = MaterialTheme.colorScheme.primary)
        }

        val source = if (inFolder) items else secFiles
        val visible = remember(source, q) {
            if (q.isEmpty()) source else source.filter { it.name.contains(q, ignoreCase = true) }
        }
        Text(
            (busy ?: "${visible.size} item") + if (selecting) "  |  ${selected.size} dipilih" else "",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
        )
        if (visible.isEmpty() && !loading) {
            Text(
                if (q.isNotEmpty()) "Tidak ada yang cocok." else if (inFolder) "Folder kosong (atau tidak dapat dibaca)." else "Belum ada file di kategori ini.",
                fontSize = 13.sp, modifier = Modifier.padding(16.dp)
            )
        }

        fun click(item: FsItem) {
            when {
                selecting -> evm.toggle(item.file)
                item.isDir -> evm.openDir(item.file)
                else -> openFsFile(ctx, item.file)
            }
        }

        if (grid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                gridItems(visible, key = { it.file.absolutePath }) { item ->
                    FsCell(
                        item, item.file.absolutePath in selected, selecting, acts,
                        onClick = { click(item) }, onLong = { evm.toggle(item.file) }
                    )
                }
            }
        } else {
            // di dalam kategori: kelompokkan per hari
            val rows = remember(visible, inFolder) {
                if (inFolder) visible.map { Row2.It(it) }
                else {
                    val out = ArrayList<Row2>()
                    var last = ""
                    for (f in visible) {
                        val d = Format.day(f.modified)
                        if (d != last) { out += Row2.Head(d); last = d }
                        out += Row2.It(f)
                    }
                    out
                }
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(rows, key = { r -> when (r) { is Row2.Head -> "h:" + r.text; is Row2.It -> r.item.file.absolutePath } }) { r ->
                    when (r) {
                        is Row2.Head -> Text(
                            r.text, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp)
                        )
                        is Row2.It -> FsRow(
                            r.item, r.item.file.absolutePath in selected, selecting,
                            extra = if (inFolder) null else r.item.file.parent?.substringAfterLast('/'),
                            acts = acts, onClick = { click(r.item) }, onLong = { evm.toggle(r.item.file) }
                        )
                    }
                }
            }
        }

        if (selecting) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 3.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
            ) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BarButton("Salin") { evm.toClip(false) }
                    BarButton("Potong") { evm.toClip(true) }
                    BarButton("Hapus") { evm.requestDelete() }
                    if (selected.size == 1) {
                        val one = File(selected.first())
                        BarButton("Ganti Nama") { renameTarget = one }
                        BarButton("Properti") { evm.showInfo(one) }
                        if (one.isFile) BarButton("Bagikan") { shareFsFile(ctx, one) }
                    }
                    BarButton("Pilih Semua") { evm.selectAll(visible) }
                    BarButton("Batal") { evm.clearSelection() }
                }
            }
        }
        pasteBar()
    }

    // ---- dialog folder baru
    if (newFolder) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newFolder = false },
            title = { Text("Folder baru") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Nama folder") })
            },
            confirmButton = { TextButton(onClick = { evm.mkdir(name); newFolder = false }) { Text("Buat") } },
            dismissButton = { TextButton(onClick = { newFolder = false }) { Text("Batal") } }
        )
    }

    // ---- dialog ganti nama
    renameTarget?.let { f ->
        var text by remember(f) { mutableStateOf(f.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Ganti nama") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text("Nama baru") })
            },
            confirmButton = { TextButton(onClick = { evm.rename(f, text); renameTarget = null }) { Text("Simpan") } },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Batal") } }
        )
    }

    // ---- dialog properti
    info?.let { i ->
        AlertDialog(
            onDismissRequest = evm::dismissInfo,
            title = { Text("Properti", maxLines = 1) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    LabeledLine("Nama", i.name)
                    LabeledLine("Jenis", if (i.isDir) "Folder" else i.type)
                    LabeledLine("Ukuran", Format.bytes(i.bytes) + " (${i.bytes} B)")
                    if (i.isDir) {
                        LabeledLine("Jumlah file", "${i.files}")
                        LabeledLine("Sub-folder", "${i.folders}")
                    }
                    LabeledLine("Diubah", Format.time(i.modified))
                    LabeledLine("Dapat dibaca", if (i.canRead) "Ya" else "Tidak")
                    LabeledLine("Dapat ditulis", if (i.canWrite) "Ya" else "Tidak")
                    LabeledLine("Tersembunyi", if (i.hidden) "Ya" else "Tidak")
                    Text("Lokasi:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    Text(i.parent, fontSize = 11.sp)
                }
            },
            confirmButton = { TextButton(onClick = evm::dismissInfo) { Text("Tutup") } }
        )
    }

    // ---- dialog konfirmasi hapus
    plan?.let { p ->
        var permanentOk by remember(p) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = evm::cancelDelete,
            title = { Text(if (p.files.isEmpty()) "Tidak dapat dihapus" else "Konfirmasi hapus") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (p.files.isNotEmpty()) {
                        Text("Item: ${p.files.size} (${p.count} file, ${Format.bytes(p.bytes)})")
                        Text(
                            "File dipindahkan ke Recycle Bin (bisa di-Restore). Folder dihapus PERMANEN dan hanya diproses bila kotak di bawah dicentang.",
                            fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
                        )
                        if (p.hasDirs) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                                Checkbox(checked = permanentOk, onCheckedChange = { permanentOk = it })
                                Text("Saya mengerti folder dihapus permanen", fontSize = 12.sp)
                            }
                        }
                    }
                    if (p.blocked.isNotEmpty()) {
                        Text("Dilewati karena dilindungi:", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                        p.blocked.take(6).forEach { Text("- $it", fontSize = 12.sp) }
                    }
                }
            },
            confirmButton = {
                if (p.files.isNotEmpty()) TextButton(onClick = { evm.confirmDelete(permanentOk) }) { Text("Hapus") }
                else TextButton(onClick = evm::cancelDelete) { Text("Tutup") }
            },
            dismissButton = {
                if (p.files.isNotEmpty()) TextButton(onClick = evm::cancelDelete) { Text("Batal") }
            }
        )
    }
}
