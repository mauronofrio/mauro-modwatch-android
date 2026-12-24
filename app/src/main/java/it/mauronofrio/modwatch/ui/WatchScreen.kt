package it.mauronofrio.modwatch.ui

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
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
fun WatchScreen(address: String, pairing: Pairing, onBack: () -> Unit, onNotifications: () -> Unit, onAppCalls: () -> Unit, onEditor: () -> Unit, onMenu: () -> Unit, onHealth: (Int) -> Unit) {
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
                Text(label + if (on && s?.charging == true) tr(R.string.charging_suffix) else "", style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f))
                if (on) s?.battery?.let { level ->
                    BatteryIcon(level, s.charging, 14.dp)
                    Spacer(Modifier.size(8.dp))
                    Text("$level%", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = batteryColor(level, s.charging))
                }
            }
        }

        // Lo storico è sul telefono: si apre anche con l'orologio scollegato
        HealthSection(address, on, onOpen = onHealth)

        Section(tr(R.string.watch)) {
            Item(tr(R.string.name), w.name, onClick = { renaming = true }) { Chevron() }
            Item(tr(R.string.link_active), if (w.enabled) tr(R.string.link_active_on) else tr(R.string.link_active_off)) {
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
        if (locked) Text(tr(R.string.install_to_use), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        Box {
        Column(Modifier.alpha(if (locked) 0.38f else 1f)) {
        Section(tr(R.string.features)) {
            val callsOk = CallMonitor.hasPermissions(ctx) || !w.calls
            Item(
                tr(R.string.phone_calls),
                when {
                    !w.calls -> tr(R.string.off_f)
                    !callsOk -> tr(R.string.tap_phone_permission)
                    else -> tr(R.string.calls_on)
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
                tr(R.string.app_calls),
                when {
                    !NotifListener.hasAccess(ctx) -> tr(R.string.notif_access_needed)
                    !w.appCalls -> tr(R.string.off_f)
                    else -> tr(R.string.app_calls_on)
                },
                onClick = onAppCalls
            ) { Chevron() }
            if (on) Item(tr(R.string.faces), tr(R.string.faces_sub), onClick = onEditor) { Chevron() }
            if (on) Item(tr(R.string.pages_apps), tr(R.string.pages_apps_sub), onClick = onMenu) { Chevron() }
            if (on) HeartRateItem(address)
            // Il Bangle.js 2 non ha altoparlante: per farsi trovare vibra e accende lo schermo
            if (on) Item(if (ringing) tr(R.string.stop_search) else tr(R.string.find_watch),
                if (ringing) tr(R.string.vibrating) else tr(R.string.find_watch_sub),
                onClick = {
                    ringing = !ringing
                    WatchHub.sendTo(address, gb(linkedMapOf("t" to "find", "n" to ringing)))
                }) { Chevron() }
            if ((w.calls || w.appCalls) && on) Item(tr(R.string.test_call), tr(R.string.test_call_sub), onClick = { CallMonitor.test(ctx, address) }) { Chevron() }
            Item(
                tr(R.string.notifications),
                when {
                    !NotifListener.hasAccess(ctx) -> tr(R.string.access_needed)
                    !w.notifications -> tr(R.string.off_f)
                    else -> tr(R.string.notifs_on)
                },
                onClick = onNotifications
            ) { Chevron() }
        }

        }
        if (locked) Box(Modifier.matchParentSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {})
        }

        // Anche da scollegato: si salvano e ripristinano almeno i dati dell'app
        BackupSection(address, on)

        if (on) Section(tr(R.string.details)) {
            s?.firmware?.let { Item(tr(R.string.bangle_firmware)) { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            s?.timeSynced?.let {
                Item(tr(R.string.time_synced)) {
                    Text(tr(R.string.at_prefix) + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Item(tr(R.string.address)) { Text(address, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }

        Section(null) {
            Item(tr(R.string.forget_watch), tr(R.string.forget_watch_sub),
                onClick = { forgetting = true }, titleColor = MaterialTheme.colorScheme.error)
        }
    }

    if (renaming && w != null) {
        var text by remember { mutableStateOf(w.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(tr(R.string.watch_name)) },
            text = { OutlinedTextField(text, { text = it.take(24) }, singleLine = true, placeholder = { Text(Watches.defaultName(address)) }) },
            confirmButton = {
                TextButton(onClick = {
                    WatchStore.update(ctx) { Watches.rename(it, address, text) }
                    watch = WatchStore.get(ctx, address)
                    renaming = false
                }) { Text(tr(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text(tr(R.string.cancel)) } }
        )
    }

    if (forgetting && w != null) AlertDialog(
        onDismissRequest = { forgetting = false },
        title = { Text(tr(R.string.forget_q, w.name)) },
        text = { Text(tr(R.string.forget_text)) },
        confirmButton = {
            TextButton(onClick = {
                forgetting = false
                pairing.forget(address)
                watch = null
                forgotten = true
            }) { Text(tr(R.string.forget), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { forgetting = false }) { Text(tr(R.string.cancel)) } }
    )

    // Dopo aver dimenticato: l'abbinamento di Android resta, un'app non può toglierlo da sola
    if (forgotten) AlertDialog(
        onDismissRequest = onBack,
        title = { Text(tr(R.string.forgotten)) },
        text = {
            Text(tr(R.string.forgotten_text1) +
                tr(R.string.forgotten_text2))
        },
        confirmButton = {
            TextButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); onBack() }) { Text(tr(R.string.open_bluetooth)) }
        },
        dismissButton = { TextButton(onClick = onBack) { Text(tr(R.string.done)) } }
    )
}
