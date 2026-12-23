package it.mauronofrio.modwatch.ui

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import it.mauronofrio.modwatch.AppSettings
import it.mauronofrio.modwatch.call.CallMonitor
import it.mauronofrio.modwatch.link.WatchService
import it.mauronofrio.modwatch.notify.NotifListener

private const val GADGETBRIDGE = "nodomain.freeyourgadget.gadgetbridge"

/** Le cose da sistemare dopo l'abbinamento, ognuna con il suo pulsante. Sparisce quando è tutto fatto. */
@Composable
fun SetupCard() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose {} }      // si ricontrolla tornando nell'app
    val phone = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++; WatchService.refresh(ctx) }

    @Suppress("UNUSED_EXPRESSION") tick
    val todo = buildList {
        if (!NotifListener.hasAccess(ctx)) add(Triple(tr(R.string.notif_access), tr(R.string.setup_notif_sub), tr(R.string.grant)) to {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(ctx, NotifListener::class.java).flattenToString()))
        })
        if (!CallMonitor.hasPermissions(ctx)) add(Triple(tr(R.string.phone_permission), tr(R.string.phone_permission_sub), tr(R.string.grant)) to {
            phone.launch(CallMonitor.PERMISSIONS)
        })
        val gb = runCatching { ctx.packageManager.getPackageInfo(GADGETBRIDGE, 0) }.isSuccess
        if (gb && !AppSettings.gadgetbridgeSeen(ctx)) add(Triple(tr(R.string.gb_installed),
            tr(R.string.gb_installed_sub), tr(R.string.open)) to {
            AppSettings.setGadgetbridgeSeen(ctx); tick++
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$GADGETBRIDGE")))
        })
    }
    if (todo.isEmpty()) return

    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr(R.string.to_complete), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 18.dp))
            todo.forEach { (t, action) ->
                Row(Modifier.padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.first, style = MaterialTheme.typography.bodyLarge)
                        Text(t.second, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = action) { Text(t.third) }
                }
            }
        }
    }
}
