package it.mauronofrio.modwatch.ui

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import it.mauronofrio.modwatch.R
import it.mauronofrio.modwatch.tr

/** Le lingue dell'app (le stesse di res/xml/locales_config.xml), ognuna col suo nome. */
private val LANGUAGES = listOf(
    "en" to "English", "it" to "Italiano", "es" to "Español", "fr" to "Français", "de" to "Deutsch",
    "pt" to "Português", "ru" to "Русский", "zh" to "中文", "ja" to "日本語",
)

/**
 * Impostazioni > Lingua dell'app: automatica (quella del telefono) o una delle lingue dell'app.
 * È la stessa scelta di Impostazioni di Android > App > Mauro ModWatch > Lingua, che c'è da Android 13.
 */
@Composable
fun AppLanguageItem() {
    if (Build.VERSION.SDK_INT < 33) return
    AppLanguage33()
}

@RequiresApi(33)
@Composable
private fun AppLanguage33() {
    val ctx = LocalContext.current
    val lm = remember { ctx.getSystemService(LocaleManager::class.java) }
    val current = lm.applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language
    var choosing by remember { mutableStateOf(false) }
    val name = LANGUAGES.firstOrNull { it.first == current }?.second ?: tr(R.string.app_language_auto)

    Item(tr(R.string.app_language), name, onClick = { choosing = true }) { Chevron() }

    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text(tr(R.string.app_language)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                (listOf(null to tr(R.string.app_language_auto)) + LANGUAGES).forEach { (tag, label) ->
                    Row(Modifier.fillMaxWidth().clickable {
                        choosing = false
                        // Android riapre la schermata nella lingua nuova
                        if (tag != current) lm.applicationLocales = if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
                    }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = tag == current, onClick = null)
                        Text(label, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text(tr(R.string.close)) } }
    )
}
