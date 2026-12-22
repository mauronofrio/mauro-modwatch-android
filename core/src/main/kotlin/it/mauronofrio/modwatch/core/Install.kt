package it.mauronofrio.modwatch.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.zip.CRC32

// Installazione di ModWatch sull'orologio, dalle versioni pubblicate su GitHub (Releases)

/** a è più recente di b? Confronta i numeri uno per uno ("1.10" > "1.9"); b nullo = non installato. */
fun isNewer(a: String, b: String?): Boolean {
    if (b == null) return true
    val x = a.split('.').map { it.toIntOrNull() ?: 0 }
    val y = b.split('.').map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(x.size, y.size)) {
        val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
        if (d != 0) return d > 0
    }
    return false
}

@Serializable
data class ReleaseFile(val name: String, val size: Int, val sha256: String)

/** Un file dell'editor dei quadranti: [asset] è il suo nome nella versione pubblicata. */
@Serializable
data class EditorFile(val name: String, val asset: String, val size: Int, val sha256: String)

/** modwatch-release.json: la versione, i file da installare e quelli dell'editor, con le impronte per verificarli. */
@Serializable
data class Release(val app: String, val version: String, val start: String, val files: List<ReleaseFile>, val editor: List<EditorFile> = emptyList())

private val lenient = Json { ignoreUnknownKeys = true }

fun parseManifest(json: String): Release? =
    runCatching { lenient.decodeFromString(Release.serializer(), json) }.getOrNull()?.takeIf { it.app == "mauro-modwatch" }

/**
 * I comandi che scrivono un file nella memoria dell'orologio, a pezzi da 768 byte: testo quasi in chiaro
 * (più compatto del base64), con \xNN per virgolette, barre, a capo, DLE e ciò che non è ASCII stampabile.
 * Il primo pezzo dice anche la dimensione totale. Come lo strumento del PC (tools/watch.py).
 */
fun writeCommands(name: String, data: ByteArray, chunk: Int = 768): List<String> {
    val q = jsString(name)
    if (data.isEmpty()) return listOf("require(\"Storage\").write($q,\"\",0,0)")
    return (data.indices step chunk).map { off ->
        val txt = StringBuilder()
        for (i in off until minOf(off + chunk, data.size)) {
            val b = data[i].toInt() and 0xFF
            if (b in 32..126 && b != '"'.code && b != '\\'.code) txt.append(b.toChar())
            else txt.append("\\x").append(b.toString(16).padStart(2, '0'))
        }
        "require(\"Storage\").write($q,\"$txt\",$off${if (off == 0) "," + data.size else ""})"
    }
}

fun crc32(data: ByteArray): Long = CRC32().apply { update(data) }.value

/** L'espressione che dà il CRC32 di un file sull'orologio (-1 se non c'è), da confrontare con [crc32]. */
fun crcQuery(name: String) = "(d=>d===undefined?-1:E.CRC32(d))(require(\"Storage\").read(${jsString(name)}))"
