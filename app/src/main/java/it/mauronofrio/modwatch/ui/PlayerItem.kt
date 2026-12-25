package it.mauronofrio.modwatch.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import it.mauronofrio.modwatch.AppSettings
import it.mauronofrio.modwatch.R
import it.mauronofrio.modwatch.music.PlayerApps
import it.mauronofrio.modwatch.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Impostazioni > Musica: il lettore che parte con Play sull'orologio quando nessuno è aperto. Prima quelli di musica. */
@Composable
fun PlayerItem() {
    val ctx = LocalContext.current
    var choosing by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf(AppSettings.player(ctx)) }
    val players by produceState<List<Pair<String, String>>?>(null) {
        value = withContext(Dispatchers.IO) {
            PlayerApps.installed(ctx).map { it to PlayerApps.name(ctx, it.pkg) }
                .sortedWith(compareBy({ !it.first.music }, { it.second.lowercase() })).map { (p, name) -> p.pkg to name }
        }
    }
    val current = players?.firstOrNull { it.first == chosen }
    Item(tr(R.string.player), current?.second ?: if (players == null) "" else tr(R.string.player_auto), onClick = { choosing = true }) { Chevron() }

    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text(tr(R.string.player)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(tr(R.string.player_sub), modifier = Modifier.padding(bottom = 8.dp))
                (listOf(null to tr(R.string.player_auto)) + players.orEmpty()).forEach { (pkg, name) ->
                    Row(Modifier.fillMaxWidth().clickable {
                        choosing = false; chosen = pkg; AppSettings.setPlayer(ctx, pkg)
                    }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = pkg == current?.first, onClick = null)
                        Text(name, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text(tr(R.string.close)) } }
    )
}
