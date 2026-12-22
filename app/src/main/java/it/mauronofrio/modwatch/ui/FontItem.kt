package it.mauronofrio.modwatch.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import it.mauronofrio.modwatch.core.FontFile
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.update.FontSetter
import kotlinx.coroutines.launch

private const val DEFAULT = "Di serie"

/** Mauro ModWatch > Carattere: quello attuale e, toccando, l'elenco per cambiarlo. */
@Composable
fun FontItem(address: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var fonts by remember { mutableStateOf<List<FontFile>?>(null) }
    var current by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching {
            fonts = FontSetter.fonts()
            current = WatchHub.links[address]?.let { FontSetter.current(it) }
        }.onFailure { status = it.message }
    }
    val list = fonts
    // Una versione di ModWatch senza font: la voce non serve
    if (list != null && list.isEmpty()) return
    val name = if (current == "") DEFAULT else list?.firstOrNull { it.id == current }?.name ?: current

    Item("Carattere", status ?: name ?: "Leggo il carattere dell'orologio…",
        onClick = if (list != null && current != null && !busy) ({ choosing = true }) else null) { if (list != null && !busy) Chevron() }

    if (choosing && list != null) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text("Carattere dell'orologio") },
        text = {
            Column {
                (listOf<FontFile?>(null) + list).forEach { f ->
                    val id = f?.id ?: ""
                    Row(Modifier.fillMaxWidth().clickable {
                        choosing = false
                        if (id == current) return@clickable
                        val link = WatchHub.links[address] ?: return@clickable
                        busy = true
                        scope.launch {
                            val label = f?.name ?: DEFAULT
                            status = "Scrivo $label sull'orologio…"
                            status = runCatching {
                                FontSetter.set(ctx, link, f) { p -> status = "Scrivo $label sull'orologio… ${(p * 100).toInt()}%" }
                                current = id; null
                            }.getOrElse { "Non riuscito: avvicina l'orologio e riprova" }
                            busy = false
                        }
                    }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = id == current, onClick = null)
                        Text(f?.name ?: DEFAULT, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text("Chiudi") } }
    )
}
