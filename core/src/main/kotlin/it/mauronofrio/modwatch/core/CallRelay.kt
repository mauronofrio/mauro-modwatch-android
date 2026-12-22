package it.mauronofrio.modwatch.core

/**
 * Le chiamate verso l'orologio. Lo stato arriva dal telefono (squilla, risposta, fine), il nome dalla
 * notifica della chiamata, che può arrivare prima o dopo lo squillo: si tiene il più recente.
 * Una chiamata in uscita non manda niente: l'orologio mostra solo quelle in arrivo.
 */
class CallRelay {
    private var shown = false          // l'orologio sta mostrando la chiamata
    private var name: String? = null
    private var pendingName: String? = null

    fun ringing(): Map<String, Any?> {
        shown = true
        name = pendingName
        pendingName = null
        return incoming()
    }

    fun name(n: String?): Map<String, Any?>? {
        if (!shown) { pendingName = n; return null }
        if (n == name) return null
        name = n
        return incoming()
    }

    /** Risposta (sul telefono): la chiamata sull'orologio si chiude. */
    fun answered(): Map<String, Any?>? = close("start")

    /** Fine, rifiuto o chiamata persa. */
    fun ended(): Map<String, Any?>? = close("end")

    private fun close(cmd: String): Map<String, Any?>? {
        pendingName = null
        name = null
        if (!shown) return null
        shown = false
        return linkedMapOf("t" to "call", "cmd" to cmd)
    }

    private fun incoming() = linkedMapOf("t" to "call", "cmd" to "incoming", "name" to name)
}
