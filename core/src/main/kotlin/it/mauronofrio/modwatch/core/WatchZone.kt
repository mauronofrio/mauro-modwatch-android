package it.mauronofrio.modwatch.core

import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.zone.ZoneOffsetTransition
import java.time.zone.ZoneOffsetTransitionRule

// Fuso orario per l'orologio, con la regola dell'ora legale: così cambia ora da solo, alla data giusta,
// anche se resta collegato per giorni o se il telefono non c'è

/** La data della regola in [year] prima di applicare l'ora (che, espressa in UTC, può cadere il giorno prima). */
private fun ZoneOffsetTransitionRule.day(year: Int): LocalDate =
    if (dayOfMonthIndicator > 0) LocalDate.of(year, month, dayOfMonthIndicator).with(TemporalAdjusters.nextOrSame(dayOfWeek))
    else LocalDate.of(year, month, 1).with(TemporalAdjusters.lastInMonth(dayOfWeek))

/**
 * Un passaggio come lo vuole E.setDST: quale settimana (0-3, 4 l'ultima), giorno della settimana, mese (da 0),
 * giorni da aggiungere, minuti dalla mezzanotte. "Il venerdì dal 23 in poi" diventa "il quarto giovedì, più un giorno".
 */
private fun ZoneOffsetTransitionRule.fields(year: Int): List<Int>? {
    // "Domenica dal 25 marzo in poi" è l'ultima domenica: Java la scrive in entrambi i modi
    val dom = dayOfMonthIndicator.let { if (it == month.maxLength() - 6 && month != Month.FEBRUARY) -1 else it }
    if (dayOfWeek == null || dom < -1) return null
    val shift = if (dom > 0) (dom - 1) % 7 else 0
    val wall = createTransition(year).dateTimeBefore
    val days = ChronoUnit.DAYS.between(day(year), wall.toLocalDate()).toInt()
    return listOf(if (dom > 0) (dom - 1) / 7 else 4, dayOfWeek.minus(shift.toLong()).value % 7, month.value - 1,
        shift + days, wall.hour * 60 + wall.minute)
}

/**
 * Il fuso [zone] come oggetto JavaScript: {d:[argomenti di E.setDST]} con l'ora legale, {z:ore} senza.
 * Dove la regola non è annuale (per esempio in Marocco) vale lo scarto di [now]: l'app lo rimanda quando cambia.
 */
fun watchZone(zone: ZoneId, now: Instant): String {
    val fixed = "{z:${zone.rules.getOffset(now).totalSeconds / 3600.0}}"
    val rules = zone.rules.transitionRules
    val next: ZoneOffsetTransition? = zone.rules.nextTransition(now)
    if (rules.size != 2 || next == null) return fixed
    val year = next.dateTimeBefore.year
    // Regole valide solo da un anno futuro: per ora no
    if (rules.none { it.createTransition(year) == next }) return fixed
    val start = rules.firstOrNull { it.offsetAfter.totalSeconds > it.offsetBefore.totalSeconds } ?: return fixed
    val end = rules.first { it != start }
    val from = start.fields(year) ?: return fixed
    val to = end.fields(year) ?: return fixed
    val standard = start.offsetBefore.totalSeconds
    if (end.offsetAfter.totalSeconds != standard) return fixed
    return (listOf((start.offsetAfter.totalSeconds - standard) / 60, standard / 60) + from + to).joinToString(",", "{d:[", "]}")
}

/**
 * Ora e fuso orario. Il fuso si salva in modwatch.tz.json, che ModWatch rilegge a ogni avvio, e lo scarto di adesso
 * nelle impostazioni del Bangle (per le altre app); si scrive solo ciò che cambia, per non consumare la flash.
 * Chi sull'orologio ha scelto "Italia" resta con quella.
 */
fun setTime(epochMs: Long, zone: ZoneId): String {
    val now = Instant.ofEpochMilli(epochMs)
    val hours = zone.rules.getOffset(now).totalSeconds / 3600.0
    return "setTime(${epochMs / 1000});(function(){var S=require(\"Storage\"),F=\"modwatch.tz.json\",z=${watchZone(zone, now)}," +
        "s=S.readJSON(\"setting.json\",1);" +
        "if((S.readJSON(\"modwatch.json\",1)||{}).tz==\"it\")return;" +
        "if(z.d)E.setDST.apply(E,z.d);else E.setTimeZone(z.z);" +
        "if(s&&s.timezone!==$hours){s.timezone=$hours;S.writeJSON(\"setting.json\",s);}" +
        "if(JSON.stringify(S.readJSON(F,1))!=JSON.stringify(z)){S.writeJSON(F,z);if(global.syncSched)syncSched();}})();"
}
