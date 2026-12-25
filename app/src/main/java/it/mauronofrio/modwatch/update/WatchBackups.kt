package it.mauronofrio.modwatch.update

import android.content.Context
import android.net.Uri
import it.mauronofrio.modwatch.AppSettings
import it.mauronofrio.modwatch.R
import it.mauronofrio.modwatch.WatchStore
import it.mauronofrio.modwatch.core.BACKUP_LIST_QUERY
import it.mauronofrio.modwatch.core.WatchBackup
import it.mauronofrio.modwatch.core.decodeBackup
import it.mauronofrio.modwatch.core.decodeBase64Reply
import it.mauronofrio.modwatch.core.parseBackupFileList
import it.mauronofrio.modwatch.core.encodeBackup
import it.mauronofrio.modwatch.core.isBackupWatchFile
import it.mauronofrio.modwatch.core.jsString
import it.mauronofrio.modwatch.health.HealthDb
import it.mauronofrio.modwatch.link.WatchLink
import it.mauronofrio.modwatch.tr
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Backup di un orologio in un file scelto dall'utente: impostazioni nell'app, storico di salute e, se è collegato,
 * impostazioni, sveglie, quadranti, lingua e allenamenti salvati sull'orologio. Si ripristina dopo aver
 * reinstallato l'app (o resettato l'orologio) senza ricominciare da zero.
 */
object WatchBackups {
    private const val CHUNK = 1500                  // in base64 sono 2000 caratteri: la risposta sta in una riga

    /** Scrive il backup in [uri]. Restituisce true se ci sono anche i dati dell'orologio. */
    suspend fun export(ctx: Context, address: String, link: WatchLink?, uri: Uri, progress: (String) -> Unit): Boolean {
        val watch = WatchStore.get(ctx, address) ?: error("orologio sconosciuto")
        val health = withContext(Dispatchers.IO) { HealthDb.get(ctx).all(address) }
        val files = LinkedHashMap<String, ByteArray>()
        if (link != null) {
            progress(tr(R.string.backup_reading_watch))
            val names = parseBackupFileList(link.ask(BACKUP_LIST_QUERY) ?: error(tr(R.string.no_response)))
            for (n in names) files[n] = readWatchFile(link, n)
        }
        val b = WatchBackup(LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES).toString(), watch,
            AppSettings.stepGoal(ctx, address), health, files)
        withContext(Dispatchers.IO) {
            (ctx.contentResolver.openOutputStream(uri, "wt") ?: error("file")).use { it.write(encodeBackup(b)) }
        }
        return files.isNotEmpty()
    }

    /** Legge un backup: null se il file non lo è. */
    suspend fun read(ctx: Context, uri: Uri): WatchBackup? = withContext(Dispatchers.IO) {
        runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > 64 * 1024 * 1024) return@runCatching null
                }
                decodeBackup(out.toByteArray())
            }
        }.getOrNull()
    }

    /**
     * Ripristina [b] sull'orologio [address]: impostazioni nell'app e obiettivo, storico di salute (unito a quello attuale)
     * e, con [link], i file sull'orologio, poi ModWatch riparte. Restituisce true se ha scritto anche sull'orologio.
     */
    suspend fun restore(ctx: Context, address: String, b: WatchBackup, link: WatchLink?, progress: (Float, String) -> Unit): Boolean {
        // L'abbinamento resta quello attuale: indirizzo, associazione e collegamento non vengono dal file
        WatchStore.update(ctx) { list ->
            list.map { if (it.address == address) b.watch.copy(address = it.address, associationId = it.associationId, enabled = it.enabled) else it }
        }
        AppSettings.setStepGoal(ctx, address, b.stepGoal)
        withContext(Dispatchers.IO) { HealthDb.get(ctx).put(address, b.health) }
        if (link == null || b.watchFiles.isEmpty()) return false
        val total = b.watchFiles.values.sumOf { it.size }.coerceAtLeast(1)
        var done = 0
        for ((name, data) in b.watchFiles) {
            if (!isBackupWatchFile(name)) continue
            progress(done.toFloat() / total, tr(R.string.backup_writing, name))
            writeWatchFile(link, name, data, binary = true) { progress((done + it).toFloat() / total, tr(R.string.backup_writing, name)) }
            done += data.size
        }
        // ModWatch riparte e rilegge impostazioni, quadranti e lingua
        link.send("""load("modwatch.app.js")""")
        return true
    }

    private suspend fun readWatchFile(link: WatchLink, name: String): ByteArray {
        val f = """require("Storage").read(${jsString(name)}"""
        val size = link.ask("($f)||\"\").length")?.toIntOrNull() ?: error(tr(R.string.no_response))
        val out = java.io.ByteArrayOutputStream()
        var off = 0
        while (off < size) {
            link.fast()
            val js = link.ask("btoa($f,$off,$CHUNK))") ?: error(tr(R.string.no_response))
            val part = decodeBase64Reply(js) ?: error(tr(R.string.no_response))
            if (part.isEmpty()) break
            out.write(part)
            off += part.size
        }
        return out.toByteArray()
    }
}
