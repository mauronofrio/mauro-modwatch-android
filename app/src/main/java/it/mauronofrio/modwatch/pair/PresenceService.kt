package it.mauronofrio.modwatch.pair

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import it.mauronofrio.modwatch.WatchStore
import it.mauronofrio.modwatch.link.WatchService

/**
 * Android chiama questo servizio quando l'orologio associato torna a portata, anche con l'app chiusa:
 * da qui riparte il collegamento, subito. Quando l'orologio sparisce il collegamento riprova da solo.
 */
class PresenceService : CompanionDeviceService() {
    // Android 16 e successivi
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        if (event.event == DevicePresenceEvent.EVENT_BLE_APPEARED || event.event == DevicePresenceEvent.EVENT_BT_CONNECTED) appeared()
    }

    @Suppress("OVERRIDE_DEPRECATION")   // Android 13-15
    override fun onDeviceAppeared(info: AssociationInfo) = appeared()

    @Suppress("OVERRIDE_DEPRECATION")   // Android 12 e 12L
    override fun onDeviceAppeared(address: String) = appeared()

    private fun appeared() {
        val address = WatchStore.address(this) ?: return
        startForegroundService(WatchService.intent(this, address))
    }
}
