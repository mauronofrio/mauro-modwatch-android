package it.mauronofrio.modwatch.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

// Aggiornamenti dell'app: si distribuisce come APK dalle Releases di GitHub, non da uno store.
// Senza questo controllo chi l'ha installata una volta non saprebbe mai che c'è una versione nuova.

/** Tutte le versioni con le loro note: quando una versione non ha la sua pagina. */
const val APP_RELEASES_PAGE = "https://github.com/mauronofrio/mauro-modwatch-android/releases"
/** API pubblica, senza account (60 richieste l'ora per indirizzo: una ogni 6 ore basta e avanza). */
const val APP_LATEST_RELEASE = "https://api.github.com/repos/mauronofrio/mauro-modwatch-android/releases/latest"

private const val CHECK_AGAIN_MS = 6 * 3_600_000L
private const val RETRY_MS = 2 * 60_000L

/**
 * È ora di controllare? Ogni 6 ore dopo un controllo riuscito ([lastOk]), dopo 2 minuti se non è riuscito ([lastTry]):
 * il servizio tiene viva l'app per giorni, quindi "una volta per avvio" non basterebbe.
 */
fun updateCheckDue(now: Long, lastOk: Long?, lastTry: Long?): Boolean {
    fun recent(t: Long?, ms: Long) = t != null && now - t in 0 until ms
    return !recent(lastOk, CHECK_AGAIN_MS) && !recent(lastTry, RETRY_MS)
}

/** L'ultima versione pubblicata: [downloadUrl] è l'APK, o la pagina della versione se non ce l'ha; [notesUrl] la pagina con le novità. */
data class LatestRelease(val version: String, val downloadUrl: String, val notesUrl: String)

/** null per tutto ciò che non sembra una versione (un 404, testo rotto): vuol dire "nessun aggiornamento", mai un errore. */
fun parseLatestRelease(body: String): LatestRelease? = runCatching {
    val o = Json.parseToJsonElement(body) as? JsonObject ?: return null
    fun str(e: Any?) = (e as? JsonPrimitive)?.contentOrNull
    val tag = str(o["tag_name"])?.takeIf { it.isNotEmpty() } ?: return null
    val apk = (o["assets"] as? JsonArray).orEmpty().firstNotNullOfOrNull { a ->
        val asset = a as? JsonObject
        if (str(asset?.get("name")).orEmpty().lowercase().endsWith(".apk")) str(asset?.get("browser_download_url")) else null
    }
    val page = str(o["html_url"])?.takeIf { it.isNotEmpty() }
    LatestRelease(tag, apk ?: page.orEmpty(), page ?: APP_RELEASES_PAGE)
}.getOrNull()

/**
 * Confronto numerico di versioni puntate: "v" o "V" iniziale, e parti "+build" o "-suffisso" ignorate;
 * i numeri mancanti valgono 0, quindi "1.1" è più nuova di "1.0.5".
 */
fun isNewerVersion(current: String, latest: String): Boolean {
    fun parse(v: String) = v.trim().removePrefix("v").removePrefix("V").substringBefore('+').substringBefore('-')
        .split('.').map { it.toIntOrNull() ?: 0 }
    val c = parse(current)
    val l = parse(latest)
    for (i in 0 until 3) {
        val a = c.getOrElse(i) { 0 }
        val b = l.getOrElse(i) { 0 }
        if (a != b) return b > a
    }
    return false
}
