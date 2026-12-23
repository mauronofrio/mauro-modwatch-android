package it.mauronofrio.modwatch.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.mauronofrio.modwatch.AppSettings
import it.mauronofrio.modwatch.R
import it.mauronofrio.modwatch.core.GOAL_MAX
import it.mauronofrio.modwatch.core.GOAL_MIN
import it.mauronofrio.modwatch.core.GOAL_STEP
import it.mauronofrio.modwatch.core.HealthBlock
import it.mauronofrio.modwatch.core.clampGoal
import it.mauronofrio.modwatch.core.goalSetCommand
import it.mauronofrio.modwatch.link.WatchHub
import kotlinx.coroutines.launch
import it.mauronofrio.modwatch.core.HrDay
import it.mauronofrio.modwatch.core.Night
import it.mauronofrio.modwatch.core.hrByDay
import it.mauronofrio.modwatch.core.hrByMonth
import it.mauronofrio.modwatch.core.hrDay
import it.mauronofrio.modwatch.core.night
import it.mauronofrio.modwatch.core.sleepByDay
import it.mauronofrio.modwatch.core.sleepByMonth
import it.mauronofrio.modwatch.core.stepsByDay
import it.mauronofrio.modwatch.core.stepsByHour
import it.mauronofrio.modwatch.core.stepsByMonth
import it.mauronofrio.modwatch.health.HealthDb
import it.mauronofrio.modwatch.tr
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Kind { HR, SLEEP, STEPS }     // nell'ordine delle schede
private enum class Period { DAY, MONTH, YEAR }

/** I dati di un periodo, già pronti da disegnare. */
private class Data(
    val bars: IntArray,              // un valore per ora, giorno o mese
    val big: String?,                // il numero principale (null: nessun dato)
    val lines: List<String>,         // le righe sotto
    val hr: HrDay? = null,
    val night: Night? = null,
)

private val SLEEP_COLORS = listOf(Color(0xFFE0605A), Color(0xFF4DD0C0), Color(0xFF3F6FD8))   // sveglio, leggero, profondo

/**
 * Salute: passi, battito e sonno registrati dall'orologio e conservati sul telefono.
 * In ogni tab: giorno (ora per ora), mese (giorno per giorno) o anno (mese per mese), con le frecce per spostarsi.
 */
@Composable
fun HealthScreen(address: String, onBack: () -> Unit, tab: Int = 0) {
    val ctx = LocalContext.current
    val db = remember { HealthDb.get(ctx) }
    val changes by db.changes.collectAsStateWithLifecycle()
    var kind by rememberSaveable { mutableIntStateOf(tab) }
    var period by rememberSaveable { mutableIntStateOf(0) }
    var anchor by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val day = LocalDate.parse(anchor)
    val k = Kind.entries[kind]
    val p = Period.entries[period]
    var data by remember { mutableStateOf<Data?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var goal by remember { mutableIntStateOf(AppSettings.stepGoal(ctx, address)) }
    val states by it.mauronofrio.modwatch.link.WatchHub.states.collectAsStateWithLifecycle()
    val connected = states[address]?.connection == it.mauronofrio.modwatch.link.Connection.CONNECTED

    LaunchedEffect(kind, period, anchor, changes, goal) {
        data = withContext(Dispatchers.IO) { load(db, address, k, p, day, goal) }
    }

    fun shift(n: Long) {
        val d = when (p) { Period.DAY -> day.plusDays(n); Period.MONTH -> day.plusMonths(n); Period.YEAR -> day.plusYears(n) }
        anchor = minOf(d, LocalDate.now()).toString()
    }
    val atEnd = when (p) {
        Period.DAY -> day >= LocalDate.now()
        Period.MONTH -> YearMonth.from(day) >= YearMonth.now()
        Period.YEAR -> day.year >= LocalDate.now().year
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()
        .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TopBar(tr(R.string.health), onBack = onBack) {
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.MoreVert, tr(R.string.more_options)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(tr(R.string.health_clear)) }, onClick = { menu = false; confirm = true })
                }
            }
        }
        TabRow(selectedTabIndex = kind, containerColor = MaterialTheme.colorScheme.background) {
            listOf(R.string.tab_hr, R.string.tab_sleep, R.string.tab_steps).forEachIndexed { i, s ->
                Tab(selected = kind == i, onClick = { kind = i }, text = { Text(tr(s)) },
                    selectedContentColor = MaterialTheme.colorScheme.primary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            listOf(R.string.period_day, R.string.period_month, R.string.period_year).forEachIndexed { i, s ->
                FilterChip(selected = period == i, onClick = { period = i }, label = { Text(tr(s)) })
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { shift(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, tr(R.string.previous)) }
            Text(title(p, day), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            IconButton(onClick = { shift(1) }, enabled = !atEnd) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, tr(R.string.next)) }
        }
        val d = data ?: return@Column
        Section(null) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (d.big == null) {
                    Text(tr(R.string.health_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    return@Column
                }
                Text(d.big, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                d.lines.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Spacer(Modifier.height(8.dp))
                val n = d.night
                if (k == Kind.SLEEP && p == Period.DAY && n != null) {
                    Stages(n)
                    Legend(n)
                } else Bars(d.bars, labels(p, day, d.bars.size),
                    color = if (k == Kind.HR) Color(0xFFE0605A) else MaterialTheme.colorScheme.primary,
                    goal = if (k == Kind.STEPS && p != Period.DAY) goal else null,
                    base = if (k == Kind.HR) 40 else 0)
            }
        }
        if (k == Kind.STEPS) Section(null) { GoalRow(address, connected, goal) { goal = it } }
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(tr(R.string.health_clear)) },
        text = { Text(tr(R.string.health_clear_text)) },
        confirmButton = { TextButton(onClick = { confirm = false; Thread { db.clear(address) }.start() }) { Text(tr(R.string.delete)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(tr(R.string.cancel)) } },
    )
}

private fun load(db: HealthDb, address: String, k: Kind, p: Period, day: LocalDate, goal: Int): Data {
    val nf = NumberFormat.getIntegerInstance()
    val (from, to) = when (p) {
        Period.DAY -> day.minusDays(1) to day.plusDays(1)
        Period.MONTH -> YearMonth.from(day).atDay(1).minusDays(1) to YearMonth.from(day).atEndOfMonth().plusDays(1)
        Period.YEAR -> LocalDate.of(day.year, 1, 1).minusDays(1) to LocalDate.of(day.year + 1, 1, 1)
    }
    val l: List<HealthBlock> = db.range(address, from.atStartOfDay(), to.atStartOfDay())
    val month = YearMonth.from(day)
    fun avg(v: IntArray) = v.filter { it > 0 }.let { if (it.isEmpty()) 0 else it.sum() / it.size }
    return when (k) {
        Kind.STEPS -> when (p) {
            Period.DAY -> stepsByHour(l, day).let { h ->
                val s = h.sum()
                Data(h, if (l.none { it.start.toLocalDate() == day }) null else tr(R.string.steps_value, nf.format(s)),
                    listOf(tr(R.string.steps_goal, nf.format(goal), if (goal > 0) s * 100 / goal else 0)))
            }
            Period.MONTH -> stepsByDay(l, month).let { v ->
                Data(v, if (v.all { it == 0 }) null else tr(R.string.steps_value, nf.format(v.sum())),
                    listOf(tr(R.string.per_day_avg, nf.format(avg(v))), tr(R.string.best_day, nf.format(v.max()))))
            }
            Period.YEAR -> stepsByMonth(l, day.year).let { v ->
                val total = l.filter { it.start.year == day.year }.sumOf { it.steps.toLong() }
                Data(v, if (v.all { it == 0 }) null else tr(R.string.steps_value, nf.format(total)),
                    listOf(tr(R.string.per_day_avg, nf.format(avg(v)))))
            }
        }
        Kind.HR -> when (p) {
            Period.DAY -> hrDay(l, day).let { h ->
                Data(h?.byHour ?: IntArray(24), h?.let { tr(R.string.bpm_value, it.avg) },
                    h?.let { listOf(tr(R.string.hr_range, it.min, it.max)) } ?: emptyList(), hr = h)
            }
            Period.MONTH -> hrByDay(l, month).let { v ->
                Data(v, if (v.all { it == 0 }) null else tr(R.string.bpm_value, avg(v)),
                    listOf(tr(R.string.hr_month_range, v.filter { it > 0 }.minOrNull() ?: 0, v.max())))
            }
            Period.YEAR -> hrByMonth(l, day.year).let { v ->
                Data(v, if (v.all { it == 0 }) null else tr(R.string.bpm_value, avg(v)), listOf(tr(R.string.hr_year)))
            }
        }
        Kind.SLEEP -> when (p) {
            Period.DAY -> night(l, day).let { n ->
                val t = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                Data(IntArray(0), n?.let { hm(it.deep + it.light) },
                    n?.let { listOf(tr(R.string.sleep_span, it.start.format(t), it.end.format(t))) } ?: emptyList(), night = n)
            }
            Period.MONTH -> sleepByDay(l, month).let { v ->
                Data(v, if (v.all { it == 0 }) null else hm(avg(v)), listOf(tr(R.string.per_night_avg)))
            }
            Period.YEAR -> sleepByMonth(l, day.year).let { v ->
                Data(v, if (v.all { it == 0 }) null else hm(avg(v)), listOf(tr(R.string.per_night_avg)))
            }
        }
    }
}

private fun hm(min: Int) = tr(R.string.duration_hm, min / 60, min % 60)

private fun title(p: Period, day: LocalDate): String = when (p) {
    Period.DAY -> when (day) {
        LocalDate.now() -> tr(R.string.today)
        LocalDate.now().minusDays(1) -> tr(R.string.yesterday)
        else -> day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
    }
    Period.MONTH -> day.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault())).replaceFirstChar { it.titlecase() }
    Period.YEAR -> day.year.toString()
}

/** Le scritte sotto le barre: alcune ore, alcuni giorni, l'iniziale dei mesi. */
private fun labels(p: Period, day: LocalDate, n: Int): Map<Int, String> = when (p) {
    Period.DAY -> listOf(0, 6, 12, 18).associateWith { it.toString() }
    Period.MONTH -> (0 until n).filter { it == 0 || (it + 1) % 5 == 0 }.associateWith { (it + 1).toString() }
    Period.YEAR -> (0 until 12).associateWith {
        java.time.Month.of(it + 1).getDisplayName(TextStyle.NARROW_STANDALONE, Locale.getDefault())
    }
}

/** Istogramma: [base] è il valore alla linea di fondo, [goal] una linea tratteggiata. */
@Composable
private fun Bars(v: IntArray, labels: Map<Int, String>, color: Color, goal: Int?, base: Int) {
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val lineColor = MaterialTheme.colorScheme.outline
    val px = with(LocalDensity.current) { 11.sp.toPx() }
    Canvas(Modifier.fillMaxWidth().height(170.dp)) {
        val chartH = size.height - px * 1.8f
        val top = maxOf(v.maxOrNull() ?: 0, goal ?: 0, base + 1)
        val w = size.width / v.size
        v.forEachIndexed { i, x ->
            if (x <= base) return@forEachIndexed
            val h = maxOf(2f, chartH * (x - base) / (top - base))
            drawRect(color, Offset(i * w + w * 0.15f, chartH - h), Size(w * 0.7f, h))
        }
        drawLine(lineColor, Offset(0f, chartH), Offset(size.width, chartH), 1.dp.toPx())
        if (goal != null && goal > base) {
            val y = chartH - chartH * (goal - base) / (top - base)
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        }
        val paint = Paint().apply { this.color = textColor.toArgb(); textSize = px; textAlign = Paint.Align.CENTER; isAntiAlias = true }
        drawIntoCanvas { c -> labels.forEach { (i, s) -> c.nativeCanvas.drawText(s, i * w + w / 2, size.height - px * 0.3f, paint) } }
    }
}

/** La notte: un blocco per 10 minuti, più in basso quanto più è profondo. */
@Composable
private fun Stages(n: Night) {
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val px = with(LocalDensity.current) { 11.sp.toPx() }
    val t = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    Canvas(Modifier.fillMaxWidth().height(130.dp)) {
        val chartH = size.height - px * 1.8f
        val w = size.width / n.stages.size
        val row = chartH / 3
        n.stages.forEachIndexed { i, s ->
            drawRect(SLEEP_COLORS[s], Offset(i * w, row * s), Size(w + 0.5f, chartH - row * s))
        }
        val paint = Paint().apply { color = textColor.toArgb(); textSize = px; isAntiAlias = true }
        drawIntoCanvas { c ->
            paint.textAlign = Paint.Align.LEFT; c.nativeCanvas.drawText(n.start.format(t), 0f, size.height - px * 0.3f, paint)
            paint.textAlign = Paint.Align.RIGHT; c.nativeCanvas.drawText(n.end.format(t), size.width, size.height - px * 0.3f, paint)
        }
    }
}

@Composable
private fun Legend(n: Night) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    listOf(Triple(2, R.string.sleep_deep, n.deep), Triple(1, R.string.sleep_light, n.light), Triple(0, R.string.sleep_awake, n.awake))
        .forEach { (s, name, min) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(SLEEP_COLORS[s], CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(tr(name), modifier = Modifier.weight(1f))
                Text(hm(min), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
}

/**
 * Nella schermata dell'orologio: una riga per passi, battito e sonno con il valore di oggi.
 * Il tocco apre la sezione Salute sulla scheda corrispondente (0 battito, 1 sonno, 2 passi).
 */
@Composable
fun HealthSection(address: String, connected: Boolean, onOpen: (Int) -> Unit) {
    val ctx = LocalContext.current
    val db = remember { HealthDb.get(ctx) }
    val changes by db.changes.collectAsStateWithLifecycle()
    var values by remember { mutableStateOf(listOf<String?>(null, null, null)) }
    var goal by remember { mutableIntStateOf(AppSettings.stepGoal(ctx, address)) }
    LaunchedEffect(changes, goal) {
        values = withContext(Dispatchers.IO) {
            val today = LocalDate.now()
            val nf = NumberFormat.getIntegerInstance()
            val l = db.range(address, today.minusDays(1).atStartOfDay(), today.plusDays(1).atStartOfDay())
            val steps = l.filter { it.start.toLocalDate() == today }
            listOf(
                hrDay(l, today)?.let { tr(R.string.bpm_value, it.avg) + " (${it.min}–${it.max})" },
                night(l, today)?.let { hm(it.deep + it.light) },
                if (steps.isEmpty()) null else tr(R.string.steps_of, nf.format(steps.sumOf { it.steps }), nf.format(goal)),
            )
        }
    }
    Section(tr(R.string.health)) {
        // Battito, sonno, passi: l'obiettivo dei passi sta subito sotto i passi. [i] è la scheda (0 battito, 1 sonno, 2 passi)
        listOf(
            Triple(0, R.drawable.ic_heart, Color(0xFFE0605A)),
            Triple(1, R.drawable.ic_moon, Color(0xFF4DD0C0)),
            Triple(2, R.drawable.ic_steps, MaterialTheme.colorScheme.primary),
        ).forEach { (i, icon, color) ->
            val name = listOf(R.string.tab_hr, R.string.tab_sleep, R.string.tab_steps)[i]
            Row(Modifier.fillMaxWidth().clickable { onOpen(i) }.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(androidx.compose.ui.res.painterResource(icon), null, tint = color, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Text(tr(name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(values[i] ?: tr(R.string.no_data), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Chevron()
            }
        }
        // Obiettivo dei passi: si cambia sull'orologio, quindi solo da collegato
        // Allineata al testo delle righe sopra, sotto i passi
        GoalRow(address, connected, goal, indent = 36.dp) { goal = it }
    }

}

/**
 * L'obiettivo dei passi, modificabile con − e + (di 500 in 500) quando l'orologio è collegato:
 * si salva sull'orologio e, se va a buon fine, anche nell'app.
 */
@Composable
fun GoalRow(address: String, connected: Boolean, goal: Int, indent: androidx.compose.ui.unit.Dp = 0.dp, onChanged: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val nf = NumberFormat.getIntegerInstance()
    Row(Modifier.fillMaxWidth().then(if (connected) Modifier.clickable { editing = true } else Modifier)
        .padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(indent))
        Text(tr(R.string.step_goal), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(if (failed) tr(R.string.not_saved) else nf.format(goal), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (connected) { Spacer(Modifier.width(8.dp)); Chevron() }
    }
    if (editing) {
        var v by remember { mutableIntStateOf(goal) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(tr(R.string.step_goal)) },
            text = {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    androidx.compose.material3.OutlinedButton(onClick = { v = clampGoal(v - GOAL_STEP) }, enabled = v > GOAL_MIN) { Text("−", fontSize = 22.sp) }
                    Text(nf.format(v), fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
                    androidx.compose.material3.OutlinedButton(onClick = { v = clampGoal(v + GOAL_STEP) }, enabled = v < GOAL_MAX) { Text("+", fontSize = 22.sp) }
                }
            },
            confirmButton = { TextButton(onClick = {
                editing = false
                if (v != goal) scope.launch {
                    val ok = runCatching { WatchHub.links[address]?.ask(goalSetCommand(v)) }.getOrNull() == "1"
                    failed = !ok
                    if (ok) { AppSettings.setStepGoal(ctx, address, v); onChanged(v) }
                }
            }) { Text(tr(R.string.save)) } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(tr(R.string.cancel)) } },
        )
    }
}
