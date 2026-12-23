package it.mauronofrio.modwatch.core

// I font dell'orologio costruiti sul telefono (da un TTF/OTF scelto dall'utente), nello stesso formato
// di quelli pubblicati (tools/fonts.py di mauro-modwatch): per ogni grandezza h, mwfont.<h> con i caratteri
// per colonne dall'alto in basso (bit consecutivi) e mwfont.<h>w con le larghezze; più mwfont.json.

/** Grandezze dei testi (caratteri 32-255) e grandi (32-127), come i font pubblicati. */
val FONT_TEXT_SIZES = listOf(12, 14, 16, 18, 20, 22, 24, 26, 28, 30)
val FONT_BIG_SIZES = listOf(34, 40, 48, 56, 64, 72)

/**
 * Caratteri di una grandezza: sempre 32-255 (ognuno con la sua larghezza); nelle grandezze dell'ora (56 e oltre)
 * dopo il 127 solo ° (gli altri larghi 0), come tools/fonts.py.
 */
fun fontHasChar(h: Int, c: Int) = c in 32..127 || c == 176 || (c in 128..255 && h < 56)

/** I soli nomi di file che un pacchetto di font può scrivere sull'orologio. */
private val FONT_FILE = Regex("mwfont\\.(json|\\d{1,3}w?)")
fun isFontFileName(name: String) = FONT_FILE.matches(name)

/** Un carattere: le sue colonne, da sinistra, ognuna alta h (true = acceso). */
typealias Glyph = List<BooleanArray>

/** I due file di una grandezza: i caratteri (bit consecutivi, per colonne) e le larghezze. */
fun packFontSize(h: Int, glyphs: List<Glyph>): Pair<ByteArray, ByteArray> {
    val widths = ByteArray(glyphs.size) { glyphs[it].size.coerceIn(0, 255).toByte() }
    val bits = glyphs.sumOf { it.size } * h
    val out = ByteArray((bits + 7) / 8)
    var n = 0
    for (g in glyphs) for (col in g.take(255)) {
        require(col.size == h) { "colonna alta ${col.size} invece di $h" }
        for (v in col) { if (v) out[n shr 3] = (out[n shr 3].toInt() or (0x80 ushr (n and 7))).toByte(); n++ }
    }
    return out to widths
}

/** Il contrario di [unpackFiles]. */
fun packFiles(files: Map<String, ByteArray>): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    for ((name, data) in files) {
        val n = name.toByteArray(Charsets.ISO_8859_1)
        require(n.size < 256)
        out.write(n.size); out.write(n)
        for (i in 0..3) out.write(data.size ushr (8 * i) and 255)
        out.write(data)
    }
    return out.toByteArray()
}

fun fontMeta(id: String, name: String, sizes: List<Int>) =
    "{\"id\":${jsonString(id)},\"name\":${jsonString(name)},\"sizes\":[${sizes.joinToString(",")}]}"

/** Una stringa JSON valida (jsString usa \xNN, che il JSON non ha); fuori dal latin-1 diventa "?". */
private fun jsonString(s: String) = kotlinx.serialization.json.JsonPrimitive(s.codePoints().toArray().joinToString("") { if (it > 255) "?" else it.toChar().toString() }).toString()

/** Il nome di un pacchetto di font valido (con mwfont.json e i file di ogni grandezza), o null. */
fun fontPackName(pack: ByteArray): String? = runCatching {
    val files = unpackFiles(pack)
    if (!files.keys.all { isFontFileName(it) }) return null
    val meta = files["mwfont.json"]?.toString(Charsets.ISO_8859_1) ?: return null
    val sizes = Regex("\"sizes\":\\[([0-9,]+)]").find(meta)!!.groupValues[1].split(',').map { it.toInt() }
    if (sizes.isEmpty() || sizes.any { files["mwfont.$it"] == null || files["mwfont.${it}w"] == null }) return null
    Regex("\"name\":\"([^\"]*)\"").find(meta)?.groupValues?.get(1) ?: "Font"
}.getOrNull()

/** Un identificativo per un font caricato: lettere e cifre del nome. */
fun fontId(name: String) = "u-" + name.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.take(20).ifEmpty { "font" }

/** Un identificativo sicuro come nome di file (quello dentro un pacchetto scaricato può essere qualsiasi cosa). */
fun safeFontId(id: String?) = id?.filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' }?.take(24)?.ifEmpty { null }
