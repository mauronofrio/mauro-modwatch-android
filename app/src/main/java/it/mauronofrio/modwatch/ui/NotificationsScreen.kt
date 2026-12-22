package it.mauronofrio.modwatch.ui

import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import it.mauronofrio.modwatch.AppSettings
import it.mauronofrio.modwatch.WatchStore
import it.mauronofrio.modwatch.core.WatchInfo
import it.mauronofrio.modwatch.core.Watches
import it.mauronofrio.modwatch.notify.NotifListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class PhoneApp(val pkg: String, val name: String, val icon: ImageBitmap, val seen: Boolean)

/**
 * Le notifiche di un orologio, o con [calls] le chiamate delle app: accesso alle notifiche (di Android,
 * unico per tutti: anche le chiamate delle app si riconoscono dalle loro notifiche), interruttore, app per app.
 */
@OptIn(ExperimentalMaterial3Api::class)   // PrimaryTabRow: il componente ufficiale per le schede
@Composable
fun NotificationsScreen(address: String, calls: Boolean = false, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var access by remember { mutableStateOf(NotifListener.hasAccess(ctx)) }
    var watch by remember { mutableStateOf(WatchStore.get(ctx, address)) }
    val w = watch ?: return
    val on = if (calls) w.appCalls else w.notifications
    fun appOn(pkg: String) = if (calls) w.callAppOn(pkg) else w.appOn(pkg)
    val what = if (calls) "le chiamate" else "le notifiche"
    fun change(f: (List<WatchInfo>) -> List<WatchInfo>) { WatchStore.update(ctx, f); watch = WatchStore.get(ctx, address) }
    fun setApp(pkg: String, v: Boolean) = change { if (calls) Watches.setCallApp(it, address, pkg, v) else Watches.setMuted(it, address, pkg, !v) }
    fun setAll(pkgs: List<String>, v: Boolean) = change { if (calls) Watches.setAllCallApps(it, address, pkgs, v) else Watches.setAll(it, address, pkgs, v) }
    var query by remember { mutableStateOf("") }
    LifecycleResumeEffect(Unit) { access = NotifListener.hasAccess(ctx); onPauseOrDispose {} }

    // Le app con un'icona nel launcher: prima quelle che hanno già mandato notifiche
    val apps by produceState(emptyList<PhoneApp>()) {
        value = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val seen = AppSettings.seenApps(ctx)
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.applicationInfo }
                .filter { it.packageName != ctx.packageName }
                .distinctBy { it.packageName }
                .map { PhoneApp(it.packageName, pm.getApplicationLabel(it).toString(), pm.getApplicationIcon(it).toBitmap(96, 96).asImageBitmap(), it.packageName in seen) }
                .sortedWith(compareBy({ !it.seen }, { it.name.lowercase() }))
        }
    }
    // Schede: 0 tutte, 1 attive, 2 disattivate. La ricerca vale dentro la scheda scelta
    var tab by remember { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current
    var askAll by remember { mutableStateOf<Boolean?>(null) }      // conferma per Attiva (true) / Disattiva (false) tutte
    val active = apps.filter { appOn(it.pkg) }
    val inactive = apps.filter { !appOn(it.pkg) }
    val shown = listOf(apps, active, inactive)[tab].filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { TopBar(if (calls) "Chiamate delle app" else "Notifiche", onBack = onBack) }
        item {
            Text("Su ${w.name}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp))
        }
        if (!access) item {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Accesso alle notifiche", style = MaterialTheme.typography.titleLarge)
                    Text("Per inoltrarle all'orologio, Android chiede di concedere a Mauro ModWatch l'accesso alle notifiche. " +
                        "Nella schermata che si apre, attiva l'interruttore e torna qui.")
                    Button(onClick = {
                        ctx.startActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                                ComponentName(ctx, NotifListener::class.java).flattenToString()
                            )
                        )
                    }) { Text("Concedi accesso") }
                }
            }
        } else item {
            Section(null) {
                if (calls) Item("Chiamate delle app", if (on) "Squillano su questo orologio" else "Spente su questo orologio") {
                    Switch(on, { v -> change { Watches.setAppCalls(it, address, v) } })
                } else Item("Inoltra le notifiche", if (on) "Arrivano su questo orologio" else "Spente su questo orologio") {
                    Switch(on, { v -> change { Watches.setNotifications(it, address, v) } })
                }
                if (on && !calls) Item("Elimina anche sul telefono",
                    if (w.dismissOnPhone) "Eliminata sull'orologio, sparisce anche dal telefono" else "Sul telefono resta") {
                    Switch(w.dismissOnPhone, { v -> change { Watches.setDismissOnPhone(it, address, v) } })
                }
                if (on && !calls) Item(
                    "Solo con il telefono bloccato",
                    if (w.onlyWhenLocked) "Se stai usando il telefono, l'orologio non vibra" else "Arrivano anche mentre usi il telefono"
                ) {
                    Switch(w.onlyWhenLocked, { v -> change { Watches.setOnlyWhenLocked(it, address, v) } })
                }
            }
        }
        if (access && on) {
            item {
                OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Cerca un'app") },
                    shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); askAll = true },
                        enabled = apps.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("Attiva tutte") }
                    OutlinedButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); askAll = false },
                        enabled = apps.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("Disattiva tutte") }
                }
                Spacer(Modifier.size(6.dp))
                PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                    listOf("Tutte" to apps.size, "Attive" to active.size, "Disattivate" to inactive.size).forEachIndexed { i, (label, n) ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(if (apps.isEmpty()) label else "$label ($n)") })
                    }
                }
            }
            item {
                Text(when {
                    apps.isEmpty() -> "Carico le app…"
                    tab == 1 && active.isEmpty() -> "Nessuna app attiva: non arriverà niente."
                    tab == 2 && inactive.isEmpty() -> "Nessuna app disattivata: $what arrivano da tutte."
                    shown.isEmpty() -> "Nessuna app trovata."
                    tab == 0 && calls -> "Di serie squillano WhatsApp, Telegram e le sue versioni, Instagram, Signal, Messenger, Teams e le altre app di chiamata più diffuse."
                    tab == 0 -> "Di serie sono accese le app più diffuse: messaggi, email, social, calendario e telefono. Accendi le altre che ti servono."
                    else -> ""
                },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp))
            }
            items(shown, key = { it.pkg }) { app ->
                val enabled = appOn(app.pkg)
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(app.icon, null, Modifier.size(36.dp))
                        Spacer(Modifier.size(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.name, style = MaterialTheme.typography.bodyLarge)
                            if (app.seen) Text("Ha mandato notifiche", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(enabled, { v -> setApp(app.pkg, v) })
                    }
                }
            }
        }
    }

    askAll?.let { all ->
        AlertDialog(
            onDismissRequest = { askAll = null },
            title = { Text(if (all) "Attivare tutte le app?" else "Disattivare tutte le app?") },
            text = {
                Text(
                    if (all) "Su ${w.name} arriveranno $what di tutte le ${apps.size} app del telefono."
                    else "Su ${w.name} non arriveranno $what finché non accendi qualche app."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    setAll(apps.map { a -> a.pkg }, all)
                    askAll = null
                }) { Text(if (all) "Attiva tutte" else "Disattiva tutte") }
            },
            dismissButton = { TextButton(onClick = { askAll = null }) { Text("Annulla") } }
        )
    }
}
