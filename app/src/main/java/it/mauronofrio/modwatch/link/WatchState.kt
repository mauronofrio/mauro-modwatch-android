package it.mauronofrio.modwatch.link

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

enum class Connection { DISCONNECTED, CONNECTING, CONNECTED }

data class WatchState(
    val connection: Connection = Connection.DISCONNECTED,
    val battery: Int? = null,
    val charging: Boolean = false,
    val firmware: String? = null,
    val modwatch: String? = null,       // versione di ModWatch installata
    val versionKnown: Boolean = false,  // l'orologio ha già detto firmware e versione (modwatch null = non installato)
    val timeSynced: Long? = null,
)

/** L'unico punto di accesso agli orologi per l'interfaccia e per le funzioni dei passi successivi. */
object WatchHub {
    private val _states = MutableStateFlow<Map<String, WatchState>>(emptyMap())

    /** Lo stato di ogni orologio, per indirizzo. */
    val states: StateFlow<Map<String, WatchState>> = _states.asStateFlow()

    internal val links = ConcurrentHashMap<String, WatchLink>()

    internal fun update(address: String, change: (WatchState) -> WatchState) =
        _states.update { it + (address to change(it[address] ?: WatchState())) }

    /** Come [update], ma solo per un orologio ancora conosciuto (uno appena dimenticato non deve tornare). */
    internal fun updateIfKnown(address: String, change: (WatchState) -> WatchState) =
        _states.update { m -> m[address]?.let { m + (address to change(it)) } ?: m }

    internal fun forget(address: String) = _states.update { it - address }

    /** Prova subito a collegare un orologio (se ha già un collegamento in attesa). */
    fun connectNow(address: String) = links[address]?.connectNow()

    /** Esegue un comando JavaScript su un solo orologio (se non è collegato, al collegamento). */
    fun sendTo(address: String, js: String) = links[address]?.send(js)

    /** Esegue un comando JavaScript su tutti gli orologi (chi non è collegato lo riceve al collegamento). */
    fun send(js: String) = links.values.forEach { it.send(js) }
}
