package it.mauronofrio.modwatch.ui

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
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
import it.mauronofrio.modwatch.core.LanguageTable
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.update.LanguageSetter
import it.mauronofrio.modwatch.update.WatchJobs
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

/** Orologio > Lingua: quella attuale e, toccando, l'elenco per cambiarla. */
@Composable
fun LanguageItem(address: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var table by remember { mutableStateOf<LanguageTable?>(null) }
    var current by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var choosing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching {
            table = LanguageSetter.table(ctx)
            current = WatchHub.links[address]?.let { LanguageSetter.current(it) }
        }.onFailure { status = it.message }
    }
    val job = WatchJobs.jobs.collectAsStateWithLifecycle().value[address]?.takeIf { it.kind == "language" }
    LaunchedEffect(job?.result) {
        if (job?.result != null) {
            current = runCatching { WatchHub.links[address]?.let { LanguageSetter.current(it) } }.getOrNull() ?: current
            status = job.result.takeIf { it.isNotEmpty() }
            WatchJobs.dismiss(address)
        }
    }
    if (job?.running == true) status = job.text
    val name = table?.languages?.firstOrNull { it.id == current }?.name

    Item(tr(R.string.language), status ?: name ?: tr(R.string.language_reading),
        onClick = if (table != null && current != null && job?.running != true) ({ choosing = true }) else null) { if (table != null) Chevron() }

    val t = table
    if (choosing && t != null) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text(tr(R.string.language_title)) },
        text = {
            Column {
                t.languages.forEach { l ->
                    Row(Modifier.fillMaxWidth().clickable {
                        choosing = false
                        if (l.id == current) return@clickable
                        val link = WatchHub.links[address] ?: return@clickable
                        // Un lavoro alla volta per orologio: due cambi di lingua insieme rovinerebbero il file
                        WatchJobs.run(address, "language", tr(R.string.changing_to, l.name), { tr(R.string.failed_move_closer) }) {
                            LanguageSetter.set(link, t, l.id); ""
                        }
                    }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = l.id == current, onClick = null)
                        Text(l.name, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text(tr(R.string.close)) } }
    )
}
