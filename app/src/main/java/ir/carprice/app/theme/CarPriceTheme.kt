package ir.carprice.app.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import ir.carprice.app.R

private val Ink = Color(0xFF20313B)
private val Navy = Color(0xFF214C65)
private val Sky = Color(0xFFEDF0F3)
private val DarkBase = Color(0xFF111419)
private val DarkSurface = Color(0xFF1B2026)

private val light = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    background = Color(0xFFF8F9FB),
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Sky,
    onSurfaceVariant = Color(0xFF68737D),
    outline = Color(0xFFDCE1E5)
)

private val dark = darkColorScheme(
    primary = Color(0xFFA9CDE3),
    onPrimary = Color(0xFF0B2738),
    background = DarkBase,
    onBackground = Color(0xFFEAF0F4),
    surface = DarkSurface,
    onSurface = Color(0xFFEAF0F4),
    surfaceVariant = Color(0xFF292E35),
    onSurfaceVariant = Color(0xFFB0BBC3),
    outline = Color(0xFF303943)
)

val ChatInputLight = Sky
val ChatInputDark = Color(0xFF292E35)

@Composable
fun CarPriceTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val vazir = FontFamily(
        Font(R.font.vazir_regular, FontWeight.Normal),
        Font(R.font.vazir_medium, FontWeight.Medium),
        Font(R.font.vazir_bold, FontWeight.Bold)
    )
    val base = Typography()
    val type = Typography(
        displayLarge = base.displayLarge.copy(fontFamily = vazir),
        displayMedium = base.displayMedium.copy(fontFamily = vazir),
        displaySmall = base.displaySmall.copy(fontFamily = vazir),
        headlineLarge = base.headlineLarge.copy(fontFamily = vazir),
        headlineMedium = base.headlineMedium.copy(fontFamily = vazir),
        headlineSmall = base.headlineSmall.copy(fontFamily = vazir),
        titleLarge = base.titleLarge.copy(fontFamily = vazir),
        titleMedium = base.titleMedium.copy(fontFamily = vazir),
        titleSmall = base.titleSmall.copy(fontFamily = vazir),
        bodyLarge = base.bodyLarge.copy(fontFamily = vazir),
        bodyMedium = base.bodyMedium.copy(fontFamily = vazir),
        bodySmall = base.bodySmall.copy(fontFamily = vazir),
        labelLarge = base.labelLarge.copy(fontFamily = vazir),
        labelMedium = base.labelMedium.copy(fontFamily = vazir),
        labelSmall = base.labelSmall.copy(fontFamily = vazir)
    )
    MaterialTheme(colorScheme = if (darkTheme) dark else light, typography = type, content = content)
}
