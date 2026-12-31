package com.whytshadow.rootine.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.whytshadow.rootine.R

object Pda {
    val Bg = Color(0xFF05080C)
    val Panel = Color(0xEB080E16)
    val Border = Color(0xFF0E5A96)
    val Blue = Color(0xFF3794FF)
    val BlueDeep = Color(0xFF007ACC)
    val Teal = Color(0xFF4EC9B0)
    val Text = Color(0xFFE4E8EE)
    val Dim = Color(0xFF94A3B5)
    val Warn = Color(0xFFCE9178)
    val Red = Color(0xFFFF5F5F)
}

val Mono = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

private fun t(size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Mono, fontSize = size.sp, fontWeight = weight, letterSpacing = 0.2.sp)

private val typography = Typography(
    displayLarge = t(40), displayMedium = t(34), displaySmall = t(28),
    headlineLarge = t(26), headlineMedium = t(22), headlineSmall = t(20),
    titleLarge = t(18, FontWeight.Bold), titleMedium = t(15, FontWeight.Bold), titleSmall = t(13, FontWeight.Bold),
    bodyLarge = t(15), bodyMedium = t(13), bodySmall = t(11),
    labelLarge = t(13, FontWeight.Bold), labelMedium = t(11), labelSmall = t(10),
)

@Composable
fun RootineTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Pda.Blue, onPrimary = Color.Black,
            primaryContainer = Color(0xFF0B2A47), onPrimaryContainer = Pda.Blue,
            secondary = Pda.Teal, onSecondary = Color.Black,
            background = Pda.Bg, onBackground = Pda.Text,
            surface = Color(0xFF0A1018), onSurface = Pda.Text,
            surfaceVariant = Color(0xFF0E1622), onSurfaceVariant = Pda.Dim,
            surfaceContainerHigh = Color(0xFF0C1420), surfaceContainerHighest = Color(0xFF101A28),
            surfaceContainer = Color(0xFF0A1220), surfaceContainerLow = Color(0xFF08101A),
            outline = Pda.Border, outlineVariant = Color(0xFF143049),
            error = Pda.Red,
        ),
        typography = typography,
    ) {
        CompositionLocalProvider(LocalContentColor provides Pda.Text, content = content)
    }
}
