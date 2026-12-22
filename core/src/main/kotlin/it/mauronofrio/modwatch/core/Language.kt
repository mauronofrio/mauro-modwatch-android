package it.mauronofrio.modwatch.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class Language(val id: String, val name: String)

/**
 * La tabella delle lingue di ModWatch (web/lang.js della versione scaricata): l'app ne prepara il
 * pacchetto per l'orologio (mwlang.json) come fa l'editor, senza aprire la pagina. Una sola tabella da mantenere.
 */
class LanguageTable(js: String) {
    val languages: List<Language> = Regex("""\["(\w+)", "([^"]+)"]""")
        .findAll(js.substringAfter("const LANGS").substringBefore(";")).map { Language(it.groupValues[1], it.groupValues[2]) }.toList()
    private val days = words(js, "const DAYS")
    private val months = words(js, "const MONTHS")
    private val texts = js.substringAfter("const TEXTS = `").substringBefore("`").trim().lines().map { it.split("|") }

    private fun words(js: String, name: String): Map<String, List<String>> =
        Regex("""(\w+): "([^"]+)"""").findAll(js.substringAfter(name).substringBefore("};"))
            .associate { it.groupValues[1] to it.groupValues[2].split(" ") }

    /** Il pacchetto JSON per l'orologio, null per l'italiano (lingua di partenza) o per una lingua sconosciuta. */
    fun pack(id: String): String? {
        val n = languages.indexOfFirst { it.id == id }
        if (n < 1) return null
        val s = LinkedHashMap<String, JsonPrimitive>()
        for (r in texts) if (r.size > n && r[n] != r[0]) s[r[0]] = JsonPrimitive(r[n])
        return JsonObject(mapOf(
            "id" to JsonPrimitive(id), "name" to JsonPrimitive(languages[n].name),
            "days" to JsonArray(days[id].orEmpty().map { JsonPrimitive(it) }),
            "months" to JsonArray(months[id].orEmpty().map { JsonPrimitive(it) }),
            "s" to JsonObject(s),
        )).toString()
    }
}
