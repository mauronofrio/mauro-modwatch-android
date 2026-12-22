package it.mauronofrio.modwatch.link

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.LruCache
import it.mauronofrio.modwatch.core.EMOJI_SIZE
import it.mauronofrio.modwatch.core.emojiCommand
import it.mauronofrio.modwatch.core.emojiImage
import it.mauronofrio.modwatch.core.gb
import it.mauronofrio.modwatch.core.textForWatch

/**
 * Le emoji per l'orologio: il telefono le disegna con il suo font a colori e le manda come piccole immagini,
 * che l'orologio salva una volta sola. I testi del messaggio portano al loro posto un segnaposto.
 */
object EmojiText {
    private val TEXT_KEYS = setOf("title", "body", "name", "sender", "subject", "track", "artist", "album")
    private val cache = LruCache<String, ByteArray>(300)

    /** I comandi per un messaggio GB: prima le immagini delle emoji che contiene, poi il messaggio. */
    fun commands(fields: Map<String, Any?>): List<String> {
        val m = LinkedHashMap(fields)
        val emoji = LinkedHashSet<String>()
        for (k in TEXT_KEYS) (m[k] as? String)?.let { val (t, e) = textForWatch(it); m[k] = t; emoji += e }
        return emoji.mapNotNull { e -> runCatching { emojiCommand(e, image(e)) }.getOrNull() } + gb(m)
    }

    @Synchronized
    fun image(e: String): ByteArray = cache.get(e) ?: render(e).also { cache.put(e, it) }

    private fun render(e: String): ByteArray {
        val big = 96
        val bmp = Bitmap.createBitmap(big + 32, big + 32, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = big * 0.8f; textAlign = Paint.Align.CENTER }
        Canvas(bmp).drawText(e, bmp.width / 2f, bmp.height / 2f - (paint.ascent() + paint.descent()) / 2, paint)
        // Il riquadro dei punti disegnati, reso quadrato e centrato
        val px = IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
        var x0 = bmp.width; var y0 = bmp.height; var x1 = -1; var y1 = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) if ((px[y * bmp.width + x] ushr 24) > 16) {
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        check(x1 >= 0) { "emoji senza disegno" }
        val side = maxOf(x1 - x0, y1 - y0) + 1
        val sq = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        Canvas(sq).drawBitmap(bmp, (side - (x1 - x0 + 1)) / 2f - x0, (side - (y1 - y0 + 1)) / 2f - y0, null)
        // Rimpicciolita a passi (metà alla volta): più morbida di un salto solo
        var s = sq
        while (s.width / 2 >= EMOJI_SIZE * 2) s = Bitmap.createScaledBitmap(s, s.width / 2, s.height / 2, true)
        s = Bitmap.createScaledBitmap(s, EMOJI_SIZE, EMOJI_SIZE, true)
        val out = IntArray(EMOJI_SIZE * EMOJI_SIZE).also { s.getPixels(it, 0, EMOJI_SIZE, 0, 0, EMOJI_SIZE, EMOJI_SIZE) }
        return emojiImage(out)
    }
}
