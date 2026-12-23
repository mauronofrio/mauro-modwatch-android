package it.mauronofrio.modwatch.core

// Pacchetti da e verso la porta seriale Bluetooth dell'orologio

/** Un comando per l'interprete dell'orologio: DLE (niente eco), il codice, a capo. In latin-1. */
fun command(js: String): ByteArray {
    val out = ByteArray(js.length + 2)
    out[0] = 16
    js.forEachIndexed { i, c -> out[i + 1] = (if (c.code < 256) c.code else '?'.code).toByte() }
    out[out.size - 1] = '\n'.code.toByte()
    return out
}

/** Divide i dati in pacchetti grandi al massimo [size] byte. */
fun chunks(data: ByteArray, size: Int): List<ByteArray> =
    (data.indices step size).map { data.copyOfRange(it, minOf(it + size, data.size)) }

enum class Flow { PAUSE, RESUME }

/** Ciò che è arrivato in un pacchetto: righe complete e l'ultimo segnale di flusso, se c'era. */
data class Rx(val lines: List<String>, val flow: Flow?)

/** Ricompone le righe che l'orologio manda a pezzi e toglie XON/XOFF dal flusso. */
class RxParser {
    private val pending = StringBuilder()

    fun feed(packet: ByteArray): Rx {
        var flow: Flow? = null
        for (b in packet) when (b) {
            Protocol.XOFF -> flow = Flow.PAUSE
            Protocol.XON -> flow = Flow.RESUME
            else -> pending.append((b.toInt() and 0xFF).toChar())
        }
        // Una "riga" senza fine (dispositivo guasto o malevolo) non deve crescere all'infinito
        if (pending.length > MAX_LINE && pending.indexOf("\n") < 0) pending.clear()
        val lines = mutableListOf<String>()
        var nl = pending.indexOf("\n")
        while (nl >= 0) {
            lines += pending.substring(0, nl).removeSuffix("\r")
            pending.delete(0, nl + 1)
            nl = pending.indexOf("\n")
        }
        return Rx(lines, flow)
    }

    /** Dopo una disconnessione: una riga a metà non va unita a quelle del collegamento nuovo. */
    fun reset() = pending.clear()

    companion object { const val MAX_LINE = 4096 }
}

/**
 * Comandi in attesa di invio, divisi in pacchetti al momento dell'invio; in pausa finché l'orologio non manda XON.
 * Se l'XON si perde (per esempio l'orologio si riavvia) la pausa finisce da sola dopo [PAUSE_LIMIT_MS]
 * dall'ultimo XOFF: il tempo si passa da fuori, così si prova senza aspettare.
 * Scollegandosi si perde solo il comando inviato a metà ([interrupt]): gli altri partono al collegamento dopo.
 * Al massimo [MAX] comandi: oltre, si scartano i più vecchi (un orologio lontano per ore non accumula all'infinito).
 */
class TxQueue {
    private val cmds = ArrayDeque<ByteArray>()
    private var sent = 0                    // byte del primo comando già inviati
    private var pausedAt: Long? = null

    val isEmpty: Boolean get() = cmds.isEmpty()
    val size: Int get() = cmds.size

    fun add(cmd: ByteArray) {
        cmds.addLast(cmd)
        while (cmds.size > MAX) if (sent > 0) cmds.removeAt(1) else cmds.removeFirst()
    }

    fun next(nowMs: Long, size: Int): ByteArray? {
        val p = pausedAt
        if (p != null) {
            if (nowMs - p < PAUSE_LIMIT_MS) return null
            pausedAt = null
        }
        val c = cmds.firstOrNull() ?: return null
        val out = c.copyOfRange(sent, minOf(sent + size, c.size))
        sent += out.size
        if (sent >= c.size) { cmds.removeFirst(); sent = 0 }
        return out
    }

    fun pause(nowMs: Long) { pausedAt = nowMs }
    fun resume() { pausedAt = null }

    /** Collegamento caduto: il comando a metà non si completa (l'orologio ne ha ricevuto solo un pezzo). */
    fun interrupt() {
        if (sent > 0) { cmds.removeFirst(); sent = 0 }
        pausedAt = null
    }

    fun clear() { cmds.clear(); sent = 0; pausedAt = null }

    companion object {
        const val PAUSE_LIMIT_MS = 5_000L
        const val MAX = 200
    }
}
