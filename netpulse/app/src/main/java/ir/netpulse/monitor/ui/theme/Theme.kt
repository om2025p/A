package ir.netpulse.monitor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ir.netpulse.monitor.R

val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn, FontWeight.Normal),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF5EEAD4),
    onPrimary = Color(0xFF04211D),
    primaryContainer = Color(0xFF134E4A),
    onPrimaryContainer = Color(0xFFB8FFF4),
    secondary = Color(0xFF818CF8),
    tertiary = Color(0xFFFBBF24),
    background = Color(0xFF0A0F1A),
    onBackground = Color(0xFFE6EAF2),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFE6EAF2),
    surfaceVariant = Color(0xFF1B2436),
    onSurfaceVariant = Color(0xFF9AA7C7),
    error = Color(0xFFF87171),
)

private val Light = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF042F2E),
    secondary = Color(0xFF4F46E5),
    tertiary = Color(0xFFB45309),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF101827),
    surface = Color.White,
    onSurface = Color(0xFF101827),
    surfaceVariant = Color(0xFFEDF1F8),
    onSurfaceVariant = Color(0xFF4A5568),
)

private fun typography(): Typography = Typography(
    displaySmall = TextStyle(fontFamily = Vazirmatn, fontWeight = FontWeight.Bold, fontSize = 30.sp),
    headlineMedium = TextStyle(fontFamily = Vazirmatn, fontWeight = FontWeight.Bold, fontSize = 22.sp),
    titleLarge = TextStyle(fontFamily = Vazirmatn, fontWeight = FontWeight.Bold, fontSize = 18.sp),
    titleMedium = TextStyle(fontFamily = Vazirmatn, fontWeight = FontWeight.Bold, fontSize = 15.sp),
    bodyLarge = TextStyle(fontFamily = Vazirmatn, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = Vazirmatn, fontSize = 13.5.sp),
    bodySmall = TextStyle(fontFamily = Vazirmatn, fontSize = 12.sp),
    labelLarge = TextStyle(fontFamily = Vazirmatn, fontWeight = FontWeight.Bold, fontSize = 13.sp),
)

@Composable
fun NetPulseTheme(themeMode: String = "system", content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = typography(),
        content = content,
    )
}
