package it.mauronofrio.modwatch.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

// Pagine e app dell'orologio: ordine e posizione (a tutto schermo, scorrendo dal quadrante, o nella lista App)

/** [page]: a tutto schermo; [on]: acceso nelle impostazioni dell'orologio (spento non compare). */
data class MenuEntry(val key: String, val name: String, val page: Boolean, val on: Boolean)

/** La domanda all'orologio: null se la versione di ModWatch non sa ordinare il menu. */
const val MENU_QUERY = "global.menuInfo?menuInfo():null"

/** La risposta di ModWatch ([[chiave, nome, 1/0, 1/0], ...]), o null. */
fun parseMenu(json: String?): List<MenuEntry>? = runCatching {
    (Json.parseToJsonElement(json ?: return null) as? JsonArray)?.map { e ->
        val a = e.jsonArray
        MenuEntry(a[0].jsonPrimitive.content, a[1].jsonPrimitive.content, a[2].jsonPrimitive.int == 1, a[3].jsonPrimitive.int == 1)
    }
}.getOrNull()

/** Il comando che salva l'ordine (prima le pagine a tutto schermo, poi la lista: conta l'ordine dentro ciascuna). */
fun menuSetCommand(entries: List<MenuEntry>) =
    "(menuSet([" + entries.joinToString(",") { "[${jsString(it.key)},${if (it.page) 1 else 0}]" } + "]),1)"
