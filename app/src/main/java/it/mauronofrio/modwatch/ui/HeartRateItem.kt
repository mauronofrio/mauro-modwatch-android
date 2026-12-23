package it.mauronofrio.modwatch.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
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
import it.mauronofrio.modwatch.R
import it.mauronofrio.modwatch.core.HR_CHOICES
import it.mauronofrio.modwatch.core.HR_QUERY
import it.mauronofrio.modwatch.core.hrSetCommand
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.tr
import kotlinx.coroutines.launch

/** Funzioni > Misura del battito: spenta o ogni quanti minuti. Nascosta se ModWatch sull'orologio non la conosce. */
@Composable
fun HeartRateItem(address: String) {
    val scope = rememberCoroutineScope()
    var every by remember { mutableStateOf<Int?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(address) {
        every = runCatching { WatchHub.links[address]?.ask(HR_QUERY) }.getOrNull()?.toIntOrNull()
    }
    val now = every ?: return
    fun label(n: Int) = if (n == 0) tr(R.string.hr_off) else tr(R.string.hr_every, n)

    Item(tr(R.string.hr_measure), if (failed) tr(R.string.not_saved) else label(now), onClick = { choosing = true }) { Chevron() }

    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text(tr(R.string.hr_measure)) },
        text = {
            Column {
                HR_CHOICES.forEach { n ->
                    Row(Modifier.fillMaxWidth().clickable {
                        choosing = false
                        if (n != now) scope.launch {
                            val ok = runCatching { WatchHub.links[address]?.ask(hrSetCommand(n)) }.getOrNull() == "1"
                            failed = !ok
                            if (ok) every = n
                        }
                    }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = n == now, onClick = null)
                        Text(label(n), modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text(tr(R.string.close)) } }
    )
}
