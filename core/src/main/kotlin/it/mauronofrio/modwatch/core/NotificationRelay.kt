package it.mauronofrio.modwatch.core

/** Una notifica del telefono, ridotta a ciò che serve all'orologio. [app] è il nome come lo mostra Android. */
data class PhoneNotification(
    val key: String,
    val pkg: String,
    val app: String,
    val title: String?,
    val text: String?,
    val sender: String? = null,
    val ongoing: Boolean = false,
    val groupSummary: Boolean = false,
    val category: String? = null,
    val canReply: Boolean = false,      // la notifica ha una risposta (WhatsApp, Telegram...)
)

/**
 * Decide quali notifiche arrivano all'orologio e con quale numero.
 * Android ripubblica spesso la stessa notifica (per esempio per aggiornare l'ora): si inoltra solo
 * se il contenuto cambia, sempre con lo stesso numero, così ModWatch sostituisce la precedente.
 */
class NotificationRelay(private val ownPackage: String) {
    private val ids = HashMap<String, Int>()
    private val sent = HashMap<String, String>()     // chiave -> contenuto inoltrato
    private var nextId = 1

    fun posted(n: PhoneNotification, allowed: (String) -> Boolean): Map<String, Any?>? {
        if (n.ongoing || n.groupSummary || n.category == "call" || n.pkg == ownPackage || !allowed(n.pkg)) return null
        val title = n.title?.trim().orEmpty().take(TITLE_MAX)
        val body = n.text?.trim().orEmpty().take(BODY_MAX)
        if (title.isEmpty() && body.isEmpty()) return null
        val content = "$title\u0000$body\u0000${n.sender}"
        if (sent[n.key] == content) return null
        sent[n.key] = content
        val id = ids.getOrPut(n.key) { nextId++ }
        return linkedMapOf("t" to "notify", "id" to id, "src" to n.app, "title" to title, "body" to body, "sender" to n.sender,
            "reply" to if (n.canReply) true else null)
    }

    /** La notifica del telefono a cui corrisponde il numero usato sull'orologio. */
    fun keyOf(id: Int): String? = ids.entries.firstOrNull { it.value == id }?.key

    /** Notifica chiusa o letta sul telefono: l'orologio lo sa solo se l'aveva ricevuta. */
    fun removed(key: String): Map<String, Any?>? {
        if (sent.remove(key) == null) return null
        return linkedMapOf("t" to "notify-", "id" to ids.remove(key))
    }

    companion object {
        const val TITLE_MAX = 80
        const val BODY_MAX = 400
    }
}
