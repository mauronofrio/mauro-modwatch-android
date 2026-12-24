package it.mauronofrio.modwatch.update

import android.content.Context
import android.content.pm.ApplicationInfo
import it.mauronofrio.modwatch.core.APP_LATEST_RELEASE
import it.mauronofrio.modwatch.core.isNewerVersion
import it.mauronofrio.modwatch.core.parseLatestRelease
import it.mauronofrio.modwatch.core.updateCheckDue
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * Aggiornamenti dell'app dalle Releases di GitHub: aprendo l'app, al massimo ogni 6 ore (updateCheckDue).
 * Nessun aggiornamento e qualsiasi errore (niente rete, limite delle richieste, nessuna versione) non mostrano niente:
 * è una cortesia, mai un errore da mostrare. Le versioni di sviluppo non controllano.
 */
object AppUpdater {
    data class Available(val latest: String, val current: String, val downloadUrl: String, val notesUrl: String)

    private val _update = MutableStateFlow<Available?>(null)
    val update: StateFlow<Available?> = _update
    private var lastOk: Long? = null
    private var lastTry: Long? = null
    /** La versione già proposta: la finestra si apre da sola una volta per versione (e per processo); poi resta l'icona. */
    var offered: String? = null

    /** Da chiamare ogni volta che l'app torna in primo piano. */
    suspend fun refresh(ctx: Context) {
        if (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) return
        val now = System.currentTimeMillis()
        if (!updateCheckDue(now, lastOk, lastTry)) return
        lastTry = now
        // Un controllo fallito non fa sparire un aggiornamento già trovato
        runCatching { check(ctx) }.onSuccess { _update.value = it; lastOk = now }
    }

    /** null: nessun aggiornamento. Un errore (rete, GitHub) è un'eccezione: si riprova. */
    private suspend fun check(ctx: Context): Available? = withContext(Dispatchers.IO) {
        val current = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: return@withContext null
        val c = URL(APP_LATEST_RELEASE).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            check(c.responseCode == 200 || c.responseCode == 404) { "GitHub: ${c.responseCode}" }
            if (c.responseCode == 404) return@withContext null      // nessuna versione pubblicata
            // Al massimo 1 MB: la risposta vera è di pochi KB
            val body = c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > 1_000_000) return@withContext null
                }
                out.toString(Charsets.UTF_8.name())
            }
            val r = parseLatestRelease(body) ?: return@withContext null
            if (r.downloadUrl.isEmpty() || !isNewerVersion(current, r.version)) return@withContext null
            Available(r.version.removePrefix("v").removePrefix("V"), current, r.downloadUrl, r.notesUrl)
        } finally {
            c.disconnect()
        }
    }
}
