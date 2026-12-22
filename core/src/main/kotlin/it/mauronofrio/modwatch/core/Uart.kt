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
}

/**
 * Pacchetti in attesa di invio; in pausa finché l'orologio non manda XON.
 * Se l'XON si perde (per esempio l'orologio si riavvia) la pausa finisce da sola dopo [PAUSE_LIMIT_MS]
 * dall'ultimo XOFF: il tempo si passa da fuori, così si prova senza aspettare.
 */
class TxQueue {
    private val packets = ArrayDeque<ByteArray>()
    private var pausedAt: Long? = null

    val isEmpty: Boolean get() = packets.isEmpty()

    fun add(list: List<ByteArray>) { packets.addAll(list) }

    fun next(nowMs: Long): ByteArray? {
        val p = pausedAt
        if (p != null) {
            if (nowMs - p < PAUSE_LIMIT_MS) return null
            pausedAt = null
        }
        return packets.removeFirstOrNull()
    }

    fun pause(nowMs: Long) { pausedAt = nowMs }
    fun resume() { pausedAt = null }

    /** Dopo una disconnessione: niente pacchetti vecchi e niente pausa rimasta. */
    fun clear() { packets.clear(); pausedAt = null }

    companion object { const val PAUSE_LIMIT_MS = 5_000L }
}
