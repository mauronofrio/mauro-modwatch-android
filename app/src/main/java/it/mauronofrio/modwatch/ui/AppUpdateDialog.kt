package it.mauronofrio.modwatch.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import it.mauronofrio.modwatch.R
import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.update.AppUpdater

/**
 * Nuova versione dell'app: Più tardi, Novità (la pagina della versione su GitHub) o Scarica (l'APK nel browser,
 * poi ci pensa Android a installarlo: l'app non ha bisogno del permesso di installare pacchetti).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppUpdateDialog(u: AppUpdater.Available, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    fun open(url: String) {
        onDismiss()
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.app_update_title)) },
        text = { Text(tr(R.string.app_update_message, u.latest, u.current)) },
        // Una riga centrata; se lo schermo è stretto i pulsanti vanno a capo
        confirmButton = {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                TextButton(onClick = onDismiss) { Text(tr(R.string.app_update_later)) }
                TextButton(onClick = { open(u.notesUrl) }) { Text(tr(R.string.app_update_whats_new)) }
                Button(onClick = { open(u.downloadUrl) }) { Text(tr(R.string.app_update_download)) }
            }
        },
    )
}
