package it.mauronofrio.modwatch.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.mauronofrio.modwatch.R
import it.mauronofrio.modwatch.WatchStore
import it.mauronofrio.modwatch.core.WatchBackup
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.update.WatchBackups
import it.mauronofrio.modwatch.update.WatchJobs
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

/**
 * Backup dell'orologio: esporta in un file scelto dall'utente, o ripristina da un file esportato prima.
 * Con l'orologio collegato comprende anche impostazioni, sveglie e quadranti salvati sull'orologio.
 */
@Composable
fun BackupSection(address: String, connected: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Esito di ciascuna voce, sotto la voce che l'ha prodotto
    var saved by remember { mutableStateOf<String?>(null) }
    var restored by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<WatchBackup?>(null) }
    val job = WatchJobs.jobs.collectAsStateWithLifecycle().value[address]?.takeIf { it.kind == "backup" || it.kind == "restore" }
    LaunchedEffect(job?.result) {
        if (job?.result != null) {
            val r = job.result.takeIf { it.isNotEmpty() }
            if (job.kind == "restore") restored = r else saved = r
            WatchJobs.dismiss(address)
        }
    }
    val busy = job?.running == true
    val link = { if (connected) WatchHub.links[address] else null }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) WatchJobs.run(address, "backup", tr(R.string.backup_saving), { tr(R.string.failed_move_closer) }) { p ->
            val withWatch = WatchBackups.export(ctx, address, link(), uri) { p(0f, it) }
            if (withWatch) tr(R.string.backup_saved) else tr(R.string.backup_saved_no_watch)
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            pending = WatchBackups.read(ctx, uri)
            restored = if (pending == null) tr(R.string.backup_invalid) else null
        }
    }

    Section(tr(R.string.backup)) {
        Item(tr(R.string.backup_export), if (busy && job?.kind == "backup") job.text else saved ?: tr(R.string.backup_export_sub),
            onClick = if (busy) null else ({
                val name = (WatchStore.get(ctx, address)?.name ?: "orologio").replace(Regex("[^A-Za-z0-9_-]+"), "-")
                create.launch("mauro-modwatch-$name-${LocalDate.now()}.zip")
            })) { if (!busy) Chevron() }
        Item(tr(R.string.backup_restore), if (busy && job?.kind == "restore") job.text else restored ?: tr(R.string.backup_restore_sub),
            onClick = if (busy) null else ({ open.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) })) { if (!busy) Chevron() }
    }

    pending?.let { b ->
        val date = runCatching { LocalDateTime.parse(b.created).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)) }
            .getOrDefault(b.created)
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(tr(R.string.backup_restore_q, date)) },
            text = { Text(tr(R.string.backup_restore_text)) },
            confirmButton = { TextButton(onClick = {
                pending = null
                WatchJobs.run(address, "restore", tr(R.string.backup_restoring), { tr(R.string.failed_move_closer) }) { p ->
                    val withWatch = WatchBackups.restore(ctx, address, b, link()) { f, t -> p(f, t) }
                    if (withWatch || b.watchFiles.isEmpty()) tr(R.string.backup_restored) else tr(R.string.backup_restored_no_watch)
                }
            }) { Text(tr(R.string.backup_restore_do)) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(tr(R.string.cancel)) } },
        )
    }
}
