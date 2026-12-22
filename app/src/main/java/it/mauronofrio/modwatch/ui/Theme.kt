package it.mauronofrio.modwatch.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Tavolozza dell'app: tutti i colori stanno qui. Tema chiaro e scuro seguono quello del telefono.
private val Light = lightColorScheme(
    primary = Color(0xFF00788A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCBF2F7),
    onPrimaryContainer = Color(0xFF00313A),
    secondary = Color(0xFFB26A00),
    background = Color(0xFFF4F7F8),
    onBackground = Color(0xFF111A1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111A1F),
    surfaceVariant = Color(0xFFE3EAEC),
    onSurfaceVariant = Color(0xFF46555B),
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF3FE0F0),
    onPrimary = Color(0xFF00363F),
    primaryContainer = Color(0xFF0F3C45),
    onPrimaryContainer = Color(0xFFB9F4FA),
    secondary = Color(0xFFFFB74D),
    background = Color(0xFF0D1418),
    onBackground = Color(0xFFE2EAED),
    surface = Color(0xFF151F24),
    onSurface = Color(0xFFE2EAED),
    surfaceVariant = Color(0xFF223038),
    onSurfaceVariant = Color(0xFFA9B8BE),
    error = Color(0xFFFFB4AB),
)

@Composable
fun ModWatchTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
