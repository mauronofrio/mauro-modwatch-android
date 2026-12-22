package it.mauronofrio.modwatch.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.lifecycle.compose.LifecycleResumeEffect
import it.mauronofrio.modwatch.link.WatchService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.mauronofrio.modwatch.WatchStore
import it.mauronofrio.modwatch.link.Connection
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.link.WatchState
import it.mauronofrio.modwatch.pair.Pairing
import java.text.DateFormat
import java.util.Date

private val PERMISSIONS = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)

@Composable
fun HomeScreen(pairing: Pairing) {
    val ctx = LocalContext.current
    val state by WatchHub.state.collectAsStateWithLifecycle()
    var paired by remember { mutableStateOf(WatchStore.address(ctx) != null) }
    var error by remember { mutableStateOf<String?>(null) }
    var askForget by remember { mutableStateOf(false) }

    fun pair() = pairing.start { ok ->
        paired = ok
        error = if (ok) null else "Abbinamento non riuscito. Riprova vicino all'orologio, con il Bluetooth acceso."
    }
    // Con il Bluetooth spento si chiede di accenderlo, poi si cerca l'orologio
    val enableBt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) pair()
        else error = "Accendi il Bluetooth per abbinare l'orologio."
    }
    fun pairWithBluetooth() {
        val on = ctx.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
        if (on) pair() else enableBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.BLUETOOTH_CONNECT] == true) pairWithBluetooth()
        else error = "Senza il permesso per i dispositivi nelle vicinanze l'app non può parlare con l'orologio."
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("ModWatch", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        if (!paired) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Nessun orologio", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Abbina il tuo Bangle.js 2: quando compare la richiesta, scegli l'orologio. " +
                            "Se Android chiede un codice, è quello che compare sull'orologio.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = {
                        val missing = PERMISSIONS.filter { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                        if (missing.isEmpty()) pairWithBluetooth() else permissions.launch(missing.toTypedArray())
                    }) { Text("Abbina orologio") }
                }
            }
        } else {
            StatusCard(state)
            FixedNotification()
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { askForget = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Scollega orologio", color = MaterialTheme.colorScheme.error)
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }

    if (askForget) AlertDialog(
        onDismissRequest = { askForget = false },
        title = { Text("Scollegare l'orologio?") },
        text = { Text("L'app smetterà di collegarsi. Potrai abbinarlo di nuovo quando vuoi.") },
        confirmButton = { TextButton(onClick = { askForget = false; pairing.forget(); paired = false }) { Text("Scollega") } },
        dismissButton = { TextButton(onClick = { askForget = false }) { Text("Annulla") } }
    )
}

@Composable
private fun StatusCard(s: WatchState) {
    val (label, dot) = when (s.connection) {
        Connection.CONNECTED -> "Collegato" to MaterialTheme.colorScheme.primary
        Connection.CONNECTING -> "Collegamento in corso" to MaterialTheme.colorScheme.secondary
        else -> "In attesa dell'orologio" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(dot, CircleShape))
                Spacer(Modifier.size(10.dp))
                Text(label, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                s.battery?.let {
                    Text(
                        "$it%" + if (s.charging) " · in carica" else "",
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (it <= 15 && !s.charging) MaterialTheme.colorScheme.error else Color.Unspecified
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            s.firmware?.let { Detail("Firmware", it) }
            s.timeSynced?.let { Detail("Ora sincronizzata", "alle " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it))) }
        }
    }
}

@Composable
private fun Detail(name: String, value: String) = Row {
    Text(name, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.weight(1f))
    Text(value)
}

/** La notifica fissa del collegamento: si spegne dalle impostazioni di Android, il collegamento resta. */
@Composable
private fun FixedNotification() {
    val ctx = LocalContext.current
    var hidden by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        val ch = ctx.getSystemService(NotificationManager::class.java).getNotificationChannel(WatchService.CHANNEL)
        hidden = ch?.importance == NotificationManager.IMPORTANCE_NONE
        onPauseOrDispose {}
    }
    Column {
        TextButton(onClick = {
            ctx.startActivity(
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, WatchService.CHANNEL)
            )
        }) { Text(if (hidden) "Mostra la notifica fissa" else "Nascondi la notifica fissa") }
        if (!hidden) Text(
            "Il collegamento continua a funzionare anche senza.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}
