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

/** Un font per l'orologio: [asset] è il pacchetto dei suoi file (vedi [unpackFiles]). */
@Serializable
data class FontFile(val id: String, val name: String, val asset: String, val size: Int, val sha256: String)

/** modwatch-release.json: la versione, i file da installare, quelli dell'editor e i font, con le impronte per verificarli. */
@Serializable
data class Release(val app: String, val version: String, val start: String, val files: List<ReleaseFile>,
                   val editor: List<EditorFile> = emptyList(), val fonts: List<FontFile> = emptyList())

private val lenient = Json { ignoreUnknownKeys = true }

private val SAFE = Regex("[A-Za-z0-9._-]{1,64}")
private fun safe(n: String) = SAFE.matches(n) && n != "." && n != ".."

/** Il manifest della versione, se valido: nomi di file e versione semplici (diventano nomi di file sul telefono). */
fun parseManifest(json: String): Release? =
    runCatching { lenient.decodeFromString(Release.serializer(), json) }.getOrNull()?.takeIf { r ->
        r.app == "mauro-modwatch" && safe(r.version) && r.files.all { safe(it.name) } &&
            r.editor.all { safe(it.name) && safe(it.asset) } && r.fonts.all { safe(it.asset) && safe(it.id) && SAFE.matches(it.sha256) }
    }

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

/**
 * Come [writeCommands], ma in base64 (atob): per i dati binari, come i font, è un terzo più lungo invece
 * che quattro volte.
 */
fun writeCommandsBase64(name: String, data: ByteArray, chunk: Int = 768): List<String> {
    val q = jsString(name)
    if (data.isEmpty()) return listOf("require(\"Storage\").write($q,\"\",0,0)")
    return (data.indices step chunk).map { off ->
        val b64 = java.util.Base64.getEncoder().encodeToString(data.copyOfRange(off, minOf(off + chunk, data.size)))
        "require(\"Storage\").write($q,atob(\"$b64\"),$off${if (off == 0) "," + data.size else ""})"
    }
}

/** Un pacchetto di file (i font): per ognuno 1 byte lunghezza del nome, il nome, 4 byte lunghezza (little endian), i dati. */
fun unpackFiles(pack: ByteArray): Map<String, ByteArray> {
    val out = LinkedHashMap<String, ByteArray>()
    var o = 0
    while (o < pack.size) {
        val n = pack[o].toInt() and 255
        val name = String(pack, o + 1, n, Charsets.ISO_8859_1)
        var len = 0
        for (i in 3 downTo 0) len = len shl 8 or (pack[o + 1 + n + i].toInt() and 255)
        require(o + 5 + n + len <= pack.size) { "pacchetto troncato" }
        out[name] = pack.copyOfRange(o + 5 + n, o + 5 + n + len)
        o += 5 + n + len
    }
    return out
}

/** Dove si scrive un file durante l'installazione: quello in uso resta intero finché non sono arrivati tutti. */
fun tempFile(name: String) = "$name.new"

/**
 * L'espressione che mette al loro posto i file scritti con [tempFile] ([crcs]: nome e CRC atteso): vera se alla fine
 * sono tutti giusti. Se anche uno solo non è arrivato intero non tocca niente. È un comando solo, eseguito
 * dall'orologio senza il telefono: un collegamento che cade non lo ferma a metà.
 */
fun swapQuery(crcs: Map<String, Long>): String =
    "(function(){var S=require(\"Storage\"),l=[" + crcs.entries.joinToString(",") { "[${jsString(it.key)},${it.value}]" } + "];" +
        // |0: sull'orologio i numeri interi hanno il segno
        "function ok(n,c){var d=S.read(n);return d!==undefined&&(E.CRC32(d)|0)==(c|0)}" +
        "if(!l.every(function(f){return ok(f[0]+\".new\",f[1])||ok(f[0],f[1])}))return false;" +
        // A pezzi e passando dalla RAM (+""): copiando un file intero da flash a flash il firmware sbaglia qualche byte
        "return l.every(function(f){var n=f[0],t=n+\".new\",i,z;if(!ok(n,f[1]))for(z=S.read(t).length,i=0;i<z;i+=1024)S.write(n,S.read(t,i,1024)+\"\",i,z);" +
        "if(!ok(n,f[1]))return false;S.erase(t);return true})})()"

fun crc32(data: ByteArray): Long = CRC32().apply { update(data) }.value

/** L'espressione che dà il CRC32 di un file sull'orologio (-1 se non c'è), da confrontare con [crc32]. */
fun crcQuery(name: String) = "(d=>d===undefined?-1:E.CRC32(d))(require(\"Storage\").read(${jsString(name)}))"

/** Chiede a ModWatch il Bluetooth veloce per un trasferimento; le versioni che non lo sanno fare lo ignorano. */
const val FAST_LINK = "global.mwFast&&mwFast()"

/** L'intervallo tra un pacchetto e l'altro, in unità di 1,25 ms; 0 se ModWatch non lo regola (decide il firmware). */
const val LINK_SPEED = "global.mwFast?NRF.getSecurityStatus().connectionInterval:0"

/** Vero se la risposta a [LINK_SPEED] permette un trasferimento veloce (o se non c'è da aspettare). */
fun isFastLink(reply: String?) = (reply?.toIntOrNull() ?: 0) <= 40
