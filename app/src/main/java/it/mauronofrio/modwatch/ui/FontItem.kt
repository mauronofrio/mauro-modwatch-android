package it.mauronofrio.modwatch.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import it.mauronofrio.modwatch.update.UserFonts
import it.mauronofrio.modwatch.update.WatchJobs
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

private const val DEFAULT = "Di serie"

/** Una scelta dell'elenco: di serie, pubblicato o caricato dall'utente. */
private class Choice(val id: String, val name: String, val official: FontFile? = null, val user: UserFonts.Font? = null)

/**
 * Mauro ModWatch > Carattere: quello attuale e, toccando, l'elenco per cambiarlo. Oltre ai font pubblicati,
 * se ne può caricare uno dal telefono (TTF/OTF o pacchetto .bin): resta solo su questo telefono.
 */
@Composable
fun FontItem(address: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var official by remember { mutableStateOf<List<FontFile>>(emptyList()) }
    var user by remember { mutableStateOf(UserFonts.list(ctx)) }
    var current by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<UserFonts.Font?>(null) }
    LaunchedEffect(Unit) {
        official = runCatching { FontSetter.fonts() }.getOrDefault(emptyList())
        current = runCatching { WatchHub.links[address]?.let { FontSetter.current(it) } }.getOrNull()
        if (current == null) status = "Impossibile leggere il carattere dell'orologio"
    }
    val choices = listOf(Choice("", DEFAULT)) + official.map { Choice(it.id, it.name, official = it) } +
        user.map { Choice(it.id, it.name, user = it) }

    // La scrittura continua anche uscendo dalla schermata (WatchJobs); qui se ne mostra lo stato
    val job = WatchJobs.jobs.collectAsStateWithLifecycle().value[address]?.takeIf { it.kind == "font" }
    LaunchedEffect(job?.result) {
        if (job?.result != null) {
            current = runCatching { WatchHub.links[address]?.let { FontSetter.current(it) } }.getOrNull() ?: current
            status = job.result.takeIf { it.isNotEmpty() }
            WatchJobs.dismiss(address)
        }
    }
    busy = job?.running == true
    if (busy) status = job?.text

    fun apply(c: Choice) {
        val link = WatchHub.links[address] ?: return
        val app = ctx.applicationContext
        WatchJobs.run(address, "font", "Scrivo ${c.name} sull'orologio…", { "Non riuscito: avvicina l'orologio e riprova" }) { progress ->
            val pack = c.official?.let { FontSetter.download(app, it) } ?: c.user?.file?.readBytes()
            FontSetter.set(link, pack) { p -> progress(p, "Scrivo ${c.name} sull'orologio… ${(p * 100).toInt()}%") }
            ""
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = "Preparo il font…"
            runCatching { UserFonts.add(ctx, uri) }
                .onSuccess { f -> user = UserFonts.list(ctx); apply(Choice(f.id, f.name, user = f)) }
                .onFailure { status = "Font non valido: scegli un file TTF, OTF o .bin" }
        }
    }

    val name = choices.firstOrNull { it.id == current }?.name ?: current
    Item("Carattere", status ?: name ?: "Leggo il carattere dell'orologio…",
        onClick = if (current != null && !busy) ({ choosing = true }) else null) { if (current != null && !busy) Chevron() }

    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text("Carattere dell'orologio") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                choices.forEach { c ->
                    Row(Modifier.fillMaxWidth().clickable {
                        choosing = false
                        if (c.id != current) apply(c)
                    }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = c.id == current, onClick = null)
                        Text(c.name, modifier = Modifier.padding(start = 12.dp).weight(1f))
                        if (c.user != null && c.id != current) TextButton(onClick = { choosing = false; removing = c.user }) { Text("Togli") }
                    }
                }
                Text("Carica un font dal telefono…", color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().clickable { choosing = false; pick.launch(arrayOf("*/*")) }.padding(vertical = 12.dp))
                Text("TTF, OTF o pacchetto .bin: resta solo su questo telefono.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text("Chiudi") } }
    )

    removing?.let { f ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Togliere ${f.name}?") },
            text = { Text("Il font si toglie dall'elenco di questo telefono. Per riaverlo va caricato di nuovo.") },
            confirmButton = { TextButton(onClick = { UserFonts.remove(ctx, f); user = UserFonts.list(ctx); removing = null }) { Text("Togli") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Annulla") } }
        )
    }
}
