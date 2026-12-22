package it.mauronofrio.modwatch.core

/**
 * Titolo e testo di un messaggio. Nei gruppi il titolo è il nome del gruppo e il testo
 * comincia con chi ha scritto ("Mario: Arrivo alle 8"); nelle chat private resta com'è.
 */
fun messageText(conversation: String?, isGroup: Boolean, sender: String?, text: String?): Pair<String?, String?> =
    if (isGroup && !sender.isNullOrBlank()) conversation to "$sender: ${text.orEmpty()}" else conversation to text
