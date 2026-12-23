package it.mauronofrio.modwatch.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Tavolozza "ambra e inchiostro": tutti i colori dell'app stanno qui.
// Tema chiaro e scuro seguono quello del telefono.
private val Light = lightColorScheme(
    primary = Color(0xFFA65A00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE2BF),
    onPrimaryContainer = Color(0xFF3A1F00),
    secondary = Color(0xFF00796B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE2BF),
    onSecondaryContainer = Color(0xFF3A1F00),
    background = Color(0xFFF8F5F0),
    onBackground = Color(0xFF1E1911),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1E1911),
    surfaceVariant = Color(0xFFEDE6DC),
    onSurfaceVariant = Color(0xFF5E5446),
    outline = Color(0xFF9A8F80),
    error = Color(0xFFB3261E),
    // Finestre di dialogo e menu: nei toni della carta, non nel grigio-lilla di serie
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF7F1),
    surfaceContainer = Color(0xFFF6F0E7),
    surfaceContainerHigh = Color(0xFFF1E9DD),
    surfaceContainerHighest = Color(0xFFEDE6DC),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB547),
    onPrimary = Color(0xFF3A2100),
    primaryContainer = Color(0xFF3A2A12),
    onPrimaryContainer = Color(0xFFFFDDB0),
    secondary = Color(0xFF4DD0C0),
    onSecondary = Color(0xFF003731),
    secondaryContainer = Color(0xFF4A3516),
    onSecondaryContainer = Color(0xFFFFDDB0),
    background = Color(0xFF14110D),
    onBackground = Color(0xFFEFE7DC),
    surface = Color(0xFF1F1A14),
    onSurface = Color(0xFFEFE7DC),
    surfaceVariant = Color(0xFF2C251C),
    onSurfaceVariant = Color(0xFFBCAF9C),
    outline = Color(0xFF7E7262),
    error = Color(0xFFFFB4AB),
    // Finestre di dialogo e menu: nei toni dell'inchiostro caldo, non nel grigio-blu di serie
    surfaceContainerLowest = Color(0xFF100D0A),
    surfaceContainerLow = Color(0xFF1A1611),
    surfaceContainer = Color(0xFF221C15),
    surfaceContainerHigh = Color(0xFF2A2219),
    surfaceContainerHighest = Color(0xFF332A1F),
)

@Composable
fun ModWatchTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
