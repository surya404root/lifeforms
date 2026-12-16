package com.lifeforms.exchange.ui

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Lf {
    val bg = Color(0xFF050D10)
    val surface = Color(0xFF0B1A1F)
    val surfaceHi = Color(0xFF14292E)
    val glass = Color(0xC7081519)
    val hairline = Color(0x33FFFFFF)
    val mint = Color(0xFF5EEAD4)
    val amber = Color(0xFFF2C14E)
    val text = Color(0xFFEAF4F2)
    val textDim = Color(0xFFA6BCB9)
    val danger = Color(0xFFFF8A80)
}

private fun contrast(a: Color, b: Color): Float {
    val l1 = a.luminance() + 0.05f; val l2 = b.luminance() + 0.05f
    return if (l1 > l2) l1 / l2 else l2 / l1
}

/** Picks light or dark text, whichever reads better on the given (possibly translucent) background. */
fun readableOn(bg: Color, backdrop: Color = Lf.bg, light: Color = Color(0xFFF4FAF9), dark: Color = Color(0xFF08161A)): Color {
    val eff = bg.compositeOver(backdrop)
    return if (contrast(eff, light) >= contrast(eff, dark)) light else dark
}

private val scheme = darkColorScheme(
    primary = Lf.mint, onPrimary = Color(0xFF00201C), secondary = Lf.amber, onSecondary = Color(0xFF2A1D00),
    background = Lf.bg, onBackground = Lf.text, surface = Lf.surface, onSurface = Lf.text,
    surfaceVariant = Lf.surfaceHi, onSurfaceVariant = Color(0xFFB5CBC8), outline = Color(0xFF3A5459),
    error = Lf.danger, primaryContainer = Color(0xFF0E3A36), onPrimaryContainer = Color(0xFFBDF7EE)
)

private val type = Typography(
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light, fontSize = 28.sp, letterSpacing = 0.5.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, letterSpacing = 0.4.sp)
)

@Composable
fun LifeformsTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme, typography = type, content = content)
