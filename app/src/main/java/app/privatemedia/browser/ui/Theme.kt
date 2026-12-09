package app.privatemedia.browser.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PmbColors = darkColorScheme(
    primary = Color(0xFFFF5C7A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1220),
    onPrimaryContainer = Color(0xFFFFD9E1),
    background = Color(0xFF0B0B0F),
    onBackground = Color(0xFFECECF1),
    surface = Color(0xFF14141B),
    onSurface = Color(0xFFECECF1),
    surfaceVariant = Color(0xFF1E1E28),
    onSurfaceVariant = Color(0xFFB8B8C6),
    outline = Color(0xFF2C2C38),
    error = Color(0xFFFF6B6B),
)

@Composable
fun PmbTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PmbColors, content = content)
}
