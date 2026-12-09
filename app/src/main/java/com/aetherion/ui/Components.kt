package com.aetherion.fileguard.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherion.fileguard.core.Format
import com.aetherion.fileguard.data.Risk

/**
 * Kartu bergaya lembut. Bila [accent] diberikan, border 2dp dan latar kartu diberi warna aksen tersebut
 * (dipakai untuk membedakan SAFE / REVIEW / PROTECTED).
 */
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val container = if (accent != null) {
        accent.copy(alpha = if (dark) 0.18f else 0.12f).compositeOver(cs.surface)
    } else {
        lerp(cs.surface, cs.primaryContainer, if (dark) 0.22f else 0.20f)
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(if (accent != null) 2.dp else 1.dp, accent ?: cs.outline.copy(alpha = 0.45f))
    ) {
        Column(Modifier.padding(padding), content = content)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 3.dp), color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Warna risiko: hijau = SAFE, kuning = REVIEW, biru = PROTECTED (terang/gelap menyesuaikan tema). */
@Composable
fun riskColor(r: Risk): Color {
    val dark = isSystemInDarkTheme()
    return when (r) {
        Risk.SAFE -> if (dark) Color(0xFF4ADE9A) else Color(0xFF12A064)
        Risk.REVIEW -> if (dark) Color(0xFFFFC04D) else Color(0xFFE08A00)
        Risk.PROTECTED -> if (dark) Color(0xFF8FB4FF) else Color(0xFF3F67C4)
    }
}

@Composable
fun RiskChip(r: Risk) = Pill(r.name, riskColor(r))

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Surface(
        modifier = if (onClick != null) modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick) else modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun LabeledLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** Bar bertumpuk: segmen proporsional terhadap total kapasitas. */
@Composable
fun StackedBar(segments: List<Pair<Float, Color>>, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.fillMaxWidth().height(16.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, Offset.Zero, size, r)
        var x = 0f
        for ((frac, color) in segments) {
            val w = (size.width * frac.coerceIn(0f, 1f))
            if (w > 0f) drawRoundRect(color, Offset(x, 0f), Size(w.coerceAtLeast(2f), size.height), r)
            x += w
        }
    }
}

@Composable
fun LegendRow(color: Color, label: String, bytes: Long) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(label, Modifier.padding(start = 8.dp).weight(1f), fontSize = 13.sp)
        Text(Format.bytes(bytes), fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
