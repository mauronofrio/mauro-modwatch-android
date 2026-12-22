package it.mauronofrio.modwatch.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.mauronofrio.modwatch.R
import it.mauronofrio.modwatch.WatchStore
import it.mauronofrio.modwatch.core.WatchInfo
import it.mauronofrio.modwatch.core.Watches
import it.mauronofrio.modwatch.link.Connection
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.link.WatchService
import it.mauronofrio.modwatch.link.WatchState
import it.mauronofrio.modwatch.pair.Pairing
import it.mauronofrio.modwatch.update.Updater
import java.text.DateFormat
import java.util.Date

private val PERMISSIONS = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)

@Composable
fun HomeScreen(pairing: Pairing, onOpen: (String) -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val states by WatchHub.states.collectAsStateWithLifecycle()
    val check by Updater.check.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { Updater.refresh() }
    var watches by remember { mutableStateOf(WatchStore.all(ctx)) }
    var error by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(Unit) { watches = WatchStore.all(ctx); onPauseOrDispose {} }

    // Bluetooth acceso o spento, aggiornato appena cambia
    val adapter = remember { ctx.getSystemService(BluetoothManager::class.java)?.adapter }
    var btOn by remember { mutableStateOf(adapter?.isEnabled == true) }
    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { btOn = adapter?.isEnabled == true }
        }
        ctx.registerReceiver(r, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        onDispose { ctx.unregisterReceiver(r) }
    }

    fun pair() = pairing.start { ok ->
        watches = WatchStore.all(ctx)
        error = if (ok) null else "Abbinamento non riuscito. Riprova vicino all'orologio, con il Bluetooth acceso."
    }
    // Con il Bluetooth spento si chiede di accenderlo, poi si cerca l'orologio
    var pairAfterBt by remember { mutableStateOf(false) }
    val enableBt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode != android.app.Activity.RESULT_OK) { if (pairAfterBt) error = "Accendi il Bluetooth per abbinare l'orologio." }
        else if (pairAfterBt) pair()
        pairAfterBt = false
    }
    fun pairWithBluetooth() {
        val on = ctx.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
        if (on) pair() else { pairAfterBt = true; enableBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.BLUETOOTH_CONNECT] == true && !btOn) enableBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        else if (r[Manifest.permission.BLUETOOTH_CONNECT] == true) pairWithBluetooth()
        else error = "Senza il permesso per i dispositivi nelle vicinanze l'app non può parlare con l'orologio."
    }
    fun add() {
        val missing = PERMISSIONS.filter { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) pairWithBluetooth() else permissions.launch(missing.toTypedArray())
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TopBar("Mauro ModWatch") { IconButton(onClick = onSettings, modifier = Modifier.size(36.dp)) { IconRes(R.drawable.ic_gear, "Impostazioni") } }
        if (!btOn) {
            BluetoothOff(onEnable = {
                if (ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED)
                    enableBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                else permissions.launch(PERMISSIONS)
            })
        } else if (watches.isEmpty()) {
            Empty(onPair = ::add)
        } else {
            SetupCard()
            watches.forEach { w ->
                // Collegato: si aprono le opzioni. Scollegato: si prova a collegarlo (riaccendendo il collegamento se era spento)
                WatchCard(w, states[w.address], updateFor(states[w.address]?.modwatch, check), onOptions = { onOpen(w.address) }) {
                    if (states[w.address]?.connection == Connection.CONNECTED && w.enabled) onOpen(w.address)
                    else {
                        if (!w.enabled) {
                            WatchStore.update(ctx) { Watches.setEnabled(it, w.address, true) }
                            watches = WatchStore.all(ctx)
                        }
                        WatchService.refresh(ctx)
                        WatchHub.connectNow(w.address)
                    }
                }
            }
            val full = watches.size >= Watches.MAX
            OutlinedButton(onClick = ::add, enabled = !full, modifier = Modifier.fillMaxWidth()) {
                IconRes(R.drawable.ic_add, null)
                Spacer(Modifier.width(8.dp))
                Text("Aggiungi orologio")
            }
            if (full) Text(
                "Massimo ${Watches.MAX} orologi: il telefono ne regge bene due collegati insieme.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun BluetoothOff(onEnable: () -> Unit) =
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Il Bluetooth è spento", style = MaterialTheme.typography.titleLarge)
            Text("Gli orologi si collegano con il Bluetooth: accendilo per vederli e ricevere notifiche e chiamate.",
                color = MaterialTheme.colorScheme.onPrimaryContainer)
            Button(onClick = onEnable) { Text("Attiva Bluetooth") }
        }
    }

@Composable
private fun Empty(onPair: () -> Unit) =
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Nessun orologio", style = MaterialTheme.typography.titleLarge)
            Text(
                "Abbina il tuo Bangle.js 2: quando compare la richiesta, scegli l'orologio. " +
                    "Se Android chiede un codice, è quello che compare sull'orologio.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onPair) { Text("Abbina orologio") }
        }
    }

/** La scheda di un orologio: nome, stato, batteria grande con l'icona, dettagli in piccolo. */
@Composable
fun WatchCard(w: WatchInfo, s: WatchState?, update: String?, onOptions: () -> Unit, onClick: () -> Unit) {
    val (label, dot) = statusOf(s, w.enabled)
    val on = w.enabled && s?.connection == Connection.CONNECTED
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(w.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                // Aggiornamento di ModWatch disponibile per questo orologio
                if (update != null) Icon(painterResource(R.drawable.ic_update), "Aggiornamento disponibile: $update",
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp).size(22.dp))
                Spacer(Modifier.weight(1f))
                if (!on) IconButton(onClick = onOptions) { IconRes(R.drawable.ic_gear, "Opzioni di ${w.name}") }
                if (on) s?.battery?.let { level ->
                    BatteryIcon(level, s.charging, 16.dp)
                    Spacer(Modifier.size(8.dp))
                    Text("$level%", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = batteryColor(level, s.charging))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(dot)
                Spacer(Modifier.size(8.dp))
                Text(
                    listOfNotNull(label, if (on && s?.charging == true) "in carica" else null,
                        if (!on && s?.connection != Connection.CONNECTING) "tocca per collegare" else null).joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (on) {
                val bits = listOfNotNull(
                    s?.firmware?.let { "Firmware $it" },
                    s?.timeSynced?.let { "ora alle " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)) }
                )
                if (bits.isNotEmpty()) Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
