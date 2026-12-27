package com.snowtrack.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object SnowColors {
    val Run = Color(0xFF00E5FF)
    val Lift = Color(0xFFFFA000)
    val Idle = Color(0xFF9E9E9E)
    val Sos = Color(0xFFFF1744)
    val Good = Color(0xFF00E676)
    val Gold = Color(0xFFFFD600)
    val Surface = Color(0xFF0E0E0E)
    val SurfaceHigh = Color(0xFF1A1A1A)
    val Border = Color(0xFF262626)
    val TextDim = Color(0xFF9A9A9A)

    val PisteGreen = Color(0xFF00C853)
    val PisteBlue = Color(0xFF2979FF)
    val PisteRed = Color(0xFFFF1744)
    val PisteBlack = Color(0xFF111111)
    val PisteUnknown = Color(0xFF8E8E8E)
}

private val AmoledScheme = darkColorScheme(
    primary = Color(0xFF4FC3F7),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF003B52),
    onPrimaryContainer = Color(0xFFBDE9FF),
    secondary = Color(0xFFFFA000),
    onSecondary = Color.Black,
    tertiary = Color(0xFF00E676),
    background = Color.Black,
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF0E0E0E),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color(0xFFB5B5B5),
    surfaceContainer = Color(0xFF0E0E0E),
    surfaceContainerHigh = Color(0xFF161616),
    error = Color(0xFFFF1744),
    onError = Color.White,
    outline = Color(0xFF3A3A3A)
)

private val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 17.sp),
    bodyMedium = TextStyle(fontSize = 15.sp),
    labelLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
)

/** Mindig AMOLED sötét téma (valódi fekete háttér). */
@Composable
fun SnowTrackTheme(content: @Composable () -> Unit) {
    @Suppress("UNUSED_VARIABLE")
    val ignored = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = AmoledScheme,
        typography = AppTypography,
        content = content
    )
}
