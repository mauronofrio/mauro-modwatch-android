package it.mauronofrio.modwatch.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.mauronofrio.modwatch.WatchStore
import it.mauronofrio.modwatch.core.Watches
import it.mauronofrio.modwatch.core.gb
import it.mauronofrio.modwatch.link.Connection
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.link.WatchService
import it.mauronofrio.modwatch.call.CallMonitor
import it.mauronofrio.modwatch.notify.NotifListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import it.mauronofrio.modwatch.pair.Pairing
import java.text.DateFormat
import java.util.Date

/** Un orologio: stato e batteria, nome, collegamento attivo, dimentica. */
@Composable
fun WatchScreen(address: String, pairing: Pairing, onBack: () -> Unit, onNotifications: () -> Unit, onAppCalls: () -> Unit, onEditor: () -> Unit, onMenu: () -> Unit) {
    val ctx = LocalContext.current
    var watch by remember { mutableStateOf(WatchStore.get(ctx, address)) }
    val states by WatchHub.states.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf(false) }
    var ringing by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf(false) }
    var forgotten by remember { mutableStateOf(false) }
    val w = watch
    if (w == null && !forgotten) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val s = states[address]
    // Permesso "Telefono": sapere quando squilla e poter rifiutare. Concesso, il servizio comincia ad ascoltare
    var permTick by remember { mutableStateOf(0) }
    val phonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permTick++
        WatchService.refresh(ctx)
    }
    val on = w?.enabled == true && s?.connection == Connection.CONNECTED

    if (w != null) Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TopBar(w.name, onBack = onBack)

        // Stato e batteria su una riga
        Surface(shape = RoundedCornerShape(24.dp), color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()) {
            val (label, dot) = statusOf(s, w.enabled)
            Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusDot(dot)
                Spacer(Modifier.size(8.dp))
                Text(label + if (on && s?.charging == true) " · in carica" else "", style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f))
                if (on) s?.battery?.let { level ->
                    BatteryIcon(level, s.charging, 14.dp)
                    Spacer(Modifier.size(8.dp))
                    Text("$level%", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = batteryColor(level, s.charging))
                }
            }
        }

        Section("Orologio") {
            Item("Nome", w.name, onClick = { renaming = true }) { Chevron() }
            Item("Collegamento attivo", if (w.enabled) "Si collega appena è a portata" else "Resta in elenco ma non si collega") {
                Switch(checked = w.enabled, onCheckedChange = { v ->
                    WatchStore.update(ctx) { Watches.setEnabled(it, address, v) }
                    watch = WatchStore.get(ctx, address)
                    WatchService.refresh(ctx)
                })
            }
        }

        ModWatchSection(address, s?.modwatch, on)

        // Senza ModWatch sull'orologio le funzioni non servono: sbiadite e bloccate, si installa dal pulsante sopra
        val locked = on && s?.versionKnown == true && s.modwatch == null
        if (locked) Text("Installa Mauro ModWatch per usare queste funzioni.", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        Box {
        Column(Modifier.alpha(if (locked) 0.38f else 1f)) {
        Section("Funzioni") {
            val callsOk = CallMonitor.hasPermissions(ctx) || !w.calls
            Item(
                "Chiamate telefoniche",
                when {
                    !w.calls -> "Spente"
                    !callsOk -> "Tocca per concedere il permesso Telefono"
                    else -> "Squillano sull'orologio, Rifiuta funziona"
                },
                onClick = if (!callsOk) ({ phonePermission.launch(CallMonitor.PERMISSIONS) }) else null
            ) {
                Switch(w.calls, { v ->
                    WatchStore.update(ctx) { Watches.setCalls(it, address, v) }
                    watch = WatchStore.get(ctx, address)
                    if (v && !CallMonitor.hasPermissions(ctx)) phonePermission.launch(CallMonitor.PERMISSIONS)
                })
            }
            Item(
                "Chiamate delle app",
                when {
                    !NotifListener.hasAccess(ctx) -> "Accesso alle notifiche da concedere"
                    !w.appCalls -> "Spente"
                    else -> "WhatsApp, Telegram, Instagram e le altre: scegli quali"
                },
                onClick = onAppCalls
            ) { Chevron() }
            if (on) Item("Quadranti", "Scegli, manda ed elimina i quadranti", onClick = onEditor) { Chevron() }
            if (on) Item("Pagine e app", "Ordine, e cosa sta a tutto schermo o nella lista", onClick = onMenu) { Chevron() }
            // Il Bangle.js 2 non ha altoparlante: per farsi trovare vibra e accende lo schermo
            if (on) Item(if (ringing) "Ferma la ricerca" else "Trova l'orologio",
                if (ringing) "Sta vibrando: tocca per fermarlo" else "Vibra e accende lo schermo finché non lo fermi",
                onClick = {
                    ringing = !ringing
                    WatchHub.sendTo(address, gb(linkedMapOf("t" to "find", "n" to ringing)))
                }) { Chevron() }
            if ((w.calls || w.appCalls) && on) Item("Chiamata di prova", "Squilla sull'orologio: prova Rifiuta", onClick = { CallMonitor.test(ctx, address) }) { Chevron() }
            Item(
                "Notifiche",
                when {
                    !NotifListener.hasAccess(ctx) -> "Accesso da concedere"
                    !w.notifications -> "Spente"
                    else -> "Attive · scegli da quali app"
                },
                onClick = onNotifications
            ) { Chevron() }
        }

        }
        if (locked) Box(Modifier.matchParentSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {})
        }

        if (on) Section("Dettagli") {
            s?.firmware?.let { Item("Firmware del Bangle") { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            s?.timeSynced?.let {
                Item("Ora sincronizzata") {
                    Text("alle " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Item("Indirizzo") { Text(address, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }

        Section(null) {
            Item("Dimentica orologio", "L'app non si collegherà più a questo orologio",
                onClick = { forgetting = true }, titleColor = MaterialTheme.colorScheme.error)
        }
    }

    if (renaming && w != null) {
        var text by remember { mutableStateOf(w.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Nome dell'orologio") },
            text = { OutlinedTextField(text, { text = it.take(24) }, singleLine = true, placeholder = { Text(Watches.defaultName(address)) }) },
            confirmButton = {
                TextButton(onClick = {
                    WatchStore.update(ctx) { Watches.rename(it, address, text) }
                    watch = WatchStore.get(ctx, address)
                    renaming = false
                }) { Text("Salva") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Annulla") } }
        )
    }

    if (forgetting && w != null) AlertDialog(
        onDismissRequest = { forgetting = false },
        title = { Text("Dimenticare ${w.name}?") },
        text = { Text("L'app smetterà di collegarsi a questo orologio. Potrai aggiungerlo di nuovo quando vuoi.") },
        confirmButton = {
            TextButton(onClick = {
                forgetting = false
                pairing.forget(address)
                watch = null
                forgotten = true
            }) { Text("Dimentica", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { forgetting = false }) { Text("Annulla") } }
    )

    // Dopo aver dimenticato: l'abbinamento di Android resta, un'app non può toglierlo da sola
    if (forgotten) AlertDialog(
        onDismissRequest = onBack,
        title = { Text("Orologio dimenticato") },
        text = {
            Text("Resta abbinato al telefono nelle impostazioni Bluetooth di Android. " +
                "Se non lo usi più, puoi toglierlo anche da lì.")
        },
        confirmButton = {
            TextButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); onBack() }) { Text("Apri Bluetooth") }
        },
        dismissButton = { TextButton(onClick = onBack) { Text("Fatto") } }
    )
}
