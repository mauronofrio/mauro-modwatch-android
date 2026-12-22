package it.mauronofrio.modwatch.update

import android.content.Context
import it.mauronofrio.modwatch.core.FontFile
import it.mauronofrio.modwatch.core.unpackFiles
import it.mauronofrio.modwatch.core.writeCommandsBase64
import it.mauronofrio.modwatch.link.WatchLink

/**
 * Il font dell'orologio: uno solo alla volta sull'orologio, come la lingua. Senza font ModWatch usa
 * il suo carattere di serie (Vector). I font sono quelli della versione pubblicata di ModWatch.
 */
object FontSetter {
    /** I font della versione pubblicata (vuoto se non ne ha). */
    suspend fun fonts(): List<FontFile> {
        Updater.refresh()
        val a = (Updater.check.value as? Updater.Check.Found)?.available ?: error("Impossibile controllare su GitHub: c'è internet?")
        return a.release.fonts
    }

    /** L'id del font sull'orologio, "" per quello di serie. */
    suspend fun current(link: WatchLink): String =
        link.ask("(require('Storage').readJSON('mwfont.json',1)||{}).id||''")?.trim('"') ?: ""

    private const val ERASE = "(require('Storage').list(/^mwfont\\./).forEach(f=>require('Storage').erase(f)),1)"

    /**
     * Toglie il font attuale e scrive [font] (null = quello di serie), poi ricarica ModWatch.
     * mwfont.json va per ultimo: finché manca, ModWatch usa il carattere di serie.
     */
    suspend fun set(ctx: Context, link: WatchLink, font: FontFile?, progress: (Float) -> Unit) {
        val files = font?.let { f ->
            val a = (Updater.check.value as? Updater.Check.Found)?.available ?: error("Versione non trovata")
            unpackFiles(Updater.font(ctx, a, f)).entries.sortedBy { it.key == "mwfont.json" }
        }.orEmpty()
        link.installing = true
        try {
            link.ask(ERASE, 30_000) ?: error("L'orologio non risponde")
            val total = files.sumOf { it.value.size }.coerceAtLeast(1)
            var done = 0
            for ((name, data) in files) {
                writeCommandsBase64(name, data).forEachIndexed { i, c ->
                    link.sendInstall(c)
                    if (i % 8 == 7) {
                        link.ask("1", 30_000) ?: error("L'orologio non risponde")
                        progress((done + minOf(data.size, (i + 1) * 768)).toFloat() / total)
                    }
                }
                done += data.size
                link.ask("1", 30_000) ?: error("L'orologio non risponde")
                progress(done.toFloat() / total)
            }
            // Verifica: tutti i file al loro posto, poi si ricarica
            val n = link.ask("require('Storage').list(/^mwfont\\./).length", 30_000)?.toIntOrNull()
            check(n == files.size) { "Scrittura non riuscita" }
        } catch (e: Throwable) {
            runCatching { link.ask(ERASE, 30_000) }          // niente font a metà: torna quello di serie
            throw e
        } finally {
            link.installing = false
        }
        link.ask("global.mwReload?(setTimeout(mwReload,200),true):false", 30_000)
    }
}
