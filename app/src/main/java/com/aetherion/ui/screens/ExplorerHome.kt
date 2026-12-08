package com.aetherion.fileguard.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.explorer.Section
import com.aetherion.fileguard.explorer.Vol
import com.aetherion.fileguard.ui.SectionTitle
import com.aetherion.fileguard.ui.SoftCard

private data class Tile(val sec: Section, val icon: ImageVector, val color: Color)

private val TILES = listOf(
    Tile(Section.RECENT, Icons.Filled.History, Color(0xFFFF7043)),
    Tile(Section.IMAGES, Icons.Filled.Image, Color(0xFF00B8D9)),
    Tile(Section.VIDEOS, Icons.Filled.Movie, Color(0xFF5C7CFA)),
    Tile(Section.AUDIO, Icons.Filled.MusicNote, Color(0xFF38D9A9)),
    Tile(Section.DOCS, Icons.Filled.Description, Color(0xFFFFB84D)),
    Tile(Section.DOWNLOADS, Icons.Filled.Download, Color(0xFF42A5F5)),
    Tile(Section.ARCHIVES, Icons.Filled.FolderZip, Color(0xFFAB47BC)),
    Tile(Section.APK, Icons.Filled.Android, Color(0xFF66BB6A))
)

@Composable
fun ExplorerHome(volumes: List<Vol>, onVolume: (Vol) -> Unit, onSection: (Section) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionTitle("Penyimpanan")
        volumes.forEach { v ->
            val used = (v.total - v.free).coerceAtLeast(0)
            val frac = if (v.total > 0) used.toFloat() / v.total else 0f
            val accent = if (v.removable) Color(0xFFAB47BC) else Color(0xFF00B8D9)
            SoftCard(modifier = Modifier.clickable { onVolume(v) }, accent = accent, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (v.removable) Icons.Filled.SdCard else Icons.Filled.PhoneAndroid,
                            contentDescription = null, tint = accent
                        )
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(v.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "${Format.bytes(used)} terpakai dari ${Format.bytes(v.total)}  |  ${Format.bytes(v.free)} tersedia",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LinearProgressIndicator(
                            progress = { frac }, color = accent,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                        )
                    }
                }
            }
        }
        if (volumes.none { it.removable }) {
            Text(
                "Kartu SD tidak terdeteksi. Bila sudah terpasang, pastikan kartu terbaca oleh Android, lalu buka tab ini lagi.",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionTitle("Kategori & aktivitas", Modifier.padding(top = 4.dp))
        TILES.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .background(t.color.copy(alpha = 0.14f))
                            .clickable { onSection(t.sec) }
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(t.icon, contentDescription = t.sec.label, tint = t.color, modifier = Modifier.size(28.dp))
                        Text(
                            t.sec.label, fontSize = 11.sp, maxLines = 1, softWrap = false,
                            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
        Text(
            "Daftar kategori dibaca langsung dari penyimpanan (internal + kartu SD), folder Android/ dilewati.",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
