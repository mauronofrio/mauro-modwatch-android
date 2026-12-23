package it.mauronofrio.modwatch.update

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import it.mauronofrio.modwatch.core.FONT_BIG_SIZES
import it.mauronofrio.modwatch.core.FONT_TEXT_SIZES
import it.mauronofrio.modwatch.core.Glyph
import it.mauronofrio.modwatch.core.fontId
import it.mauronofrio.modwatch.core.fontHasChar
import it.mauronofrio.modwatch.core.safeFontId
import it.mauronofrio.modwatch.core.fontMeta
import it.mauronofrio.modwatch.core.fontPackName
import it.mauronofrio.modwatch.core.packFiles
import it.mauronofrio.modwatch.core.packFontSize
import it.mauronofrio.modwatch.core.unpackFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * I font caricati dall'utente: restano solo su questo telefono (cartella dell'app), mai pubblicati.
 * Si accettano un TTF/OTF, convertito qui nel formato dell'orologio, o un pacchetto già pronto (.bin).
 */
object UserFonts {
    class Font(val id: String, val name: String, val file: File)

    private fun dir(ctx: Context) = File(ctx.filesDir, "userfonts").apply { mkdirs() }

    private fun idOf(pack: ByteArray) = safeFontId(unpackFiles(pack)["mwfont.json"]?.toString(Charsets.ISO_8859_1)
        ?.let { Regex("\"id\":\"([^\"]*)\"").find(it)?.groupValues?.get(1) })

    fun list(ctx: Context): List<Font> = dir(ctx).listFiles { f -> f.extension == "bin" }.orEmpty().mapNotNull { f ->
        val pack = runCatching { f.readBytes() }.getOrNull() ?: return@mapNotNull null
        val name = fontPackName(pack) ?: return@mapNotNull null
        Font(idOf(pack) ?: f.nameWithoutExtension, name, f)
    }.sortedBy { it.name.lowercase() }

    fun remove(ctx: Context, font: Font) { font.file.delete() }

    /** Aggiunge il font del file scelto e lo restituisce. */
    suspend fun add(ctx: Context, uri: Uri): Font = withContext(Dispatchers.Default) {
        // Al massimo 8 MB, letti a pezzi: un file enorme non deve esaurire la memoria
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { s ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                check(out.size() < 8_000_000) { tr(R.string.file_too_big) }
            }
            out.toByteArray()
        } ?: error(tr(R.string.file_unreadable))
        val pack = if (fontPackName(bytes) != null) bytes else {
            val name = displayName(ctx, uri)?.substringBeforeLast('.')?.take(24)?.ifBlank { null } ?: "Font"
            fromTtf(ctx, bytes, name)
        }
        val id = idOf(pack) ?: error(tr(R.string.pack_invalid))
        val f = File(dir(ctx), "$id.bin")
        f.writeBytes(pack)
        Font(id, fontPackName(pack)!!, f)
    }

    private fun displayName(ctx: Context, uri: Uri): String? =
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    /** Converte un TTF/OTF: proporzioni di Vector (cifre alte il 73% di h, linea di base al 78%), come tools/fonts.py. */
    private fun fromTtf(ctx: Context, bytes: ByteArray, name: String): ByteArray {
        val tmp = File.createTempFile("font", ".ttf", ctx.cacheDir)
        try {
            tmp.writeBytes(bytes)
            val tf = Typeface.Builder(tmp).build()
            check(tf != null && tf != Typeface.DEFAULT) { tr(R.string.not_ttf) }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; color = 0xFF000000.toInt() }
            val r = Rect()
            val files = LinkedHashMap<String, ByteArray>()
            val sizes = FONT_TEXT_SIZES + FONT_BIG_SIZES
            for (h in sizes) {
                var size = 4f
                for (s in 4 until 3 * h) {
                    paint.textSize = s.toFloat()
                    paint.getTextBounds("8", 0, 1, r)
                    if (r.height() > 0.73 * h + 0.5) break
                    size = s.toFloat()
                }
                paint.textSize = size
                val base = (0.78 * h).roundToInt().toFloat()
                val glyphs = (32..255).map { c -> if (fontHasChar(h, c)) glyph(paint, c.toChar().toString(), h, base, r) else emptyList() }
                val (bin, w) = packFontSize(h, glyphs)
                files["mwfont.$h"] = bin
                files["mwfont.${h}w"] = w
            }
            files["mwfont.json"] = fontMeta(fontId(name), name, sizes).toByteArray(Charsets.ISO_8859_1)
            return packFiles(files)
        } finally {
            tmp.delete()
        }
    }

    private fun glyph(paint: Paint, s: String, h: Int, base: Float, r: Rect): Glyph {
        paint.getTextBounds(s, 0, s.length, r)
        val shift = maxOf(0, -r.left)
        val w = maxOf(1, paint.measureText(s).roundToInt() + shift, r.right + shift).coerceAtMost(255)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawText(s, shift.toFloat(), base, paint)
        val px = IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
        bmp.recycle()
        return List(w) { x -> BooleanArray(h) { y -> (px[y * w + x] ushr 24) >= 120 } }
    }
}
