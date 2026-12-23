package it.mauronofrio.modwatch.core

import java.time.LocalDate
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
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
    "Bluetooth.println(JSON.stringify({t:\"ver\",fw:process.env.VERSION,hw:process.env.HWVERSION," +
        "mw:(require(\"Storage\").readJSON(\"modwatch.info\",1)||{}).version}));" +
        "Bluetooth.println(JSON.stringify({t:\"status\",bat:E.getBattery(),chg:Bangle.isCharging()?1:0}));"

/** Una domanda all'orologio: risponde con {t:"mwr",id,v} (vedi [WatchMessage.Reply]). */
fun query(id: Int, expr: String) = "Bluetooth.println(JSON.stringify({t:\"mwr\",id:$id,v:($expr)}))"

/** Un messaggio arrivato dall'orologio. */
sealed interface WatchMessage {
    data class Status(val battery: Int, val charging: Boolean) : WatchMessage
    /** Firmware e versione di ModWatch installata (null se non c'è). */
    data class Version(val firmware: String, val modwatch: String? = null) : WatchMessage
    /** La risposta a una domanda ([query]): il valore come testo JSON, null se non c'è. */
    data class Reply(val id: Int, val value: String?) : WatchMessage
    /** Un comando per la chiamata dall'orologio, per esempio "REJECT". */
    data class Call(val action: String) : WatchMessage
    /** Azione su una notifica dall'orologio: DISMISS (eliminata). */
    data class NotifyAction(val id: Int, val action: String, val msg: String?) : WatchMessage
    /** L'orologio cerca il telefono (true) o smette (false). */
    data class FindPhone(val on: Boolean) : WatchMessage
    /** Comando della musica: play, pause, next, previous, volumeup, volumedown. */
    data class Music(val command: String) : WatchMessage
    /** L'orologio chiede il meteo (anche le previsioni). */
    data object WeatherRequest : WatchMessage
    /** Blocchi di salute di un giorno, dal blocco [first] in poi, nel formato HEALTH2 (vedi [decodeDay]). */
    class HealthDay(val date: LocalDate, val first: Int, val data: ByteArray) : WatchMessage
    /** Fine della risposta ai blocchi di salute; [off]: l'orologio non manda dati (impostazione spenta). */
    data class HealthEnd(val off: Boolean) : WatchMessage
    data class Other(val type: String) : WatchMessage
}

private val json = Json { isLenient = false }

/** Interpreta una riga dell'orologio; null se non è un messaggio (eco, prompt, testo rotto). */
fun parseLine(line: String): WatchMessage? {
    // Il prompt della console (">") può precedere il messaggio, per esempio dopo reset()
    val start = line.indexOf('{')
    if (start < 0 || line.substring(0, start).any { it != '>' && !it.isWhitespace() }) return null
    val o = runCatching { json.parseToJsonElement(line.substring(start)) as? JsonObject }.getOrNull() ?: return null
    fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
    val type = str("t") ?: return null
    return when (type) {
        "status" -> {
            val bat = (o["bat"] as? JsonPrimitive)?.intOrNull ?: return null
            val chg = o["chg"] as? JsonPrimitive
            WatchMessage.Status(bat, chg?.booleanOrNull ?: (chg?.intOrNull == 1))
        }
        "ver" -> WatchMessage.Version(str("fw") ?: return null, str("mw"))
        "call" -> WatchMessage.Call(str("n") ?: return null)
        "notify" -> WatchMessage.NotifyAction((o["id"] as? JsonPrimitive)?.intOrNull ?: return null, str("n") ?: return null, str("msg"))
        "findPhone" -> WatchMessage.FindPhone((o["n"] as? JsonPrimitive)?.booleanOrNull ?: return null)
        "music" -> WatchMessage.Music(str("n") ?: return null)
        "weather" -> WatchMessage.WeatherRequest
        "mwh" -> if (o["end"] != null) WatchMessage.HealthEnd((o["off"] as? JsonPrimitive)?.intOrNull == 1) else runCatching {
            fun int(k: String) = (o[k] as JsonPrimitive).int
            val k = int("k")
            require(k in 0..143)
            WatchMessage.HealthDay(LocalDate.of(int("y"), int("m"), int("d")), k, Base64.getDecoder().decode(str("b")!!))
        }.getOrNull()
        "mwr" -> WatchMessage.Reply((o["id"] as? JsonPrimitive)?.intOrNull ?: return null, o["v"]?.toString())
        else -> WatchMessage.Other(type)
    }
}
