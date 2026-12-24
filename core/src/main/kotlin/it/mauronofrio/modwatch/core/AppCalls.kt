package it.mauronofrio.modwatch.core

/**
 * Le chiamate delle app (WhatsApp, Telegram e le sue versioni, Instagram, Signal, Messenger, Teams...).
 * Non passano dal telefono ma da una notifica di categoria "call": in arrivo se lo dice lo stile
 * della notifica (callType 1) o, senza stile, se apre lo schermo intero come una suoneria.
 */
data class CallNotification(
    val key: String,
    val pkg: String,
    val app: String,
    val caller: String?,
    val category: String?,
    val callType: Int,          // Notification.CallStyle: 1 in arrivo, 2 in corso, 3 filtrata, 0 senza stile
    val fullScreen: Boolean,    // ha una schermata intera (la suoneria)
    val actions: List<String>,  // i titoli dei pulsanti
)

enum class CallKind { INCOMING, ONGOING }

fun kindOf(n: CallNotification): CallKind? = when {
    n.category != "call" -> null
    n.callType == 1 -> CallKind.INCOMING
    n.callType >= 2 -> CallKind.ONGOING
    n.fullScreen -> CallKind.INCOMING
    else -> CallKind.ONGOING
}

// Nelle lingue dell'app: italiano, inglese, spagnolo, francese, tedesco, portoghese, russo, cinese, giapponese
private val decline = Regex("rifiut|declin|reject|ignor|riaggancia|hang ?up|termina|end call|rechaz|colgar|refus|déclin|rejet|raccroch|" +
    "ablehn|abweis|auflegen|recus|rejeit|desligar|encerrar|отклон|сброс|заверш|拒绝|拒絕|挂断|掛斷|拒否|切断", RegexOption.IGNORE_CASE)
private val answer = Regex("rispond|answer|accept|accett|respond|contest|acept|répond|annehm|antwort|atender|aceit|ответ|принять|接听|接聽|接受",
    RegexOption.IGNORE_CASE)

/**
 * Quale pulsante rifiuta la chiamata, dalle parole del titolo. Serve solo alle app che non usano lo stile di chiamata
 * di Android. Un pulsante che nomina anche la risposta ("Termina e rispondi") non va mai premuto.
 */
fun declineAction(titles: List<String>): Int? =
    titles.indexOfFirst { decline.containsMatchIn(it) && !answer.containsMatchIn(it) }.takeIf { it >= 0 }

/** Una chiamata delle app alla volta verso l'orologio, con l'app da cui arriva ([CallNotification.app], da cui l'icona). */
class AppCalls {
    var ringingKey: String? = null
        private set
    private var caller: String? = null

    fun posted(n: CallNotification): Map<String, Any?>? = when (kindOf(n)) {
        CallKind.INCOMING -> {
            if (ringingKey == n.key && caller == n.caller) null
            else {
                ringingKey = n.key; caller = n.caller
                linkedMapOf("t" to "call", "cmd" to "incoming", "name" to n.caller, "src" to n.app)
            }
        }
        CallKind.ONGOING -> if (ringingKey == n.key) end() else null
        null -> null
    }

    /** Notifica sparita: rifiutata, persa o finita. */
    fun removed(key: String): Map<String, Any?>? = if (key == ringingKey) end() else null

    private fun end(): Map<String, Any?> {
        ringingKey = null; caller = null
        return linkedMapOf("t" to "call", "cmd" to "end")
    }
}
