package it.mauronofrio.modwatch.update

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
import android.util.Log
import it.mauronofrio.modwatch.core.crc32
import it.mauronofrio.modwatch.core.crcQuery
import it.mauronofrio.modwatch.core.writeCommands
import it.mauronofrio.modwatch.core.writeCommandsBase64
import it.mauronofrio.modwatch.link.WatchLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * I lavori lunghi su un orologio (installazione, carattere, lingua): girano finché non finiscono anche se si
 * esce dalla schermata o si ruota il telefono, e uno solo alla volta per orologio (due scritture insieme
 * mescolerebbero i pezzi dei file). Le schermate ne mostrano lo stato.
 */
object WatchJobs {
    /** [kind]: "install", "font", "language", "backup", "restore". [result]: messaggio finale (null mentre lavora). */
    data class Job(val kind: String, val text: String, val progress: Float? = null, val result: String? = null) {
        val running get() = result == null
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _jobs = MutableStateFlow<Map<String, Job>>(emptyMap())
    val jobs: StateFlow<Map<String, Job>> = _jobs

    /**
     * Avvia un lavoro su [address], se non ce n'è già uno. [block] riceve la funzione per l'avanzamento
     * e restituisce il messaggio finale; un errore diventa [failed].
     */
    fun run(address: String, kind: String, text: String, failed: (Throwable) -> String,
            block: suspend (progress: (Float, String) -> Unit) -> String): Boolean {
        if (_jobs.value[address]?.running == true) return false
        _jobs.update { it + (address to Job(kind, text)) }
        scope.launch {
            val r = runCatching { block { p, t -> _jobs.update { m -> m + (address to Job(kind, t, p)) } } }
                .getOrElse { Log.w("WatchJobs", "$kind non riuscito", it); failed(it) }
            _jobs.update { it + (address to Job(kind, text, 1f, r)) }
        }
        return true
    }

    /** Il risultato è stato mostrato. */
    fun dismiss(address: String) = _jobs.update { m -> if (m[address]?.running == false) m - address else m }
}

/**
 * Scrive un file sull'orologio a pezzi da 768 byte (in base64 per i dati binari), con un controllo ogni 8 pezzi
 * (così l'avanzamento è vero e la coda non si allunga) e la verifica finale con il CRC.
 */
suspend fun writeWatchFile(link: WatchLink, name: String, data: ByteArray, binary: Boolean, progress: (Int) -> Unit = {}) {
    val cmds = if (binary) writeCommandsBase64(name, data) else writeCommands(name, data)
    cmds.forEachIndexed { i, c ->
        link.sendInstall(c)
        if (i % 8 == 7) {
            link.ask("1", 30_000) ?: error(tr(R.string.no_response))
            progress(minOf(data.size, (i + 1) * 768))
        }
    }
    val crc = link.ask(crcQuery(name), 30_000)?.toLongOrNull()?.let { it and 0xFFFFFFFFL }
    check(crc == crc32(data)) { tr(R.string.write_failed_x, name) }
    progress(data.size)
}
