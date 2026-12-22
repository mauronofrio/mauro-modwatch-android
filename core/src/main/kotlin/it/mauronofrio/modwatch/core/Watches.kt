package it.mauronofrio.modwatch.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Un orologio abbinato all'app. [enabled] falso: resta in elenco ma non si collega.
 * Le notifiche sono per orologio: accese o spente, e le app da cui non riceverle.
 */
@Serializable
data class WatchInfo(
    val address: String,
    val associationId: Int,
    val name: String,
    val enabled: Boolean = true,
    val notifications: Boolean = true,
    val mutedApps: Set<String> = emptySet(),
) {
    /** Questo orologio vuole le notifiche dell'app [pkg]? */
    fun wants(pkg: String) = notifications && pkg !in mutedApps
}

/** L'elenco degli orologi: al massimo [MAX], perché il telefono ne regge bene due insieme. */
object Watches {
    const val MAX = 2

    /** Nome predefinito: come si presenta l'orologio, "Bangle.js" e le ultime 4 cifre dell'indirizzo. */
    fun defaultName(address: String) = "Bangle.js " + address.replace(":", "").takeLast(4).lowercase()

    fun add(list: List<WatchInfo>, w: WatchInfo): List<WatchInfo> {
        val i = list.indexOfFirst { it.address == w.address }
        if (i >= 0) return list.toMutableList().also { it[i] = w }
        check(list.size < MAX) { "Massimo $MAX orologi" }
        return list + w
    }

    fun remove(list: List<WatchInfo>, address: String) = list.filter { it.address != address }

    fun rename(list: List<WatchInfo>, address: String, name: String) =
        change(list, address) { it.copy(name = name.trim().ifEmpty { defaultName(address) }) }

    fun setEnabled(list: List<WatchInfo>, address: String, on: Boolean) = change(list, address) { it.copy(enabled = on) }

    fun setNotifications(list: List<WatchInfo>, address: String, on: Boolean) =
        change(list, address) { it.copy(notifications = on) }

    fun setMuted(list: List<WatchInfo>, address: String, pkg: String, muted: Boolean) =
        change(list, address) { it.copy(mutedApps = if (muted) it.mutedApps + pkg else it.mutedApps - pkg) }

    private fun change(list: List<WatchInfo>, address: String, f: (WatchInfo) -> WatchInfo) =
        list.map { if (it.address == address) f(it) else it }

    private val serializer = ListSerializer(WatchInfo.serializer())

    fun encode(list: List<WatchInfo>): String = Json.encodeToString(serializer, list)

    /** Legge l'elenco salvato; se manca o è rovinato, ricupera l'orologio della prima versione (uno solo). */
    fun decode(json: String?, legacyAddress: String?, legacyId: Int): List<WatchInfo> {
        json?.let { runCatching { return Json.decodeFromString(serializer, it) } }
        return legacyAddress?.let { listOf(WatchInfo(it, legacyId, defaultName(it))) } ?: emptyList()
    }
}
