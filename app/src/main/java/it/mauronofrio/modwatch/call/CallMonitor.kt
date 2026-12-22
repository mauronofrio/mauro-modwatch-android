package it.mauronofrio.modwatch.call

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.TelecomManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import it.mauronofrio.modwatch.WatchStore
import it.mauronofrio.modwatch.core.CallRelay
import it.mauronofrio.modwatch.core.gb
import it.mauronofrio.modwatch.link.WatchHub

/**
 * Le chiamate del telefono verso gli orologi che le vogliono. Lo stato viene dal telefono
 * (TelephonyCallback, permesso READ_PHONE_STATE), il nome dalla notifica della chiamata.
 * Si attiva con il servizio del collegamento (start/stop).
 */
object CallMonitor {
    private val relay = CallRelay()
    private var callback: TelephonyCallback? = null
    private lateinit var app: Context

    val PERMISSIONS = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS)

    fun hasPermissions(ctx: Context) = PERMISSIONS.all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** Comincia ad ascoltare le chiamate (se il permesso c'è e non lo sta già facendo). */
    @Synchronized
    fun start(ctx: Context) {
        app = ctx.applicationContext
        if (callback != null || ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return
        val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) {
                when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> send(relay.ringing())
                    TelephonyManager.CALL_STATE_OFFHOOK -> send(relay.answered())
                    TelephonyManager.CALL_STATE_IDLE -> send(relay.ended())
                }
            }
        }
        app.getSystemService(TelephonyManager::class.java).registerTelephonyCallback(app.mainExecutor, cb)
        callback = cb
    }

    @Synchronized
    fun stop() {
        callback?.let { app.getSystemService(TelephonyManager::class.java).unregisterTelephonyCallback(it) }
        callback = null
    }

    /** Il nome dalla notifica della chiamata (contatto, o numero se non è in rubrica). */
    fun name(name: String?) {
        if (::app.isInitialized) send(relay.name(name))
    }

    // Chiamata di prova: solo verso un orologio, senza toccare il telefono
    @Volatile private var testing: String? = null
    private val handler = Handler(Looper.getMainLooper())

    /** Una chiamata finta verso un orologio: si chiude da sola dopo 30 s o con Rifiuta. */
    fun test(ctx: Context, address: String) {
        app = ctx.applicationContext
        testing = address
        WatchHub.sendTo(address, gb(linkedMapOf("t" to "call", "cmd" to "incoming", "name" to "Chiamata di prova", "number" to "")))
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ endTest() }, 30_000)
    }

    private fun endTest() {
        testing?.let { WatchHub.sendTo(it, gb(linkedMapOf("t" to "call", "cmd" to "end"))) }
        testing = null
    }

    /** "Rifiuta" toccato sull'orologio. */
    @SuppressLint("MissingPermission")
    fun reject(ctx: Context) {
        if (testing != null) {
            handler.removeCallbacksAndMessages(null)
            testing = null
            handler.post { Toast.makeText(ctx.applicationContext, "Chiamata di prova rifiutata dall'orologio: funziona", Toast.LENGTH_LONG).show() }
            return
        }
        if (ctx.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) return
        @Suppress("DEPRECATION")   // endCall è deprecato per le app normali, ma resta l'unico modo per un accessorio
        runCatching { ctx.getSystemService(TelecomManager::class.java).endCall() }.onFailure { Log.w("CallMonitor", "Rifiuto non riuscito", it) }
    }

    private fun send(m: Map<String, Any?>?) {
        if (m == null) return
        val js = gb(m)
        WatchStore.all(app).filter { it.enabled && it.calls }.forEach { WatchHub.sendTo(it.address, js) }
    }
}
