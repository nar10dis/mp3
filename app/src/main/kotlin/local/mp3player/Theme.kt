package local.mp3player

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Couleurs de mockups/style.css */
object Palette {
    val Ink = Color(0xFF1D1D1F)
    val Gray = Color(0xFF5F5F64)
    val Line = Color(0xFFE9E9EB)
    val Green = Color(0xFFBBD07F)
    val GreenInk = Color(0xFF26330A)
    val GreenStrong = Color(0xFF8FAE3E)
    val Bar = Color(0xFFF1F1F2)
    val BarLine = Color(0xFFD6D6D9)
    val Wheel = Color(0xFFECECEE)
    val WheelTrack = Color(0xFFDCDCDF)
    val Field = Color(0xFFF2F2F3)
    val FieldLine = Color(0xFFC9C9CD)
    val Danger = Color(0xFFB3261E)
    val ChipLine = Color(0xFFA9A9AE)
}

@OptIn(ExperimentalTextApi::class)
private fun hanken(weight: FontWeight) = Font(
    R.font.hanken_grotesk, weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

private val Hanken = FontFamily(hanken(FontWeight.Normal), hanken(FontWeight.Medium))

private fun style(size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Hanken, fontSize = size.sp, lineHeight = (size * 1.3).sp, fontWeight = weight)

@Composable
fun Mp3Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Palette.Green,
            onPrimary = Palette.GreenInk,
            background = Color.White,
            onBackground = Palette.Ink,
            surface = Color.White,
            onSurface = Palette.Ink,
            surfaceContainerLow = Color.White,
            onSurfaceVariant = Palette.Gray,
        ),
        typography = Typography(
            headlineMedium = style(28, FontWeight.Medium),
            titleLarge = style(22, FontWeight.Medium),
            titleMedium = style(16, FontWeight.Medium),
            bodyLarge = style(16),
            bodyMedium = style(16),
            bodySmall = style(14),
            labelLarge = style(16, FontWeight.Medium),
        ),
        content = content,
    )
}
