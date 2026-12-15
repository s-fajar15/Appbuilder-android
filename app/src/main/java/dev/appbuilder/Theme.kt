package dev.appbuilder

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
class Palette(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val ink: Color,
    val onInk: Color,
    val secondary: Color,
    val border: Color,
    val accent: Color,
    val success: Color,
    val error: Color,
    val keyword: Color,
    val type: Color,
    val string: Color,
    val comment: Color,
    val card: Color,
    val okBg: Color,
    val okFg: Color,
    val badBg: Color,
    val badFg: Color,
)

/** Design v3: flat tonal layers (ground, card, tonal), solid fills only, one lime accent. */
val LightPalette = Palette(
    dark = false,
    bg = Color(0xFFEFF1F3), surface = Color(0xFFE3E6EA),
    ink = Color(0xFF14171C), onInk = Color(0xFFFFFFFF),
    secondary = Color(0xFF5B6470), border = Color(0xFFEFF1F3),
    accent = Color(0xFFC8F03C), success = Color(0xFF1B7F45), error = Color(0xFFC62828),
    keyword = Color(0xFFD9480F), type = Color(0xFF2B50C8),
    string = Color(0xFF1F7A3D), comment = Color(0xFF8A8F94),
    card = Color(0xFFFFFFFF), okBg = Color(0xFF1B7F45), okFg = Color(0xFFFFFFFF), badBg = Color(0xFFC62828), badFg = Color(0xFFFFFFFF),
)

val DarkPalette = Palette(
    dark = true,
    bg = Color(0xFF0F1114), surface = Color(0xFF23272D),
    ink = Color(0xFFECEEF1), onInk = Color(0xFF14171C),
    secondary = Color(0xFF9AA3AF), border = Color(0xFF23272D),
    accent = Color(0xFFD4FF4F), success = Color(0xFF55D98A), error = Color(0xFFFF8E8E),
    keyword = Color(0xFFFF8F5F), type = Color(0xFF9DB8FF),
    string = Color(0xFF9BE3A8), comment = Color(0xFF7B8694),
    card = Color(0xFF181B20), okBg = Color(0xFF55D98A), okFg = Color(0xFF14171C), badBg = Color(0xFFFF8E8E), badFg = Color(0xFF14171C),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

val GoogleSans = FontFamily(
    Font(R.font.google_sans_regular, FontWeight.Normal),
    Font(R.font.google_sans_medium, FontWeight.Medium),
    Font(R.font.google_sans_bold, FontWeight.Bold),
)
val GoogleSansCode = FontFamily(Font(R.font.google_sans_code_semibold, FontWeight.SemiBold))

object T {
    val title = TextStyle(fontFamily = GoogleSans, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 26.sp)
    val section = TextStyle(fontFamily = GoogleSans, fontWeight = FontWeight.Medium, fontSize = 16.sp)
    val body = TextStyle(fontFamily = GoogleSans, fontWeight = FontWeight.Normal, fontSize = 15.sp)
    val button = TextStyle(fontFamily = GoogleSans, fontWeight = FontWeight.Medium, fontSize = 15.sp)
    val secondary = TextStyle(fontFamily = GoogleSans, fontWeight = FontWeight.Normal, fontSize = 13.sp)
    val caption = TextStyle(fontFamily = GoogleSans, fontWeight = FontWeight.Medium, fontSize = 11.sp)
    val label = TextStyle(fontFamily = GoogleSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.5.sp)
    val code = TextStyle(fontFamily = GoogleSansCode, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
}

@Composable
fun AppTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPalette provides if (dark) DarkPalette else LightPalette, content = content)
}
