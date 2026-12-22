package it.mauronofrio.modwatch.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

// Testo e messaggi scambiati con ModWatch

/**
 * Una stringa JavaScript valida per l'orologio, tra virgolette.
 * Il canale è a 8 bit: ciò che potrebbe essere scambiato per un comando (DLE), per un controllo
 * o per l'inizio di un carattere UTF-8 si scrive come \xNN; oltre il latin-1 come \uNNNN.
 */
fun jsString(s: String): String {
    val out = StringBuilder("\"")
    for (c in s) {
        val n = c.code
        when {
            c == '\n' -> out.append("\\n")
            c == '\t' -> out.append("\\t")
            c == '\b' -> out.append("\\b")
            c == '\u000C' -> out.append("\\f")
            c == '\u000B' -> out.append("\\v")
            c == '"' -> out.append("\\\"")
            c == '\\' -> out.append("\\\\")
            n < 32 || n == 127 || n == 173 || n in 0xC2..0xF4 -> out.append("\\x").append(hex(n, 2))
            n > 255 -> out.append("\\u").append(hex(n, 4))
            else -> out.append(c)
        }
    }
    return out.append('"').toString()
}

private fun hex(n: Int, digits: Int) = n.toString(16).padStart(digits, '0')

private val identifier = Regex("[A-Za-z_$][A-Za-z0-9_$]*")

/** Un messaggio nel formato che ModWatch riceve: GB({chiave:valore,...}). I valori null si omettono. */
fun gb(fields: Map<String, Any?>): String =
    fields.entries.filter { it.value != null }.joinToString(",", "GB({", "})") { (k, v) ->
        (if (identifier.matches(k)) k else jsString(k)) + ":" + when (v) {
            is String -> jsString(v)
            is Number, is Boolean -> v.toString()
            else -> throw IllegalArgumentException("Valore non supportato per $k: $v")
        }
    }

/**
 * Ora e fuso orario. Il fuso si salva anche nelle impostazioni del Bangle (solo se cambiato,
 * per non consumare la flash), così resta giusto dopo un riavvio.
 */
fun setTime(epochMs: Long, tzHours: Double): String =
    "setTime(${epochMs / 1000});E.setTimeZone($tzHours);" +
        "(function(){var S=require(\"Storage\"),s=S.readJSON(\"setting.json\",1);" +
        "if(s&&s.timezone!==$tzHours){s.timezone=$tzHours;S.writeJSON(\"setting.json\",s);}})();"

/**
 * Chiede all'orologio versione e batteria. ModWatch le manda da solo al collegamento, ma prima che
 * il telefono sia pronto ad ascoltare: così arrivano sempre, appena il canale è aperto.
 */
fun requestStatus(): String =
    "Bluetooth.println(JSON.stringify({t:\"ver\",fw:process.env.VERSION,hw:process.env.HWVERSION}));" +
        "Bluetooth.println(JSON.stringify({t:\"status\",bat:E.getBattery(),chg:Bangle.isCharging()?1:0}));"

/** Un messaggio arrivato dall'orologio. */
sealed interface WatchMessage {
    data class Status(val battery: Int, val charging: Boolean) : WatchMessage
    data class Version(val firmware: String) : WatchMessage
    /** Un comando per la chiamata dall'orologio, per esempio "REJECT". */
    data class Call(val action: String) : WatchMessage
    data class Other(val type: String) : WatchMessage
}

private val json = Json { isLenient = false }

/** Interpreta una riga dell'orologio; null se non è un messaggio (eco, prompt, testo rotto). */
fun parseLine(line: String): WatchMessage? {
    if (!line.startsWith("{")) return null
    val o = runCatching { json.parseToJsonElement(line) as? JsonObject }.getOrNull() ?: return null
    fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
    val type = str("t") ?: return null
    return when (type) {
        "status" -> {
            val bat = (o["bat"] as? JsonPrimitive)?.intOrNull ?: return null
            val chg = o["chg"] as? JsonPrimitive
            WatchMessage.Status(bat, chg?.booleanOrNull ?: (chg?.intOrNull == 1))
        }
        "ver" -> WatchMessage.Version(str("fw") ?: return null)
        "call" -> WatchMessage.Call(str("n") ?: return null)
        else -> WatchMessage.Other(type)
    }
}
