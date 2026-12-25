package com.spectralis.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.spectralis.optics.Angles

/** Anodised-aluminium neutrals. Saturated colour is reserved for light itself. */
object LabColours {
    val Ground = Color(0xFF0F1312)
    val Bench = Color(0xFF171C1B)
    val Panel = Color(0xFF1D2322)
    val Line = Color(0xFF343C3A)
    val Metal = Color(0xFF8C9794)
    val Quiet = Color(0xFFA3AEAB)
    val Text = Color(0xFFE8EDEB)
}

private val scheme = darkColorScheme(
    primary = LabColours.Text,
    onPrimary = LabColours.Ground,
    primaryContainer = LabColours.Line,
    onPrimaryContainer = LabColours.Text,
    secondaryContainer = LabColours.Line,
    onSecondaryContainer = LabColours.Text,
    background = LabColours.Ground,
    onBackground = LabColours.Text,
    surface = LabColours.Ground,
    onSurface = LabColours.Text,
    surfaceVariant = LabColours.Panel,
    onSurfaceVariant = LabColours.Quiet,
    surfaceContainer = LabColours.Panel,
    surfaceContainerHighest = LabColours.Line,
    outline = LabColours.Metal,
    outlineVariant = LabColours.Line,
    inverseSurface = LabColours.Text,
    inverseOnSurface = LabColours.Ground,
    inversePrimary = Color(0xFF3A4643),
)

private val type = Typography().run {
    copy(
        displayMedium = displayMedium.copy(fontWeight = FontWeight.Light, letterSpacing = (-1).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Normal),
    )
}

/** Values as shown on the bench and in panels, in the reader's number format. */
fun degrees(radians: Double): String = "%.1f°".format(Angles.toDegrees(radians))

fun milliwatts(watts: Double): String = "%.2f mW".format(watts * 1e3)

/** For measured values: digits keep their width while a value changes. */
val Readout = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 16.sp, lineHeight = 22.sp)

@Composable
fun SpectralisTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
