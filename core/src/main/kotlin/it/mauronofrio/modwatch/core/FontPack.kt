package it.mauronofrio.modwatch.core

// I font dell'orologio costruiti sul telefono (da un TTF/OTF scelto dall'utente), nello stesso formato
// di quelli pubblicati (tools/fonts.py di mauro-modwatch): per ogni grandezza h, mwfont.<h> con i caratteri
// per colonne dall'alto in basso (bit consecutivi) e mwfont.<h>w con le larghezze; più mwfont.json.

/** Grandezze dei testi (caratteri 32-255) e grandi (32-127), come i font pubblicati. */
val FONT_TEXT_SIZES = listOf(12, 14, 16, 18, 20, 22, 24, 26, 28, 30)
val FONT_BIG_SIZES = listOf(34, 40, 48, 56, 64, 72)

/** L'ultimo carattere di una grandezza. */
fun fontLastChar(h: Int) = if (h in FONT_TEXT_SIZES) 255 else 127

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
    "{\"id\":${jsString(id)},\"name\":${jsString(name)},\"sizes\":[${sizes.joinToString(",")}]}"

/** Il nome di un pacchetto di font valido (con mwfont.json e i file di ogni grandezza), o null. */
fun fontPackName(pack: ByteArray): String? = runCatching {
    val files = unpackFiles(pack)
    val meta = files["mwfont.json"]?.toString(Charsets.ISO_8859_1) ?: return null
    val sizes = Regex("\"sizes\":\\[([0-9,]+)]").find(meta)!!.groupValues[1].split(',').map { it.toInt() }
    if (sizes.isEmpty() || sizes.any { files["mwfont.$it"] == null || files["mwfont.${it}w"] == null }) return null
    Regex("\"name\":\"([^\"]*)\"").find(meta)?.groupValues?.get(1) ?: "Font"
}.getOrNull()

/** Un identificativo per un font caricato: lettere e cifre del nome. */
fun fontId(name: String) = "u-" + name.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.take(20).ifEmpty { "font" }
