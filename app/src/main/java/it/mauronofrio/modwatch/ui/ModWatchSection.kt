package it.mauronofrio.modwatch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.mauronofrio.modwatch.core.isNewer
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.update.Installer
import it.mauronofrio.modwatch.update.Updater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import it.mauronofrio.modwatch.core.requestStatus
import java.text.DateFormat
import java.util.Date

/** C'è una versione di ModWatch più recente di quella installata? (null se non si sa ancora) */
fun updateFor(installed: String?, check: Updater.Check): String? =
    (check as? Updater.Check.Found)?.available?.release?.version?.takeIf { isNewer(it, installed) }

/** ModWatch sull'orologio: versione installata e, se c'è, il pulsante per aggiornare. */
@Composable
fun ModWatchSection(address: String, installed: String?, connected: Boolean) {
    val scope = rememberCoroutineScope()
    val check by Updater.check.collectAsStateWithLifecycle()
    var progress by remember { mutableStateOf<Pair<Float, String>?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    var verifying by remember { mutableStateOf(false) }
    var verifiedAt by remember { mutableStateOf<Long?>(null) }
    // Tocco sulla voce: si richiede la versione all'orologio e si ricontrolla subito su GitHub
    fun verify() = scope.launch {
        verifying = true
        WatchHub.sendTo(address, requestStatus())
        Updater.refresh(force = true)
        delay(800)                               // la risposta dell'orologio arriva intanto
        verifying = false
        verifiedAt = System.currentTimeMillis()
    }
    LaunchedEffect(Unit) { Updater.refresh() }

    val update = updateFor(installed, check)
    Section("Mauro ModWatch") {
        Item(
            if (installed != null) "Mauro ModWatch $installed" else "Mauro ModWatch",
            when {
                verifying -> "Verifico…"
                installed == null && !connected -> "La versione si vede quando l'orologio è collegato"
                update != null && installed == null -> "Non installato · ultima versione $update"
                update != null -> "Aggiornamento disponibile: $update"
                check is Updater.Check.Checking -> "Controllo gli aggiornamenti…"
                check is Updater.Check.Failed -> "Impossibile controllare gli aggiornamenti: tocca per riprovare"
                else -> "Aggiornato"
            } + (verifiedAt?.takeIf { !verifying }?.let { " · verificato alle " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)) } ?: ""),
            onClick = { if (!verifying) verify() }
        ) { if (verifying) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
        val a = (check as? Updater.Check.Found)?.available
        if (update != null && a != null && connected) Button(
            onClick = {
                val link = WatchHub.links[address] ?: return@Button
                scope.launch {
                    result = runCatching {
                        progress = 0f to "Scarico da GitHub"
                        val files = Updater.download(a) { p -> progress = p * 0.1f to "Scarico da GitHub" }
                        Installer.install(link, files, a.release.start) { p, t -> progress = 0.1f + p * 0.9f to t }
                        "Mauro ModWatch ${a.release.version} installato."
                    }.getOrElse {
                        android.util.Log.e("Installer", "Installazione non riuscita", it)
                        "Installazione non riuscita: ${it.message ?: "errore"}. L'orologio è ripartito con la versione di prima: riprova vicino al telefono."
                    }
                    progress = null
                }
            },
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 14.dp)
        ) { Text(if (installed == null) "Installa Mauro ModWatch $update" else "Aggiorna a $update") }
    }

    progress?.let { (p, text) ->
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text("Installo Mauro ModWatch ${update ?: ""}") },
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
            title = { Text("Mauro ModWatch") },
            text = { Text(r) },
            confirmButton = { TextButton(onClick = { result = null }) { Text("OK") } }
        )
    }
}
