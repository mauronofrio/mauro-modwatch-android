package it.mauronofrio.modwatch.link

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class Connection { NOT_PAIRED, DISCONNECTED, CONNECTING, CONNECTED }

data class WatchState(
    val connection: Connection,
    val battery: Int? = null,
    val charging: Boolean = false,
    val firmware: String? = null,
    val timeSynced: Long? = null,
)

/** L'unico punto di accesso all'orologio per l'interfaccia e per le funzioni dei passi successivi. */
object WatchHub {
    private val _state = MutableStateFlow(WatchState(Connection.NOT_PAIRED))
    val state: StateFlow<WatchState> = _state.asStateFlow()

    @Volatile
    internal var link: WatchLink? = null

    internal fun update(change: (WatchState) -> WatchState) = _state.update(change)

    /** Esegue un comando JavaScript sull'orologio (se non è collegato, aspetta il collegamento). */
    fun send(js: String) {
        link?.send(js)
    }
}
