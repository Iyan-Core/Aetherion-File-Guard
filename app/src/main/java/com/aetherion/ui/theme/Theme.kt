package com.aetherion.fileguard.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Cyan = Color(0xFF00A6C8)
val IceBlue = Color(0xFFE6F6FD)
val PearlSilver = Color(0xFFEDF1F5)
val Titanium = Color(0xFF7B8794)
val RiskSafe = Color(0xFF1E9E6A)
val RiskReview = Color(0xFFE09A1A)
val RiskProtected = Color(0xFF5F7A99)

private val LightColors = lightColorScheme(
    primary = Cyan,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFFA),
    onPrimaryContainer = Color(0xFF00394A),
    secondary = Titanium,
    background = Color(0xFFEAF6FC),
    onBackground = Color(0xFF14212B),
    surface = Color.White,
    onSurface = Color(0xFF14212B),
    surfaceVariant = Color(0xFFD6E8F2),
    onSurfaceVariant = Color(0xFF4A5B68),
    outline = Color(0xFFA9BFCD),
    error = Color(0xFFD64545)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4DD8F0),
    onPrimary = Color(0xFF00313B),
    primaryContainer = Color(0xFF0B4A5C),
    onPrimaryContainer = Color(0xFFC3F1FF),
    secondary = Color(0xFF9FB3C2),
    background = Color(0xFF0B1620),
    onBackground = Color(0xFFE4EEF4),
    surface = Color(0xFF14283A),
    onSurface = Color(0xFFE4EEF4),
    surfaceVariant = Color(0xFF223B50),
    onSurfaceVariant = Color(0xFFB2C4D1),
    outline = Color(0xFF4A6378),
    error = Color(0xFFFF8A8A)
)

@Composable
fun FileGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp)
        ),
        content = content
    )
}

/** Latar gradasi berwarna (bukan polos) untuk mode terang dan gelap. */
@Composable
fun appBackground(): Brush =
    if (isSystemInDarkTheme()) {
        Brush.verticalGradient(listOf(Color(0xFF0A2A3D), Color(0xFF0B1620), Color(0xFF1D1438)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFBFE9F8), Color(0xFFEAF6FC), Color(0xFFEBE3FA)))
    }
