package it.mauronofrio.modwatch.pair

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import it.mauronofrio.modwatch.link.WatchService

/**
 * Android chiama questo servizio quando l'orologio associato torna a portata, anche con l'app chiusa:
 * da qui riparte il collegamento, subito. Quando l'orologio sparisce il collegamento riprova da solo.
 */
class PresenceService : CompanionDeviceService() {
    // Android 16 e successivi
    @androidx.annotation.RequiresApi(36)
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        if (event.event == DevicePresenceEvent.EVENT_BLE_APPEARED || event.event == DevicePresenceEvent.EVENT_BT_CONNECTED) appeared()
    }

    @Suppress("OVERRIDE_DEPRECATION")   // Android 13-15
    override fun onDeviceAppeared(info: AssociationInfo) = appeared()

    @Suppress("OVERRIDE_DEPRECATION")   // Android 12 e 12L
    override fun onDeviceAppeared(address: String) = appeared()

    // L'orologio è a portata: si riprova subito, senza aspettare l'attesa crescente tra un tentativo e l'altro
    private fun appeared() {
        WatchService.refresh(this)
        it.mauronofrio.modwatch.link.WatchHub.links.values.forEach { it.connectNow() }
    }
}
