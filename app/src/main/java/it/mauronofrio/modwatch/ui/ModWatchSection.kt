package it.mauronofrio.modwatch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import it.mauronofrio.modwatch.core.isNewer
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.update.Installer
import it.mauronofrio.modwatch.update.Updater
import kotlinx.coroutines.launch

/** ModWatch sull'orologio: versione installata, ultima pubblicata su GitHub, installazione. */
@Composable
fun ModWatchSection(address: String, installed: String?, connected: Boolean) {
    val scope = rememberCoroutineScope()
    var available by remember { mutableStateOf<Updater.Available?>(null) }
    var checkError by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(true) }
    var progress by remember { mutableStateOf<Pair<Float, String>?>(null) }
    var result by remember { mutableStateOf<String?>(null) }

    fun check() = scope.launch {
        checking = true; checkError = null
        runCatching { Updater.latest() }.onSuccess { available = it }.onFailure { checkError = "Impossibile controllare: c'è internet?" }
        checking = false
    }
    LaunchedEffect(Unit) { check() }

    val latest = available?.release?.version
    val newer = latest != null && isNewer(latest, installed)

    Section("ModWatch") {
        Item("Versione installata", installed ?: if (connected) "Non installato" else "Si vede quando è collegato")
        Item(
            "Ultima versione",
            when {
                checking -> "Controllo su GitHub…"
                checkError != null -> checkError
                newer && installed == null -> "$latest · da installare"
                newer -> "$latest · disponibile"
                else -> "$latest · già aggiornato"
            },
            onClick = if (checkError != null) ({ check() }) else null
        ) {
            if (newer && connected) Button(onClick = {
                val a = available ?: return@Button
                val link = WatchHub.links[address] ?: return@Button
                scope.launch {
                    result = runCatching {
                        progress = 0f to "Scarico da GitHub"
                        val files = Updater.download(a) { p -> progress = p * 0.1f to "Scarico da GitHub" }
                        Installer.install(link, files, a.release.start) { p, t -> progress = 0.1f + p * 0.9f to t }
                        "ModWatch ${a.release.version} installato."
                    }.getOrElse { android.util.Log.e("Installer", "Installazione non riuscita", it); "Installazione non riuscita: ${it.message ?: "errore"}. Riprova vicino all'orologio." }
                    progress = null
                }
            }) { Text(if (installed == null) "Installa" else "Aggiorna") }
        }
    }

    progress?.let { (p, text) ->
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text("Installo ModWatch ${latest ?: ""}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Tieni l'orologio vicino al telefono.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {}
        )
    }
    result?.let { r ->
        AlertDialog(
            onDismissRequest = { result = null },
            title = { Text("ModWatch") },
            text = { Text(r) },
            confirmButton = { TextButton(onClick = { result = null }) { Text("OK") } }
        )
    }
}
