package it.mauronofrio.modwatch.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.put

// Backup di un orologio: un file zip che l'utente salva dove vuole.
//   backup.json   versione, data, obiettivo dei passi e impostazioni dell'orologio nell'app (come Watches.encode)
//   health.csv    lo storico di salute, un blocco da 10 minuti per riga: inizio,passi,battito min,max,movimento,attività
//   watch/<file>  impostazioni, quadranti, lingua e allenamenti salvati sull'orologio (se era collegato)

const val BACKUP_VERSION = 1

/** [watchFiles]: i file dell'orologio per nome, vuoto se non era collegato. */
class WatchBackup(
    val created: String, val watch: WatchInfo, val stepGoal: Int,
    val health: List<HealthBlock>, val watchFiles: Map<String, ByteArray>,
)

private val WATCH_FILE = Regex("""modwatch\.json|modwatch\.log\.json|mwlang\.json|mwface\.[A-Za-z0-9_-]{1,30}\.json""")
/** Solo questi file dell'orologio vanno nel backup e, soprattutto, si riscrivono: mai codice. */
fun isBackupWatchFile(name: String) = WATCH_FILE.matches(name)

/**
 * L'espressione che elenca sull'orologio i file da salvare. Espruino non conosce {1,30}:
 * qui basta +, il limite di lunghezza lo applica [parseBackupFileList].
 */
const val BACKUP_LIST_QUERY = """require("Storage").list(/^(modwatch\.json|modwatch\.log\.json|mwlang\.json|mwface\.[A-Za-z0-9_-]+\.json)$/)"""

private const val MAX_FILE = 256 * 1024
private const val MAX_HEALTH = 32 * 1024 * 1024

fun encodeBackup(b: WatchBackup): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { z ->
        fun put(name: String, data: ByteArray) { z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry() }
        val head = buildJsonObject {
            put("version", BACKUP_VERSION); put("created", b.created); put("stepGoal", b.stepGoal)
            put("watch", Json.parseToJsonElement(Watches.encode(listOf(b.watch))))
        }
        put("backup.json", head.toString().toByteArray())
        put("health.csv", b.health.joinToString("") { "${it.start},${it.steps},${it.bpmMin},${it.bpmMax},${it.movement},${it.activity}\n" }.toByteArray())
        b.watchFiles.forEach { (name, data) -> if (isBackupWatchFile(name)) put("watch/$name", data) }
    }
    return out.toByteArray()
}

/** null se non è un backup di ModWatch (o di una versione più nuova dell'app). Righe e file non validi si saltano. */
fun decodeBackup(bytes: ByteArray): WatchBackup? = runCatching {
    var head: JsonObject? = null
    var health = emptyList<HealthBlock>()
    val files = LinkedHashMap<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
        while (true) {
            val e = z.nextEntry ?: break
            val limit = if (e.name == "health.csv") MAX_HEALTH else MAX_FILE
            val data = readAtMost(z, limit) ?: continue
            when {
                e.name == "backup.json" -> head = Json.parseToJsonElement(String(data)) as? JsonObject
                e.name == "health.csv" -> health = String(data).lineSequence().mapNotNull(::parseHealthLine).toList()
                e.name.startsWith("watch/") && isBackupWatchFile(e.name.removePrefix("watch/")) -> files[e.name.removePrefix("watch/")] = data
            }
        }
    }
    val h = head ?: return null
    if ((h["version"] as JsonPrimitive).int > BACKUP_VERSION) return null
    val watch = Watches.decode(h["watch"].toString(), null, -1).firstOrNull() ?: return null
    WatchBackup((h["created"] as? JsonPrimitive)?.contentOrNull.orEmpty(), watch, (h["stepGoal"] as JsonPrimitive).int, health, files)
}.getOrNull()

private fun parseHealthLine(l: String): HealthBlock? {
    val p = l.split(',')
    if (p.size != 6) return null
    return runCatching {
        HealthBlock(LocalDateTime.parse(p[0]), p[1].toInt(), p[2].toInt(), p[3].toInt(), p[4].toInt(), p[5].toInt())
    }.getOrNull()
}

private fun readAtMost(z: ZipInputStream, max: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (true) {
        val n = z.read(buf)
        if (n < 0) return out.toByteArray()
        out.write(buf, 0, n)
        if (out.size() > max) return null
    }
}

/** I nomi dei file nella risposta a [BACKUP_LIST_QUERY], solo quelli ammessi. */
fun parseBackupFileList(json: String?): List<String> = runCatching {
    (Json.parseToJsonElement(json ?: return emptyList()) as kotlinx.serialization.json.JsonArray)
        .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.filter(::isBackupWatchFile)
}.getOrDefault(emptyList())

/** Un pezzo di file letto dall'orologio: la risposta è una stringa JSON in base64. */
fun decodeBase64Reply(json: String?): ByteArray? = runCatching {
    java.util.Base64.getDecoder().decode((Json.parseToJsonElement(json ?: return null) as JsonPrimitive).content)
}.getOrNull()
