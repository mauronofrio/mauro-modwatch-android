package it.mauronofrio.modwatch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import it.mauronofrio.modwatch.core.MENU_QUERY
import it.mauronofrio.modwatch.core.MenuEntry
import it.mauronofrio.modwatch.core.menuSetCommand
import it.mauronofrio.modwatch.core.parseMenu
import it.mauronofrio.modwatch.link.WatchHub
import kotlinx.coroutines.launch

/**
 * Funzioni > Pagine e app: l'ordine delle pagine che si aprono scorrendo dal quadrante e delle app nella lista,
 * e cosa sta dove. Ogni modifica si salva subito sull'orologio.
 */
@Composable
fun MenuScreen(address: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<MenuEntry>?>(null) }
    var status by remember { mutableStateOf<String?>("Leggo il menu dell'orologio…") }
    LaunchedEffect(Unit) {
        val m = runCatching { parseMenu(WatchHub.links[address]?.ask(MENU_QUERY)) }.getOrNull()
        entries = m
        status = if (m == null) "Serve l'orologio collegato, con Mauro ModWatch aggiornato." else null
    }

    fun save(new: List<MenuEntry>) {
        val pages = new.filter { it.page }; val list = new.filter { !it.page }
        val ordered = pages + list
        val old = entries
        entries = ordered
        scope.launch {
            val ok = runCatching { WatchHub.links[address]?.ask(menuSetCommand(ordered)) }.getOrNull() != null
            if (!ok) { entries = old; status = "Non salvato: avvicina l'orologio e riprova" } else status = null
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()
        .padding(start = 12.dp, end = 12.dp, top = 6.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TopBar("Pagine e app", onBack = onBack)
        status?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp)) }
        val all = entries ?: return@Column
        for (page in listOf(true, false)) {
            val group = all.filter { it.page == page }
            Section(if (page) "A tutto schermo, scorrendo dal quadrante" else "Nella lista App") {
                if (group.isEmpty()) Item(if (page) "Nessuna: dal quadrante si va subito alla lista" else "Vuota: la pagina App non compare")
                group.forEachIndexed { i, e ->
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name, style = MaterialTheme.typography.bodyLarge)
                            if (!e.on) Text("Spenta nelle impostazioni dell'orologio", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        fun move(d: Int) {
                            val g = group.toMutableList(); val j = i + d
                            g[i] = g[j].also { g[j] = g[i] }
                            save(if (page) g + all.filter { !it.page } else all.filter { it.page } + g)
                        }
                        IconButton(onClick = { move(-1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Su") }
                        IconButton(onClick = { move(1) }, enabled = i < group.size - 1) { Icon(Icons.Filled.KeyboardArrowDown, "Giù") }
                        TextButton(onClick = { save(all.filter { it.key != e.key } + e.copy(page = !page)) }) {
                            Text(if (page) "In lista" else "A schermo")
                        }
                    }
                }
            }
        }
        Text("Le Impostazioni restano sempre l'ultima pagina; la lista App viene subito prima.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 20.dp))
    }
}
