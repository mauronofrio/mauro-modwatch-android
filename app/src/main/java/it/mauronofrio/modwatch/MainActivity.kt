package it.mauronofrio.modwatch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import it.mauronofrio.modwatch.link.WatchService
import it.mauronofrio.modwatch.pair.Pairing
import it.mauronofrio.modwatch.ui.EditorScreen
import it.mauronofrio.modwatch.ui.MenuScreen
import it.mauronofrio.modwatch.ui.HomeScreen
import it.mauronofrio.modwatch.ui.ModWatchTheme
import it.mauronofrio.modwatch.ui.HealthScreen
import it.mauronofrio.modwatch.ui.NotificationsScreen
import it.mauronofrio.modwatch.ui.SettingsScreen
import it.mauronofrio.modwatch.ui.WatchScreen

private const val NOTIF = "notifiche:"
private const val CALLS = "chiamate:"
private const val EDITOR = "editor:"
private const val MENU = "menu:"
private const val HEALTH = "salute:"

class MainActivity : ComponentActivity() {
    private lateinit var pairing: Pairing

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pairing = Pairing(this)              // prima di onStart: registra la finestra di sistema
        WatchService.refresh(this)           // gli orologi attivi si ricollegano anche aprendo l'app
        enableEdgeToEdge()
        setContent {
            // Surface: dà a icone e testi il colore del tema (senza, le icone restano nere anche sul tema scuro)
            ModWatchTheme { Surface(color = MaterialTheme.colorScheme.background) {
                // Schermata attuale: "" l'elenco, "settings", HEALTH + indirizzo per la salute, l'indirizzo di un orologio, NOTIF/CALLS + indirizzo per le sue notifiche e chiamate delle app
                var screen by rememberSaveable { mutableStateOf("") }
                val home = { screen = "" }
                BackHandler(enabled = screen != "", onBack = home)
                when (screen) {
                    "" -> HomeScreen(pairing, onOpen = { screen = it }, onSettings = { screen = "settings" })
                    "settings" -> SettingsScreen(onBack = home)
                    else -> if (screen.startsWith(NOTIF)) {
                        val address = screen.removePrefix(NOTIF)
                        BackHandler { screen = address }
                        NotificationsScreen(address, onBack = { screen = address })
                    } else if (screen.startsWith(EDITOR)) {
                        val address = screen.removePrefix(EDITOR)
                        BackHandler { screen = address }
                        EditorScreen(address, onBack = { screen = address })
                    } else if (screen.startsWith(CALLS)) {
                        val address = screen.removePrefix(CALLS)
                        BackHandler { screen = address }
                        NotificationsScreen(address, calls = true, onBack = { screen = address })
                    } else if (screen.startsWith(HEALTH)) {
                        // HEALTH + scheda (0-2) + ":" + indirizzo
                        val rest = screen.removePrefix(HEALTH)
                        val address = rest.substringAfter(':')
                        BackHandler { screen = address }
                        HealthScreen(address, onBack = { screen = address }, tab = rest.substringBefore(':').toIntOrNull() ?: 0)
                    } else if (screen.startsWith(MENU)) {
                        val address = screen.removePrefix(MENU)
                        BackHandler { screen = address }
                        MenuScreen(address, onBack = { screen = address })
                    } else WatchScreen(screen, pairing, onBack = home, onNotifications = { screen = NOTIF + screen },
                        onAppCalls = { screen = CALLS + screen }, onEditor = { screen = EDITOR + screen }, onMenu = { screen = MENU + screen }, onHealth = { tab -> screen = "$HEALTH$tab:$screen" })
                }
            } }
        }
    }
}
