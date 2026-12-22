package it.mauronofrio.modwatch.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.mauronofrio.modwatch.AppSettings
import it.mauronofrio.modwatch.core.skyText
import it.mauronofrio.modwatch.weather.WeatherService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** Meteo in Impostazioni: acceso/spento, luogo (posizione o città), ultimo aggiornamento. */
@Composable
fun WeatherSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(AppSettings.weather(ctx)) }
    var place by remember { mutableStateOf(AppSettings.weatherPlace(ctx)) }
    var choosing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val last by WeatherService.last.collectAsStateWithLifecycle()

    fun refresh() = scope.launch {
        busy = true; error = null
        runCatching { WeatherService.update(ctx) }.onFailure { error = "Aggiornamento non riuscito: c'è internet?" }
        busy = false
    }
    fun useLocation() = scope.launch {
        busy = true; error = null
        val p = WeatherService.locate(ctx)
        if (p == null) error = "Posizione non disponibile: è attiva la localizzazione?"
        else { AppSettings.setWeatherPlace(ctx, p.name, p.lat, p.lon, true); place = AppSettings.weatherPlace(ctx); refresh() }
        busy = false
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) useLocation() else error = "Senza il permesso per la posizione, scegli una città."
    }
    // Posizione del telefono: si aggiorna ogni volta che si apre questa schermata
    LaunchedEffect(Unit) { if (on && place?.fromLocation == true) useLocation() else if (on && last == null && place != null) refresh() }

    Section("Meteo") {
        Item("Meteo sull'orologio", if (on) "Tempo di adesso e prossimi giorni, ogni 30 minuti" else "Spento") {
            Switch(on, { on = it; AppSettings.setWeather(ctx, it); if (it) refresh() })
        }
        if (on) {
            Item("Luogo", place?.let { (it.name ?: "Posizione") + if (it.fromLocation) " · posizione del telefono" else "" } ?: "Da scegliere",
                onClick = { choosing = true }) { Chevron() }
            Item(
                "Ultimo aggiornamento",
                when {
                    busy -> "Aggiorno…"
                    error != null -> error
                    last != null -> last!!.let { "${it.weather.temp.roundToInt()}° · ${skyText(it.weather.code)} · alle " +
                        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it.at)) }
                    place == null -> "Scegli prima il luogo"
                    else -> "Tocca per aggiornare"
                },
                onClick = if (place != null && !busy) ({ refresh() }) else null
            )
        }
    }

    if (choosing) {
        var query by remember { mutableStateOf("") }
        var results by remember { mutableStateOf(emptyList<WeatherService.Place>()) }
        LaunchedEffect(query) {
            if (query.trim().length < 2) { results = emptyList(); return@LaunchedEffect }
            delay(400)                                  // si cerca quando si smette di scrivere
            results = runCatching { WeatherService.search(query.trim()) }.getOrDefault(emptyList())
        }
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("Luogo del meteo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        choosing = false
                        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) useLocation()
                        else locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }, modifier = Modifier.fillMaxWidth()) { Text("Usa la posizione del telefono") }
                    OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Cerca una città") }, modifier = Modifier.fillMaxWidth())
                    results.forEach { p ->
                        Column(Modifier.fillMaxWidth().clickable {
                            AppSettings.setWeatherPlace(ctx, p.name, p.lat, p.lon, false)
                            place = AppSettings.weatherPlace(ctx); choosing = false; refresh()
                        }.padding(vertical = 6.dp)) {
                            Text(p.name, style = MaterialTheme.typography.bodyLarge)
                            if (p.detail.isNotBlank()) Text(p.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = false }) { Text("Chiudi") } }
        )
    }
}
