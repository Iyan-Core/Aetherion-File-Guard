package com.aetherion.fileguard.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Cyan = Color(0xFF00A6C8)
val IceBlue = Color(0xFFE6F6FD)
val PearlSilver = Color(0xFFEDF1F5)
val Titanium = Color(0xFF7B8794)
val RiskSafe = Color(0xFF1E9E6A)
val RiskReview = Color(0xFFE09A1A)
val RiskProtected = Color(0xFF5F7A99)

private val Colors = lightColorScheme(
    primary = Cyan,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9F3FB),
    onPrimaryContainer = Color(0xFF00394A),
    secondary = Titanium,
    background = Color(0xFFF7FAFC),
    surface = Color.White,
    surfaceVariant = PearlSilver,
    onSurface = Color(0xFF1B2733),
    onSurfaceVariant = Color(0xFF5B6874),
    outline = Color(0xFFC9D2DB),
    error = Color(0xFFD64545)
)

@Composable
fun FileGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Colors,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp)
        ),
        content = content
    )
}
