package it.mauronofrio.modwatch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import it.mauronofrio.modwatch.link.WatchService
import it.mauronofrio.modwatch.pair.Pairing
import it.mauronofrio.modwatch.ui.HomeScreen
import it.mauronofrio.modwatch.ui.ModWatchTheme

class MainActivity : ComponentActivity() {
    private lateinit var pairing: Pairing

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pairing = Pairing(this)              // prima di onStart: registra la finestra di sistema
        // Orologio già associato: il collegamento riparte anche aprendo l'app
        WatchStore.address(this)?.let { startForegroundService(WatchService.intent(this, it)) }
        enableEdgeToEdge()
        setContent { ModWatchTheme { HomeScreen(pairing) } }
    }
}
