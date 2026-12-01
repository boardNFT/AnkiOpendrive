package de.schwen.openoverdrive.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Neon {
    val Bg = Color(0xFF05070D)
    val BgTop = Color(0xFF0B1022)
    val Surface = Color(0xFF0F1524)
    val Surface2 = Color(0xFF161E31)
    val Stroke = Color(0xFF243049)
    val Cyan = Color(0xFF22D3EE)
    val Magenta = Color(0xFFF43F7F)
    val Amber = Color(0xFFFBBF24)
    val Lime = Color(0xFFA3E635)
    val Green = Color(0xFF34D399)
    val Red = Color(0xFFF87171)
    val Violet = Color(0xFFA78BFA)
    val Text = Color(0xFFE8ECF4)
    val Muted = Color(0xFF8B96AD)

    val heroGradient = Brush.linearGradient(listOf(Cyan, Violet, Magenta))
    val warmGradient = Brush.linearGradient(listOf(Amber, Magenta))
    val coolGradient = Brush.linearGradient(listOf(Cyan, Green))
}

private val scheme = darkColorScheme(
    primary = Neon.Cyan,
    onPrimary = Color(0xFF001018),
    secondary = Neon.Magenta,
    onSecondary = Color.White,
    tertiary = Neon.Amber,
    background = Neon.Bg,
    onBackground = Neon.Text,
    surface = Neon.Surface,
    onSurface = Neon.Text,
    surfaceVariant = Neon.Surface2,
    onSurfaceVariant = Neon.Muted,
    outline = Neon.Stroke,
    error = Neon.Red,
)

private val display = FontFamily.SansSerif

private val typography = Typography(
    displayLarge = TextStyle(fontFamily = display, fontWeight = FontWeight.Black, fontSize = 44.sp, letterSpacing = 2.sp),
    displayMedium = TextStyle(fontFamily = display, fontWeight = FontWeight.Black, fontSize = 34.sp, letterSpacing = 1.5.sp),
    headlineMedium = TextStyle(fontFamily = display, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, letterSpacing = 1.sp),
    titleLarge = TextStyle(fontFamily = display, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = 0.5.sp),
    titleMedium = TextStyle(fontFamily = display, fontWeight = FontWeight.Bold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = display, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = display, fontSize = 14.sp),
    labelLarge = TextStyle(fontFamily = display, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.2.sp),
    labelSmall = TextStyle(fontFamily = display, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 1.sp),
)

@Composable
fun OpendriveTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
