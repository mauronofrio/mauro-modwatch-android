package it.mauronofrio.modwatch.pair

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.le.ScanResult
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.IntentSender
import android.os.Build
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import it.mauronofrio.modwatch.WatchStore
import it.mauronofrio.modwatch.core.WatchInfo
import it.mauronofrio.modwatch.core.Watches
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.link.WatchService
import java.util.regex.Pattern

/**
 * Associazione dell'orologio con il Companion Device Manager e abbinamento con il codice.
 * Va creata in onCreate dell'attività (registra il risultato della finestra di sistema).
 * Android, da qui in poi, avvisa l'app quando l'orologio è a portata (vedi PresenceService).
 */
@SuppressLint("MissingPermission")   // si avvia solo dopo aver ottenuto BLUETOOTH_CONNECT
class Pairing(private val activity: ComponentActivity) {
    private val cdm = activity.getSystemService(CompanionDeviceManager::class.java)
    private var onDone: (Boolean) -> Unit = {}

    private val chooser = activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val data = r.data
        val device = data?.let { deviceFrom(it) }
        if (r.resultCode != android.app.Activity.RESULT_OK || device == null) return@registerForActivityResult onDone(false)
        val id = if (Build.VERSION.SDK_INT >= 33) {
            data.getParcelableExtra(CompanionDeviceManager.EXTRA_ASSOCIATION, AssociationInfo::class.java)?.id ?: -1
        } else -1
        if (WatchStore.all(activity).none { it.address == device.address } && WatchStore.all(activity).size >= Watches.MAX)
            return@registerForActivityResult onDone(false)
        bond(device) { ok ->
            if (ok) {
                WatchStore.update(activity) { Watches.add(it, WatchInfo(device.address, id, Watches.defaultName(device.address))) }
                observe(device.address, id)
                WatchService.refresh(activity)
            }
            onDone(ok)
        }
    }

    /** Apre la ricerca del sistema, filtrata sui Bangle.js. */
    fun start(onDone: (Boolean) -> Unit) {
        this.onDone = onDone
        val filter = BluetoothLeDeviceFilter.Builder().setNamePattern(Pattern.compile("Bangle\\.js.*")).build()
        val request = AssociationRequest.Builder()
            .addDeviceFilter(filter)
            .setSingleDevice(false)
            .setDeviceProfile(AssociationRequest.DEVICE_PROFILE_WATCH)
            .build()
        val open = { sender: IntentSender -> chooser.launch(IntentSenderRequest.Builder(sender).build()) }
        // Un rifiuto del sistema non deve chiudere l'app: diventa "abbinamento non riuscito"
        runCatching { associate(request, open) }.onFailure {
            Log.e("Pairing", "Associazione rifiutata", it)
            onDone(false)
        }
    }

    private fun associate(request: AssociationRequest, open: (IntentSender) -> Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            cdm.associate(request, activity.mainExecutor, object : CompanionDeviceManager.Callback() {
                override fun onAssociationPending(sender: IntentSender) = open(sender)
                override fun onAssociationCreated(info: AssociationInfo) {}
                override fun onFailure(error: CharSequence?) = onDone(false)
            })
        } else {
            @Suppress("DEPRECATION")
            cdm.associate(request, object : CompanionDeviceManager.Callback() {
                @Suppress("OVERRIDE_DEPRECATION")   // serve solo fino ad Android 12L
                override fun onDeviceFound(sender: IntentSender) = open(sender)
                override fun onFailure(error: CharSequence?) = onDone(false)
            }, null)
        }
    }

    /** Dimentica un orologio: niente più collegamento né avvisi di presenza. L'abbinamento di Android resta. */
    fun forget(address: String) {
        val id = WatchStore.get(activity, address)?.associationId ?: -1
        runCatching {
            if (Build.VERSION.SDK_INT >= 36 && id >= 0)
                cdm.stopObservingDevicePresence(ObservingDevicePresenceRequest.Builder().setAssociationId(id).build())
            else @Suppress("DEPRECATION") cdm.stopObservingDevicePresence(address)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 33 && id >= 0) cdm.disassociate(id)
            else @Suppress("DEPRECATION") cdm.disassociate(address)
        }
        WatchStore.update(activity) { Watches.remove(it, address) }
        WatchService.refresh(activity)
        WatchHub.forget(address)
    }

    private fun observe(address: String, id: Int) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 36 && id >= 0)
                cdm.startObservingDevicePresence(ObservingDevicePresenceRequest.Builder().setAssociationId(id).build())
            else @Suppress("DEPRECATION") cdm.startObservingDevicePresence(address)
        }
    }

    private fun deviceFrom(data: Intent): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) {
            // Da Android 13 il dispositivo scelto arriva con l'associazione
            data.getParcelableExtra(CompanionDeviceManager.EXTRA_ASSOCIATION, AssociationInfo::class.java)
                ?.deviceMacAddress?.let { mac ->
                    activity.getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice(mac.toString().uppercase())
                }
        } else {
            @Suppress("DEPRECATION")
            when (val d = data.getParcelableExtra<android.os.Parcelable>(CompanionDeviceManager.EXTRA_DEVICE)) {
                is ScanResult -> d.device
                is BluetoothDevice -> d
                else -> null
            }
        }

    /**
     * Abbinamento con il codice: se il telefono è già abbinato (anche da un'altra app) lo riusa.
     * Altrimenti Android chiede il codice che compare sull'orologio.
     */
    private fun bond(device: BluetoothDevice, done: (Boolean) -> Unit) {
        if (device.bondState == BluetoothDevice.BOND_BONDED) return done(true)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                val d = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                else @Suppress("DEPRECATION") i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                if (d?.address != device.address) return
                when (i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)) {
                    BluetoothDevice.BOND_BONDED -> { activity.unregisterReceiver(this); done(true) }
                    BluetoothDevice.BOND_NONE -> { activity.unregisterReceiver(this); done(false) }
                }
            }
        }
        activity.registerReceiver(receiver, IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED), Context.RECEIVER_EXPORTED)
        if (!device.createBond()) { activity.unregisterReceiver(receiver); done(false) }
    }
}
