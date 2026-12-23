package it.mauronofrio.modwatch.ui

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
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
    var status by remember { mutableStateOf<String?>(tr(R.string.menu_reading)) }
    LaunchedEffect(Unit) {
        val m = runCatching { parseMenu(WatchHub.links[address]?.ask(MENU_QUERY)) }.getOrNull()
        entries = m
        status = if (m == null) tr(R.string.menu_needs_watch) else null
    }

    fun save(new: List<MenuEntry>) {
        val pages = new.filter { it.page }; val list = new.filter { !it.page }
        val ordered = pages + list
        val old = entries
        entries = ordered
        scope.launch {
            val ok = runCatching { WatchHub.links[address]?.ask(menuSetCommand(ordered)) }.getOrNull() != null
            if (!ok) { entries = old; status = tr(R.string.not_saved) } else status = null
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()
        .padding(start = 12.dp, end = 12.dp, top = 6.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TopBar(tr(R.string.pages_apps), onBack = onBack)
        status?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp)) }
        val all = entries ?: return@Column
        for (page in listOf(true, false)) {
            val group = all.filter { it.page == page }
            Section(if (page) tr(R.string.menu_fullscreen) else tr(R.string.menu_list)) {
                if (group.isEmpty()) Item(if (page) tr(R.string.menu_fullscreen_empty) else tr(R.string.menu_list_empty))
                group.forEachIndexed { i, e ->
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name, style = MaterialTheme.typography.bodyLarge)
                            if (!e.on) Text(tr(R.string.menu_off_on_watch), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        fun move(d: Int) {
                            val g = group.toMutableList(); val j = i + d
                            g[i] = g[j].also { g[j] = g[i] }
                            save(if (page) g + all.filter { !it.page } else all.filter { it.page } + g)
                        }
                        IconButton(onClick = { move(-1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, tr(R.string.up)) }
                        IconButton(onClick = { move(1) }, enabled = i < group.size - 1) { Icon(Icons.Filled.KeyboardArrowDown, tr(R.string.down)) }
                        TextButton(onClick = { save(all.filter { it.key != e.key } + e.copy(page = !page)) }) {
                            Text(if (page) tr(R.string.to_list) else tr(R.string.to_screen))
                        }
                    }
                }
            }
        }
        Text(tr(R.string.menu_footer),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 20.dp))
    }
}
