package it.mauronofrio.modwatch.update

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
import android.content.Context
import it.mauronofrio.modwatch.core.FontFile
import it.mauronofrio.modwatch.core.unpackFiles
import it.mauronofrio.modwatch.core.isFontFileName
import it.mauronofrio.modwatch.link.WatchLink

/**
 * Il font dell'orologio: uno solo alla volta sull'orologio, come la lingua. Senza font ModWatch usa
 * il suo carattere di serie (Vector). I font sono quelli della versione pubblicata di ModWatch.
 */
object FontSetter {
    /** I font della versione pubblicata (vuoto se non ne ha). */
    suspend fun fonts(): List<FontFile> {
        Updater.refresh()
        val a = (Updater.check.value as? Updater.Check.Found)?.available ?: error(tr(R.string.no_internet_github))
        return a.release.fonts
    }

    /** L'id del font sull'orologio, "" per quello di serie. */
    suspend fun current(link: WatchLink): String =
        link.ask("(require('Storage').readJSON('mwfont.json',1)||{}).id||''")?.trim('"') ?: ""

    private const val ERASE = "(require('Storage').list(/^mwfont\\./).forEach(f=>require('Storage').erase(f)),1)"

    /** Il pacchetto di un font pubblicato (scaricato una volta). */
    suspend fun download(ctx: Context, font: FontFile): ByteArray {
        val a = (Updater.check.value as? Updater.Check.Found)?.available ?: error(tr(R.string.version_not_found))
        return Updater.font(ctx, a, font)
    }

    /**
     * Toglie il font attuale e scrive quello del pacchetto [pack] (null = quello di serie), poi ricarica ModWatch.
     * mwfont.json va per ultimo: finché manca, ModWatch usa il carattere di serie.
     */
    suspend fun set(link: WatchLink, pack: ByteArray?, progress: (Float) -> Unit) {
        val files = pack?.let { unpackFiles(it).entries.sortedBy { e -> e.key == "mwfont.json" } }.orEmpty()
        // Solo file di un font: un pacchetto preso da internet non deve poter scrivere altro sull'orologio
        check(files.all { isFontFileName(it.key) }) { tr(R.string.pack_not_font) }
        link.installing = true
        try {
            link.ask(ERASE, 30_000) ?: error(tr(R.string.no_response))
            val total = files.sumOf { it.value.size }.coerceAtLeast(1)
            var done = 0
            for ((name, data) in files) {
                writeWatchFile(link, name, data, binary = true) { n -> progress((done + n).toFloat() / total) }
                done += data.size
            }
        } catch (e: Throwable) {
            runCatching { link.ask(ERASE, 30_000) }          // niente font a metà: torna quello di serie
            throw e
        } finally {
            link.installing = false
        }
        link.ask("global.mwReload?(setTimeout(mwReload,200),true):false", 30_000)
    }
}
