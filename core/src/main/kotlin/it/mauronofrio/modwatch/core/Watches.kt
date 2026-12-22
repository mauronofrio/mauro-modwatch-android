package it.mauronofrio.modwatch.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Un orologio abbinato all'app. [enabled] falso: resta in elenco ma non si collega.
 * Le notifiche sono per orologio: di serie arrivano solo dalle app note (PopularApps);
 * [extraApps] sono quelle accese a mano, [mutedApps] quelle spente a mano.
 */
@Serializable
data class WatchInfo(
    val address: String,
    val associationId: Int,
    val name: String,
    val enabled: Boolean = true,
    val notifications: Boolean = true,
    val mutedApps: Set<String> = emptySet(),
    val extraApps: Set<String> = emptySet(),
    val onlyWhenLocked: Boolean = true,
    val calls: Boolean = true,           // chiamate telefoniche
    val appCalls: Boolean = true,        // chiamate delle app (WhatsApp, Telegram...)
    val callMuted: Set<String> = emptySet(),
    val callExtra: Set<String> = emptySet(),
    val dismissOnPhone: Boolean = true,  // eliminata sull'orologio: cancellata anche sul telefono
) {
    /** Le chiamate dell'app [pkg] squillano su questo orologio? Di serie le app note (CallApps). */
    fun callAppOn(pkg: String) = pkg !in callMuted && (pkg in callExtra || pkg in CallApps.DEFAULT)
    fun wantsCall(pkg: String) = appCalls && callAppOn(pkg)

    /** L'app [pkg] è accesa per questo orologio (indipendentemente dall'interruttore generale)? */
    fun appOn(pkg: String) = pkg !in mutedApps && (pkg in extraApps || pkg in PopularApps.PACKAGES)

    /**
     * Questo orologio vuole le notifiche dell'app [pkg]? Di serie solo con il telefono bloccato
     * (o con lo schermo spento): se lo stai usando, la notifica la vedi già lì.
     */
    fun wants(pkg: String, phoneLocked: Boolean = true) = notifications && (phoneLocked || !onlyWhenLocked) && appOn(pkg)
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

    fun setCalls(list: List<WatchInfo>, address: String, on: Boolean) = change(list, address) { it.copy(calls = on) }

    fun setDismissOnPhone(list: List<WatchInfo>, address: String, on: Boolean) = change(list, address) { it.copy(dismissOnPhone = on) }

    fun setAppCalls(list: List<WatchInfo>, address: String, on: Boolean) = change(list, address) { it.copy(appCalls = on) }

    fun setCallApp(list: List<WatchInfo>, address: String, pkg: String, on: Boolean) = change(list, address) {
        if (on) it.copy(callMuted = it.callMuted - pkg, callExtra = it.callExtra + pkg)
        else it.copy(callMuted = it.callMuted + pkg, callExtra = it.callExtra - pkg)
    }

    fun setAllCallApps(list: List<WatchInfo>, address: String, pkgs: Collection<String>, on: Boolean) = change(list, address) {
        if (on) it.copy(callMuted = emptySet(), callExtra = pkgs.toSet())
        else it.copy(callMuted = pkgs.toSet() + CallApps.DEFAULT, callExtra = emptySet())
    }

    fun setOnlyWhenLocked(list: List<WatchInfo>, address: String, on: Boolean) =
        change(list, address) { it.copy(onlyWhenLocked = on) }

    fun setMuted(list: List<WatchInfo>, address: String, pkg: String, muted: Boolean) = change(list, address) {
        if (muted) it.copy(mutedApps = it.mutedApps + pkg, extraApps = it.extraApps - pkg)
        else it.copy(mutedApps = it.mutedApps - pkg, extraApps = it.extraApps + pkg)
    }

    /** Accende o spegne tutte le app [pkgs] (quelle del telefono). Spegnendo, anche le note non installate. */
    fun setAll(list: List<WatchInfo>, address: String, pkgs: Collection<String>, on: Boolean) = change(list, address) {
        if (on) it.copy(mutedApps = emptySet(), extraApps = pkgs.toSet())
        else it.copy(mutedApps = pkgs.toSet() + PopularApps.PACKAGES, extraApps = emptySet())
    }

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
