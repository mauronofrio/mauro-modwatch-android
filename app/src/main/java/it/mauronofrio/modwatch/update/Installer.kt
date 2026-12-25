package it.mauronofrio.modwatch.update

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
import it.mauronofrio.modwatch.core.crc32
import it.mauronofrio.modwatch.core.crcQuery
import it.mauronofrio.modwatch.core.requestStatus
import it.mauronofrio.modwatch.core.setTime
import it.mauronofrio.modwatch.core.swapQuery
import it.mauronofrio.modwatch.core.tempFile
import it.mauronofrio.modwatch.core.writeCommands
import it.mauronofrio.modwatch.link.WatchLink
import android.util.Log
import kotlinx.coroutines.delay
import java.time.ZoneId

/**
 * Installa ModWatch su un orologio collegato, come lo strumento del PC (tools/watch.py push):
 * ferma ciò che gira, scrive a parte solo i file cambiati verificandoli con il CRC, li mette al loro posto
 * tutti insieme (se il collegamento cade prima, resta la versione di prima intera), rigenera il codice
 * di avvio e avvia l'app. Intanto le notifiche e i comandi normali per quell'orologio si scartano.
 */
object Installer {
    suspend fun install(link: WatchLink, files: Map<String, ByteArray>, start: String, progress0: (Float, String) -> Unit) {
        val progress = { p: Float, t: String -> Log.d("Installer", "$t ${(p * 100).toInt()}%"); progress0(p, t) }
        link.installing = true
        try {
            progress(0f, tr(R.string.stopping_app))
            link.waitFast()
            link.sendInstall("reset()")
            delay(1500)
            val now = System.currentTimeMillis()
            link.sendInstall(setTime(now, ZoneId.systemDefault()))
            link.ask("1")
            val total = files.values.sumOf { it.size }.coerceAtLeast(1)
            var done = 0
            val changed = LinkedHashMap<String, Long>()
            for ((name, data) in files) {
                val want = crc32(data)
                val have = link.ask(crcQuery(name))?.toLongOrNull()?.let { it and 0xFFFFFFFFL }
                val temp = tempFile(name)
                if (have != want) changed[name] = want
                // Già arrivato in un'installazione interrotta: non si rimanda
                if (have != want && link.ask(crcQuery(temp))?.toLongOrNull()?.let { it and 0xFFFFFFFFL } != want) {
                    // Un controllo ogni 8 pezzi: così l'avanzamento è vero e la coda non si allunga troppo
                    writeCommands(temp, data).forEachIndexed { i, cmd ->
                        link.sendInstall(cmd)
                        if (i % 8 == 7) {
                            link.ask("1", 30_000)
                            progress((done + minOf(data.size, (i + 1) * 768)).toFloat() / total, tr(R.string.writing_x, name))
                        }
                    }
                    val check = link.ask(crcQuery(temp), 30_000)?.toLongOrNull()?.let { it and 0xFFFFFFFFL }
                    check(check == want) { tr(R.string.write_failed_x, name) }
                }
                done += data.size
                progress(done.toFloat() / total, tr(R.string.written_x, name))
            }
            if (changed.isNotEmpty()) {
                progress(1f, tr(R.string.preparing_start))
                check(link.ask(swapQuery(changed), 60_000) == "true") { tr(R.string.write_failed_x, changed.keys.joinToString()) }
                // Timer e gestori di chiusura del vecchio codice di avvio punterebbero a codice riscritto: via prima
                link.sendInstall("E.removeAllListeners('kill');clearInterval();clearTimeout();eval(require('Storage').read('bootupdate.js'))")
                delay(1000)
                link.ask("1", 30_000)
            }
            progress(1f, tr(R.string.starting_modwatch))
            link.sendInstall("load(${it.mauronofrio.modwatch.core.jsString(start)})")
            delay(3000)
        } catch (e: Throwable) {
            // Installazione interrotta: l'orologio non deve restare fermo. load() avvia l'orologio predefinito;
            // i file scritti a metà sono a parte e non contano (al prossimo tentativo il CRC li fa riscrivere)
            runCatching { link.sendInstall("load()") }
            throw e
        } finally {
            link.installing = false
        }
        link.send(requestStatus())
    }
}
