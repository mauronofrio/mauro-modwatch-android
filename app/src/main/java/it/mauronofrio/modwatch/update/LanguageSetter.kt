package it.mauronofrio.modwatch.update

import android.content.Context
import it.mauronofrio.modwatch.core.LanguageTable
import it.mauronofrio.modwatch.core.writeCommands
import it.mauronofrio.modwatch.link.WatchLink
import java.io.File

/** La lingua dell'orologio: legge quella attuale e la cambia, con la tabella di ModWatch (lang.js dell'editor). */
object LanguageSetter {
    /** La tabella della versione pubblicata (scarica l'editor se serve). */
    suspend fun table(ctx: Context): LanguageTable {
        Updater.refresh()
        val a = (Updater.check.value as? Updater.Check.Found)?.available ?: error("Impossibile controllare su GitHub: c'è internet?")
        val dir = Updater.editor(ctx, a) ?: error("Questa versione di Mauro ModWatch non ha le lingue per l'app.")
        return LanguageTable(File(dir, "lang.js").readText())
    }

    suspend fun current(link: WatchLink): String =
        link.ask("(require('Storage').readJSON('mwlang.json',1)||{}).id||'it'")?.trim('"') ?: "it"

    /** Scrive mwlang.json (o lo toglie per l'italiano) e ricarica ModWatch se è aperto. */
    suspend fun set(link: WatchLink, table: LanguageTable, id: String) {
        val pack = table.pack(id)
        if (pack == null) link.ask("(require('Storage').erase('mwlang.json'),1)")
        else writeCommands("mwlang.json", pack.toByteArray(Charsets.ISO_8859_1)).forEachIndexed { i, c ->
            link.sendInstall(c)
            if (i % 8 == 7) link.ask("1", 30_000)
        }
        link.ask("global.mwReload?(setTimeout(mwReload,200),true):false", 30_000)
    }
}
