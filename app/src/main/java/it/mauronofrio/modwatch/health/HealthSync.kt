package it.mauronofrio.modwatch.health

import android.content.Context
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import it.mauronofrio.modwatch.AppSettings
import it.mauronofrio.modwatch.core.HealthBlock
import it.mauronofrio.modwatch.core.WatchMessage
import it.mauronofrio.modwatch.core.decodeDay
import it.mauronofrio.modwatch.core.healthDue
import it.mauronofrio.modwatch.core.healthFrom
import it.mauronofrio.modwatch.core.healthRequest
import it.mauronofrio.modwatch.link.WatchLink
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Chiede all'orologio i blocchi di salute che mancano: subito dopo il collegamento e poi ogni 20 minuti.
 * Gira sul thread del collegamento ([h]); se la risposta non finisce entro un minuto si riprova al giro dopo.
 */
class HealthSync(private val context: Context, private val address: String, private val link: WatchLink, private val h: Handler) {
    private var pending: MutableList<HealthBlock>? = null
    private var asked = 0L
    private var ranAt = 0L          // orologio che non si ferma quando il telefono dorme

    private val tick = object : Runnable {
        override fun run() {
            h.postDelayed(this, EVERY_MS)
            if (pending != null) return
            if (link.installing) return
            asked = System.currentTimeMillis()
            ranAt = SystemClock.elapsedRealtime()
            val synced = AppSettings.healthSynced(context, address)
                ?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()) }
            val from = healthFrom(HealthDb.get(context).last(address), synced, LocalDateTime.now())
            pending = ArrayList()
            h.postDelayed(giveUp, WAIT_MS)
            link.send(healthRequest(from))
        }
    }
    private val giveUp = Runnable { pending = null; Log.d(TAG, "Salute: nessuna risposta completa") }

    /** Collegamento pronto: primo giro dopo qualche secondo (prima ora e stato). */
    fun start() {
        stop()
        h.postDelayed(tick, FIRST_MS)
    }

    /**
     * L'orologio manda il suo stato ogni 20 minuti, appena chiuso un blocco: se è quasi ora si chiede adesso, così
     * lo scambio è uno solo. Funziona anche quando il telefono dorme e i suoi timer sono fermi.
     */
    fun onStatus() {
        if (ranAt == 0L || !healthDue(SystemClock.elapsedRealtime() - ranAt)) return
        h.removeCallbacks(tick)
        // Il blocco appena chiuso viene scritto un attimo dopo
        h.postDelayed(tick, FIRST_MS)
    }

    fun stop() {
        ranAt = 0
        h.removeCallbacks(tick)
        h.removeCallbacks(giveUp)
        pending = null
    }

    fun onDay(m: WatchMessage.HealthDay) {
        pending?.addAll(decodeDay(m.date, m.first, m.data))
    }

    fun onEnd(m: WatchMessage.HealthEnd) {
        val l = pending ?: return
        pending = null
        h.removeCallbacks(giveUp)
        Log.d(TAG, "Salute: ${l.size} blocchi${if (m.off) " (dati al telefono spenti sull'orologio)" else ""}")
        HealthDb.get(context).put(address, l)
        if (!m.off) AppSettings.setHealthSynced(context, address, asked)
        // L'obiettivo dei passi è quello dell'orologio
        scope.launch {
            runCatching { link.ask("cfg.goal") }.getOrNull()?.toIntOrNull()?.takeIf { it > 0 }
                ?.let { AppSettings.setStepGoal(context, address, it) }
        }
    }

    companion object {
        private const val TAG = "HealthSync"
        const val EVERY_MS = 21 * 60_000L        // di solito prima arriva lo stato (onStatus)
        private const val FIRST_MS = 5_000L
        private const val WAIT_MS = 60_000L
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
