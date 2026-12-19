package app.kitsugram.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Accent = Color(0xFFE8590C)

private val LightColors = lightColorScheme(primary = Accent)
private val DarkColors = darkColorScheme(primary = Color(0xFFFF8A4C))

/** Stage 1 theme: follows the system. Custom accent and manual switch arrive in stage 5. */
@Composable
fun KitsuTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
