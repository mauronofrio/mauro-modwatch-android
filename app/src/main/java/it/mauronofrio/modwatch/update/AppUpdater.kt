package it.mauronofrio.modwatch.update

import android.content.Context
import android.content.pm.ApplicationInfo
import it.mauronofrio.modwatch.core.APP_LATEST_RELEASE
import it.mauronofrio.modwatch.core.isNewerVersion
import it.mauronofrio.modwatch.core.parseLatestRelease
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * Aggiornamenti dell'app dalle Releases di GitHub: un controllo per apertura dell'app (per processo).
 * Nessun aggiornamento e qualsiasi errore (niente rete, limite delle richieste, nessuna versione) danno null:
 * è una cortesia, mai un errore da mostrare. Le versioni di sviluppo non controllano.
 */
object AppUpdater {
    data class Available(val latest: String, val current: String, val downloadUrl: String, val notesUrl: String)

    private val _update = MutableStateFlow<Available?>(null)
    val update: StateFlow<Available?> = _update
    private var checked = false
    /** La finestra si apre da sola una volta per processo; poi resta l'icona. */
    var offered = false

    suspend fun checkOnce(ctx: Context) {
        if (checked) return
        checked = true
        if (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) return
        _update.value = runCatching { check(ctx) }.getOrNull()
    }

    private suspend fun check(ctx: Context): Available? = withContext(Dispatchers.IO) {
        val current = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: return@withContext null
        val c = URL(APP_LATEST_RELEASE).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (c.responseCode != 200) return@withContext null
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
