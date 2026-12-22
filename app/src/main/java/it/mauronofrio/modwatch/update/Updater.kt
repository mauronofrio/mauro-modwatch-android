package it.mauronofrio.modwatch.update

import it.mauronofrio.modwatch.core.Release
import it.mauronofrio.modwatch.core.parseManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Le versioni pubblicate di ModWatch su GitHub (Releases di mauronofrio/mauro-modwatch). */
object Updater {
    private const val LATEST = "https://api.github.com/repos/mauronofrio/mauro-modwatch/releases/latest"

    /** L'ultima versione e gli indirizzi dei suoi file. */
    class Available(val release: Release, val urls: Map<String, String>)

    /** Risultato dell'ultimo controllo, per tutta l'app (elenco degli orologi e schede). */
    sealed interface Check {
        data object Checking : Check
        data class Found(val available: Available) : Check
        data object Failed : Check
    }
    private val _check = MutableStateFlow<Check>(Check.Checking)
    val check: StateFlow<Check> = _check
    private var checkedAt = 0L

    /** Controlla l'ultima versione, al massimo una volta l'ora (o subito con [force]). */
    suspend fun refresh(force: Boolean = false) {
        if (!force && _check.value is Check.Found && System.currentTimeMillis() - checkedAt < 3_600_000) return
        _check.value = Check.Checking
        _check.value = runCatching { Check.Found(latest()) }.getOrElse { Check.Failed }
        checkedAt = System.currentTimeMillis()
    }

    suspend fun latest(): Available = withContext(Dispatchers.IO) {
        val assets = JSONObject(String(get(LATEST))).getJSONArray("assets")
        val urls = (0 until assets.length()).associate { i ->
            assets.getJSONObject(i).let { it.getString("name") to it.getString("browser_download_url") }
        }
        val manifest = urls["modwatch-release.json"] ?: error("La versione pubblicata non ha il file modwatch-release.json")
        val release = parseManifest(String(get(manifest))) ?: error("modwatch-release.json non valido")
        Available(release, urls)
    }

    /** Scarica i file e li verifica uno per uno (dimensione e impronta SHA-256). */
    suspend fun download(a: Available, progress: (Float) -> Unit): Map<String, ByteArray> = withContext(Dispatchers.IO) {
        val out = LinkedHashMap<String, ByteArray>()
        a.release.files.forEachIndexed { i, f ->
            val url = a.urls[f.name] ?: error("Manca il file ${f.name}")
            val data = get(url)
            val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
            check(data.size == f.size && sha == f.sha256) { "${f.name}: file scaricato diverso da quello pubblicato" }
            out[f.name] = data
            progress((i + 1f) / a.release.files.size)
        }
        out
    }

    /**
     * L'editor dei quadranti di questa versione, scaricato una volta e verificato (dimensione e SHA-256):
     * la cartella con index.html, o null se la versione pubblicata non ha l'editor.
     */
    suspend fun editor(ctx: android.content.Context, a: Available): java.io.File? = withContext(Dispatchers.IO) {
        val files = a.release.editor
        if (files.isEmpty()) return@withContext null
        val dir = java.io.File(ctx.filesDir, "editor/${a.release.version}")
        if (files.all { java.io.File(dir, it.name).length() == it.size.toLong() }) return@withContext dir
        dir.mkdirs()
        for (f in files) {
            val data = get(a.urls[f.asset] ?: error("Manca il file ${f.asset}"))
            val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
            check(data.size == f.size && sha == f.sha256) { "${f.name}: file scaricato diverso da quello pubblicato" }
            java.io.File(dir, f.name).writeBytes(data)
        }
        dir
    }

    /** Il pacchetto di un font, scaricato una volta e verificato (dimensione e SHA-256). */
    suspend fun font(ctx: android.content.Context, a: Available, f: it.mauronofrio.modwatch.core.FontFile): ByteArray = withContext(Dispatchers.IO) {
        val file = java.io.File(ctx.filesDir, "fonts/${f.sha256}.bin")
        if (file.length() == f.size.toLong()) return@withContext file.readBytes()
        val data = get(a.urls[f.asset] ?: error("Manca il file ${f.asset}"))
        val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        check(data.size == f.size && sha == f.sha256) { "${f.name}: file scaricato diverso da quello pubblicato" }
        file.parentFile?.mkdirs()
        file.writeBytes(data)
        data
    }

    private fun get(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream")
        c.instanceFollowRedirects = true
        try {
            check(c.responseCode == 200) { "GitHub ha risposto ${c.responseCode}" }
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }
}
