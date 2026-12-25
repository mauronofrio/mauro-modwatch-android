package it.mauronofrio.modwatch.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// Salute: l'orologio registra un blocco ogni 10 minuti (formato HEALTH2 del sistema del Bangle),
// il telefono li chiede (mwhealth), li conserva e ne fa giorni, mesi, anni e notti.

/**
 * Un blocco da 10 minuti, nell'ora locale dell'orologio.
 * [bpmMin]/[bpmMax] 0 = battito non misurato. [activity]: 0 sconosciuta, 1 non indossato, 2 cammino,
 * 3 esercizio, 4 sonno leggero, 5 sonno profondo.
 */
data class HealthBlock(
    val start: LocalDateTime, val steps: Int, val bpmMin: Int, val bpmMax: Int, val movement: Int, val activity: Int,
)

/**
 * La domanda all'orologio: tutti i blocchi da [from] in poi; l'orologio non va oltre 7 giorni. [from] è un'ora locale
 * dell'orologio, come quelle dei blocchi: l'istante lo calcola lui, perché il suo fuso può non essere quello del telefono.
 */
fun healthRequest(from: LocalDateTime): String =
    "GB({t:\"mwhealth\",from:+new Date(${from.year},${from.monthValue - 1},${from.dayOfMonth},${from.hour},${from.minute})})"

/**
 * Da dove chiedere: dal blocco dopo l'ultimo ricevuto ([last]). Se poi l'ora locale è tornata indietro (viaggio verso
 * ovest) si riparte da quando si era chiesto l'ultima volta ([synced], nell'ora locale di adesso): quelle ore si ripetono.
 */
fun healthFrom(last: LocalDateTime?, synced: LocalDateTime?, now: LocalDateTime): LocalDateTime {
    if (last == null) return now.minusDays(7)
    val next = last.plusMinutes(10)
    val s = synced?.let { it.truncatedTo(ChronoUnit.HOURS).plusMinutes(it.minute / 10 * 10L) }
    return if (s != null && s < next) s else next
}

/** Misura del battito: 0 spenta, altrimenti ogni quanti minuti (gli stessi valori del menu dell'orologio). */
val HR_CHOICES = listOf(0, 5, 10, 20, 30, 60)
const val HR_QUERY = "global.hrInfo?hrInfo():null"
fun hrSetCommand(every: Int): String {
    require(every in HR_CHOICES) { "Frequenza non ammessa: $every" }
    return "hrSet($every)"
}

/** Obiettivo dei passi: da 1.000 a 30.000, a passi di 500 (come il menu Passi dell'orologio). */
const val GOAL_MIN = 1000
const val GOAL_MAX = 30000
const val GOAL_STEP = 500
fun clampGoal(n: Int): Int = (Math.round(n.toDouble() / GOAL_STEP).toInt() * GOAL_STEP).coerceIn(GOAL_MIN, GOAL_MAX)
fun goalSetCommand(goal: Int): String {
    require(goal == clampGoal(goal)) { "Obiettivo non ammesso: $goal" }
    return "goalSet($goal)"
}

private const val RECORD = 10
private const val BLOCKS = 144

/** I blocchi di un giorno a partire dal blocco [first] (0-143): senza i vuoti, battito sotto 31 = non misurato. */
fun decodeDay(date: LocalDate, first: Int, data: ByteArray): List<HealthBlock> {
    val out = ArrayList<HealthBlock>()
    var k = first
    var p = 0
    while (p + RECORD <= data.size && k < BLOCKS) {
        fun b(i: Int) = data[p + i].toInt() and 0xFF
        if (b(0) != 0xFF || b(1) != 0xFF) {
            var mn = b(2)
            var mx = b(3)
            if (mx < 31) { mn = 0; mx = 0 } else if (mn < 31) mn = mx
            out += HealthBlock(date.atStartOfDay().plusMinutes(10L * k), b(0) * 256 + b(1), mn, mx, b(4), b(7) shr 5)
        }
        k++
        p += RECORD
    }
    return out
}

/** Lo stesso blocco da due orologi: si tiene quello con più passi (a parità l'ultimo arrivato). */
fun merge(old: HealthBlock?, new: HealthBlock): HealthBlock = if (old != null && old.steps > new.steps) old else new

// --- Passi -------------------------------------------------------

fun stepsByHour(blocks: List<HealthBlock>, day: LocalDate): IntArray {
    val h = IntArray(24)
    for (b in blocks) if (b.start.toLocalDate() == day) h[b.start.hour] += b.steps
    return h
}

fun stepsByDay(blocks: List<HealthBlock>, month: YearMonth): IntArray {
    val d = IntArray(month.lengthOfMonth())
    for (b in blocks) if (YearMonth.from(b.start) == month) d[b.start.dayOfMonth - 1] += b.steps
    return d
}

/** Per ogni mese la media dei passi al giorno, contando solo i giorni con dati. */
fun stepsByMonth(blocks: List<HealthBlock>, year: Int): IntArray {
    val sum = LongArray(12)
    val days = Array(12) { HashSet<Int>() }
    for (b in blocks) if (b.start.year == year) {
        val m = b.start.monthValue - 1
        sum[m] += b.steps.toLong()
        days[m] += b.start.dayOfMonth
    }
    return IntArray(12) { if (days[it].isEmpty()) 0 else Math.round(sum[it].toDouble() / days[it].size).toInt() }
}

// --- Battito -----------------------------------------------------

data class HrDay(val avg: Int, val min: Int, val max: Int, val byHour: IntArray)

private fun HealthBlock.bpm() = (bpmMin + bpmMax) / 2.0

private fun average(blocks: Iterable<HealthBlock>): Int {
    var s = 0.0
    var n = 0
    for (b in blocks) if (b.bpmMax > 0) { s += b.bpm(); n++ }
    return if (n == 0) 0 else Math.round(s / n).toInt()
}

/** Media, minimo e massimo del giorno, e la media di ogni ora; null se quel giorno non c'è battito. */
fun hrDay(blocks: List<HealthBlock>, day: LocalDate): HrDay? {
    val l = blocks.filter { it.start.toLocalDate() == day && it.bpmMax > 0 }
    if (l.isEmpty()) return null
    val byHour = IntArray(24) { h -> average(l.filter { it.start.hour == h }) }
    return HrDay(average(l), l.minOf { it.bpmMin }, l.maxOf { it.bpmMax }, byHour)
}

fun hrByDay(blocks: List<HealthBlock>, month: YearMonth): IntArray {
    val g = blocks.filter { YearMonth.from(it.start) == month }.groupBy { it.start.dayOfMonth }
    return IntArray(month.lengthOfMonth()) { average(g[it + 1].orEmpty()) }
}

fun hrByMonth(blocks: List<HealthBlock>, year: Int): IntArray {
    val g = blocks.filter { it.start.year == year }.groupBy { it.start.monthValue }
    return IntArray(12) { average(g[it + 1].orEmpty()) }
}

// --- Sonno -------------------------------------------------------

/**
 * La notte che finisce il giorno [day]: [stages] un valore per blocco da [start] a [end]
 * (0 sveglio, 1 leggero, 2 profondo); [deep], [light], [awake] in minuti.
 */
data class Night(
    val start: LocalDateTime, val end: LocalDateTime, val stages: IntArray, val deep: Int, val light: Int, val awake: Int,
)

private const val WINDOW = 108                         // dalle 18 del giorno prima a mezzogiorno

/** Stesse regole dell'orologio (night() in 58-history.js). */
fun night(blocks: List<HealthBlock>, day: LocalDate): Night? =
    night(blocks.filter { it.start.toLocalDate() == day || it.start.toLocalDate() == day.minusDays(1) }.groupBy { it.start.toLocalDate() }, day)

private fun night(byDate: Map<LocalDate, List<HealthBlock>>, day: LocalDate): Night? {
    val s = IntArray(WINDOW)
    // Per posizione nel giorno, non per tempo trascorso: col cambio dell'ora i conti restano giusti
    fun put(date: LocalDate, from: Int, to: Int, offset: Int) {
        for (b in byDate[date].orEmpty()) {
            val k = b.start.hour * 6 + b.start.minute / 10
            if (k in from until to) s[k + offset] = when (b.activity) { 5 -> 2; 4 -> 1; else -> 0 }
        }
    }
    put(day.minusDays(1), 108, 144, -108)
    put(day, 0, 72, 36)
    // Il sonno principale è il tratto più lungo; un risveglio fino a un'ora non lo interrompe
    var bestA = -1
    var bestZ = -1
    var a = -1
    var last = -1
    for (i in 0..WINDOW) {
        if (i < WINDOW && s[i] != 0) { if (a < 0) a = i; last = i }
        else if (a >= 0 && (i == WINDOW || i - last > 6)) {
            if (bestA < 0 || last - a > bestZ - bestA) { bestA = a; bestZ = last }
            a = -1
        }
    }
    if (bestA < 0 || bestZ - bestA < 11) return null   // meno di due ore: non è una notte
    val stages = s.copyOfRange(bestA, bestZ + 1)
    val origin = day.minusDays(1).atTime(18, 0)
    return Night(
        origin.plusMinutes(10L * bestA), origin.plusMinutes(10L * (bestZ + 1)), stages,
        deep = stages.count { it == 2 } * 10, light = stages.count { it == 1 } * 10, awake = stages.count { it == 0 } * 10,
    )
}

/** Minuti dormiti (leggero + profondo) per la notte che finisce ogni giorno del mese. */
fun sleepByDay(blocks: List<HealthBlock>, month: YearMonth): IntArray {
    val byDate = blocks.groupBy { it.start.toLocalDate() }
    return IntArray(month.lengthOfMonth()) { night(byDate, month.atDay(it + 1))?.let { n -> n.deep + n.light } ?: 0 }
}

/** Per ogni mese la media dei minuti dormiti per notte, contando solo le notti trovate. */
fun sleepByMonth(blocks: List<HealthBlock>, year: Int): IntArray {
    val byDate = blocks.groupBy { it.start.toLocalDate() }
    return IntArray(12) { m ->
        val month = YearMonth.of(year, m + 1)
        val n = (1..month.lengthOfMonth()).mapNotNull { night(byDate, month.atDay(it)) }
        if (n.isEmpty()) 0 else n.sumOf { it.deep + it.light } / n.size
    }
}

/** Vero se, passati [sinceMs] dall'ultima richiesta dei dati di salute, conviene approfittare di un messaggio dell'orologio. */
fun healthDue(sinceMs: Long) = sinceMs >= 5 * 60_000L
