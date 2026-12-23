package it.mauronofrio.modwatch.core

import java.util.Base64

// Emoji sull'orologio. Il telefono disegna ogni emoji in una piccola immagine (16x16, gli 8 colori dello schermo
// più il trasparente) e la salva sull'orologio una volta sola, come file mwe.<chiave>; nel testo l'emoji diventa
// "\u0001" + chiave, e ModWatch al momento di disegnare la sostituisce con l'immagine.

/** Un pezzo di testo: testo normale o un'emoji intera (con tonalità della pelle, bandiere, sequenze unite). */
sealed interface TextPart {
    data class Plain(val text: String) : TextPart
    data class Emoji(val text: String) : TextPart
}

private fun isRegional(cp: Int) = cp in 0x1F1E6..0x1F1FF
private fun isSkin(cp: Int) = cp in 0x1F3FB..0x1F3FF
private fun isEmojiBase(cp: Int) =
    cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2300..0x23FF || cp in 0x2B00..0x2BFF ||
        cp in 0x2190..0x21FF || cp in 0x25A0..0x25FF || cp in 0x2934..0x2935 || cp in 0x3030..0x303D ||
        cp == 0x203C || cp == 0x2049 || cp == 0x2122 || cp == 0x2139 || cp == 0x3297 || cp == 0x3299

/** Divide il testo in testo normale ed emoji. */
fun splitEmoji(s: String): List<TextPart> {
    val cps = s.codePoints().toArray()
    val out = ArrayList<TextPart>()
    val plain = StringBuilder()
    fun str(a: Int, b: Int) = String(cps, a, b - a)
    var i = 0
    while (i < cps.size) {
        val cp = cps[i]
        var j = i
        if (isRegional(cp) && i + 1 < cps.size && isRegional(cps[i + 1])) j = i + 2            // bandiera
        else if ((cp in '0'.code..'9'.code || cp == '#'.code || cp == '*'.code) &&               // tasto: 1️⃣
            (cps.getOrNull(i + 1) == 0x20E3 || cps.getOrNull(i + 1) == 0xFE0F && cps.getOrNull(i + 2) == 0x20E3))
            j = i + if (cps[i + 1] == 0x20E3) 2 else 3
        else if (isEmojiBase(cp)) {
            j = i + 1
            // Modificatori e sequenze unite (👩‍💻, 👍🏽, ❤️, bandiere con i tag)
            while (j < cps.size) {
                val c = cps[j]
                if (c == 0xFE0F || c == 0xFE0E || c == 0x20E3 || isSkin(c) || c in 0xE0020..0xE007F) j++
                else if (c == 0x200D && j + 1 < cps.size && isEmojiBase(cps[j + 1])) j += 2
                else break
            }
            // Simboli che di solito sono testo (frecce, ™, ▪), se non chiesti come emoji, restano testo
            val textLike = cp < 0x1F000 && cp !in 0x2600..0x27BF && cp !in 0x2B00..0x2BFF && cp !in 0x2300..0x23FF && j == i + 1
            if (textLike) j = i
        }
        if (j > i) {
            if (plain.isNotEmpty()) { out += TextPart.Plain(plain.toString()); plain.clear() }
            out += TextPart.Emoji(str(i, j))
            i = j
        } else {
            plain.appendCodePoint(cp)
            i++
        }
    }
    if (plain.isNotEmpty()) out += TextPart.Plain(plain.toString())
    return out
}

/** Il nome dell'immagine di un'emoji: 8 cifre esadecimali (CRC32 dei suoi byte UTF-8). */
fun emojiKey(emoji: String) = crc32(emoji.toByteArray(Charsets.UTF_8)).toString(16).padStart(8, '0')

/** Segni tipografici fuori dal latin-1 (che i font dell'orologio non hanno) resi con quelli equivalenti. */
private val typographic = mapOf('‘' to "'", '’' to "'", '‚' to "'", '‛' to "'", '“' to "\"", '”' to "\"", '„' to "\"",
    '…' to "...", '–' to "-", '—' to "-", '‑' to "-", '•' to "·", '€' to "EUR", '\u2009' to " ", '\u202F' to " ", '\u200B' to "")

/** Il testo per l'orologio: segni tipografici sostituiti, emoji come "\u0001" + chiave. Dà anche le emoji trovate. */
fun textForWatch(s: String): Pair<String, List<String>> {
    val emoji = LinkedHashSet<String>()
    val out = StringBuilder()
    var n = 0
    for (p in splitEmoji(s)) when (p) {
        // Al massimo 30 emoji per testo (l'orologio ne disegna 30), di cui 20 diverse: un messaggio fatto apposta
        // non deve riempire la memoria dell'orologio di immagini
        is TextPart.Emoji -> if (n < 30 && (p.text in emoji || emoji.size < 20)) {
            n++; emoji += p.text; out.append('\u0001').append(emojiKey(p.text))
        }
        // Caratteri di controllo (tranne a capo e tab) fuori: il byte nullo e \u0001 hanno un significato per l'orologio
        is TextPart.Plain -> p.text.forEach { c -> if (c >= ' ' || c == '\n' || c == '\t') out.append(typographic[c] ?: c) }
    }
    return out.toString() to emoji.toList()
}

/** Gli 8 colori dello schermo del Bangle.js 2. */
private val SCREEN = intArrayOf(0x000000, 0xFF0000, 0x00FF00, 0xFFFF00, 0x0000FF, 0xFF00FF, 0x00FFFF, 0xFFFFFF)
const val EMOJI_SIZE = 16
private const val TRANSPARENT = 15

/**
 * L'immagine di un'emoji nel formato di Espruino: 4 bit per punto con tavolozza (gli 8 colori dello schermo),
 * il 15 trasparente. [argb]: i punti, riga per riga, w x w. Ogni colore è reso più vivo e poi portato al
 * colore dello schermo più vicino, senza retinatura: a 16 punti resta riconoscibile.
 */
fun emojiImage(argb: IntArray, w: Int = EMOJI_SIZE): ByteArray {
    require(argb.size == w * w && w <= 255)
    val out = ByteArray(4 + 32 + (w * w + 1) / 2)
    out[0] = w.toByte(); out[1] = w.toByte(); out[2] = (4 or 64 or 128).toByte(); out[3] = TRANSPARENT.toByte()
    SCREEN.forEachIndexed { i, rgb ->
        val r = rgb shr 16 and 255; val g = rgb shr 8 and 255; val b = rgb and 255
        val c565 = (r shr 3 shl 11) or (g shr 2 shl 5) or (b shr 3)
        out[4 + i * 2] = (c565 and 255).toByte(); out[5 + i * 2] = (c565 shr 8).toByte()
    }
    for (i in argb.indices) {
        val p = argb[i]
        val c = if ((p ushr 24) < 110) TRANSPARENT else nearest(p)
        val o = 36 + i / 2
        out[o] = (out[o].toInt() or if (i % 2 == 0) c shl 4 else c).toByte()
    }
    return out
}

private fun nearest(p: Int): Int {
    var r = (p shr 16 and 255).toDouble(); var g = (p shr 8 and 255).toDouble(); var b = (p and 255).toDouble()
    val gray = 0.299 * r + 0.587 * g + 0.114 * b
    r = (gray + (r - gray) * 1.6).coerceIn(0.0, 255.0); g = (gray + (g - gray) * 1.6).coerceIn(0.0, 255.0); b = (gray + (b - gray) * 1.6).coerceIn(0.0, 255.0)
    var best = 0; var bd = Double.MAX_VALUE
    SCREEN.forEachIndexed { i, c ->
        val dr = r - (c shr 16 and 255); val dg = g - (c shr 8 and 255); val db = b - (c and 255)
        val d = dr * dr + dg * dg + db * db
        if (d < bd) { bd = d; best = i }
    }
    return best
}

/** Il comando che salva l'immagine sull'orologio, se non c'è già. */
fun emojiCommand(emoji: String, image: ByteArray): String {
    val f = jsString("mwe." + emojiKey(emoji))
    return "if(!require(\"Storage\").read($f))require(\"Storage\").write($f,atob(\"${Base64.getEncoder().encodeToString(image)}\"))"
}
