package io.github.sadashi.narou.reader.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF2B5F8A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2E4F7),
    onPrimaryContainer = Color(0xFF0A2A43),
    secondary = Color(0xFF536070),
    onSecondary = Color.White,
    background = Color(0xFFFAF9F6),
    surface = Color(0xFFFAF9F6),
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9AC9F5),
    onPrimary = Color(0xFF003355),
    primaryContainer = Color(0xFF13486F),
    onPrimaryContainer = Color(0xFFD2E4F7),
    secondary = Color(0xFFBBC7D6),
    onSecondary = Color(0xFF263240),
    background = Color(0xFF141517),
    surface = Color(0xFF141517),
    onBackground = Color(0xFFE6E1E5),
    onSurface = Color(0xFFE6E1E5),
)

@Composable
fun NarouReaderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
