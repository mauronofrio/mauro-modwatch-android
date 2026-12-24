package it.mauronofrio.modwatch.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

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
)

/**
 * Decide quali notifiche arrivano all'orologio e con quale numero.
 * Android ripubblica spesso la stessa notifica (per esempio per aggiornare l'ora): si inoltra solo
 * se il contenuto cambia, sempre con lo stesso numero, così ModWatch sostituisce la precedente.
 *
 * L'orologio conserva le notifiche anche quando l'app si riavvia: un numero riusato ne indicherebbe un'altra.
 * Per questo si riparte da [firstId], ogni volta più alto (l'ora in secondi), e da ciò che era già inoltrato
 * ([saved], il risultato di [save]).
 */
class NotificationRelay(private val ownPackage: String, firstId: Int = 1, saved: String? = null) {
    /** Una notifica inoltrata: il suo numero e l'impronta del contenuto (il testo non si salva). */
    @Serializable
    private class Sent(val id: Int, val content: Int)

    private val sent = HashMap<String, Sent>()       // per chiave della notifica
    private var nextId: Int

    init {
        saved?.let { s -> runCatching { sent.putAll(Json.decodeFromString(serializer, s)) } }
        nextId = maxOf(firstId, (sent.values.maxOfOrNull { it.id } ?: 0) + 1)
    }

    fun save(): String = Json.encodeToString(serializer, sent)

    fun posted(n: PhoneNotification, allowed: (String) -> Boolean): Map<String, Any?>? {
        if (n.ongoing || n.groupSummary || n.category == "call" || n.pkg == ownPackage || !allowed(n.pkg)) return null
        val title = n.title?.trim().orEmpty().take(TITLE_MAX)
        val body = n.text?.trim().orEmpty().take(BODY_MAX)
        if (title.isEmpty() && body.isEmpty()) return null
        val content = "$title\u0000$body\u0000${n.sender}".hashCode()
        val old = sent[n.key]
        if (old?.content == content) return null
        val id = old?.id ?: nextId++
        sent[n.key] = Sent(id, content)
        return linkedMapOf("t" to "notify", "id" to id, "src" to n.app, "title" to title, "body" to body, "sender" to n.sender)
    }

    /** La notifica del telefono a cui corrisponde il numero usato sull'orologio. */
    fun keyOf(id: Int): String? = sent.entries.firstOrNull { it.value.id == id }?.key

    /** Notifica chiusa o letta sul telefono: l'orologio lo sa solo se l'aveva ricevuta. */
    fun removed(key: String): Map<String, Any?>? {
        val s = sent.remove(key) ?: return null
        return linkedMapOf("t" to "notify-", "id" to s.id)
    }

    /** All'avvio restano solo le notifiche ancora presenti ([active]): le altre sono state chiuse nel frattempo. */
    fun keepOnly(active: Set<String>): List<Map<String, Any?>> = (sent.keys - active).mapNotNull(::removed)

    companion object {
        private val serializer = MapSerializer(String.serializer(), Sent.serializer())
        const val TITLE_MAX = 80
        const val BODY_MAX = 400
    }
}
