package it.mauronofrio.modwatch.ui

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import it.mauronofrio.modwatch.AppSettings
import it.mauronofrio.modwatch.link.WatchService

private const val APP_REPO = "https://github.com/mauronofrio/mauro-modwatch-android"
private const val WATCH_REPO = "https://github.com/mauronofrio/mauro-modwatch"

/** Impostazioni dell'app: notifiche e informazioni. */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var fixedHidden by remember { mutableStateOf(false) }
    var lowBattery by remember { mutableStateOf(AppSettings.lowBattery(ctx)) }
    var threshold by remember { mutableIntStateOf(AppSettings.threshold(ctx)) }
    LifecycleResumeEffect(Unit) {
        val ch = ctx.getSystemService(NotificationManager::class.java).getNotificationChannel(WatchService.CHANNEL)
        fixedHidden = ch?.importance == NotificationManager.IMPORTANCE_NONE
        onPauseOrDispose {}
    }
    fun open(url: String) = ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    val version = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TopBar(tr(R.string.settings), onBack = onBack)

        // Da Android 13: la lingua dell'app, anche diversa da quella del telefono
        if (android.os.Build.VERSION.SDK_INT >= 33) Section(tr(R.string.language)) { AppLanguageItem() }

        Section(tr(R.string.notifications)) {
            // Android non permette di toglierla dall'app: si apre la sua voce nelle impostazioni di sistema
            Item(
                tr(R.string.fixed_notif),
                if (fixedHidden) tr(R.string.fixed_notif_hidden) else tr(R.string.fixed_notif_shown),
                onClick = {
                    ctx.startActivity(
                        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                            .putExtra(Settings.EXTRA_CHANNEL_ID, WatchService.CHANNEL)
                    )
                }
            ) { Chevron() }
            Item(tr(R.string.battery_alert), if (lowBattery) tr(R.string.battery_alert_on, threshold) else tr(R.string.off_m)) {
                Switch(lowBattery, { lowBattery = it; AppSettings.setLowBattery(ctx, it) })
            }
            if (lowBattery) Row(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppSettings.THRESHOLDS.forEach { t ->
                    FilterChip(selected = t == threshold, onClick = { threshold = t; AppSettings.setThreshold(ctx, t) }, label = { Text("$t%") })
                }
            }
        }

        Section(tr(R.string.music)) { PlayerItem() }

        WeatherSection()

        // Tutte con il valore sotto il titolo; i link si aprono nel browser
        Section(tr(R.string.about)) {
            Item(tr(R.string.app_version), version)
            Item(tr(R.string.license), tr(R.string.license_value))
            Item(tr(R.string.github_project), "github.com/mauronofrio/mauro-modwatch-android", onClick = { open(APP_REPO) }) { Chevron() }
            Item(tr(R.string.watch_software), "github.com/mauronofrio/mauro-modwatch", onClick = { open(WATCH_REPO) }) { Chevron() }
        }
    }
}
