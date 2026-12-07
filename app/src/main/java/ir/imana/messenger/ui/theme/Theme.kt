package ir.imana.messenger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = ImanaGreen,
    onPrimary = Color(0xFF04140F),
    primaryContainer = ImanaGreenDark,
    onPrimaryContainer = Color(0xFFDFFFF4),
    secondary = ImanaTeal,
    onSecondary = Color(0xFF04140F),
    background = ImanaInk,
    onBackground = ImanaText,
    surface = ImanaSurface,
    onSurface = ImanaText,
    surfaceVariant = ImanaSurfaceAlt,
    onSurfaceVariant = ImanaTextDim,
    outline = ImanaOutline,
    error = ImanaError,
)

private val LightColors = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC9F2E6),
    onPrimaryContainer = Color(0xFF00281F),
    secondary = Color(0xFF1FA98F),
    onSecondary = Color.White,
    background = LightBg,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceAlt,
    onSurfaceVariant = LightTextDim,
    outline = LightOutline,
    error = Color(0xFFB3261E),
)

@Composable
fun ImanaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = ImanaTypography,
        content = content,
    )
}
