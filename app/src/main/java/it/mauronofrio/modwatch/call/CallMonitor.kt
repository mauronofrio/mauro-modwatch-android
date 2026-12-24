package it.mauronofrio.modwatch.call

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
import it.mauronofrio.modwatch.link.EmojiText
import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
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
import it.mauronofrio.modwatch.core.AppCalls
import it.mauronofrio.modwatch.core.CallNotification
import it.mauronofrio.modwatch.core.CallRelay
import it.mauronofrio.modwatch.core.WatchInfo
import it.mauronofrio.modwatch.core.declineAction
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
        WatchHub.sendTo(address, gb(linkedMapOf("t" to "call", "cmd" to "incoming", "name" to tr(R.string.test_call), "number" to "")))
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ endTest() }, 30_000)
    }

    private fun endTest() {
        testing?.let { WatchHub.sendTo(it, gb(linkedMapOf("t" to "call", "cmd" to "end"))) }
        testing = null
    }

    // Chiamate delle app (WhatsApp, Telegram, Instagram...): dalle loro notifiche di chiamata
    private val appCalls = AppCalls()
    private var declineIntent: PendingIntent? = null

    /** Il telefono di sistema: le sue notifiche di chiamata le gestisce già la parte telefonica. */
    fun isPhoneApp(ctx: Context, pkg: String): Boolean {
        val t = ctx.getSystemService(TelecomManager::class.java)
        return pkg == t.defaultDialerPackage || pkg == t.systemDialerPackage || pkg == "com.android.server.telecom"
    }

    /** [decline]: il rifiuto dichiarato dalla notifica (stile di chiamata di Android), uguale in ogni lingua. */
    fun appCallPosted(ctx: Context, n: CallNotification, actions: List<PendingIntent?>, decline: PendingIntent?) {
        app = ctx.applicationContext
        val m = appCalls.posted(n)
        // Solo gli orologi che vogliono le chiamate di quest'app; la fine va a tutti (chi non l'aveva la ignora)
        if (m?.get("cmd") == "incoming" && WatchStore.all(app).none { it.enabled && it.wantsCall(n.pkg) }) return
        if (appCalls.ringingKey == n.key) declineIntent = decline ?: declineAction(n.actions)?.let { actions.getOrNull(it) }
        send(m) { it.wantsCall(n.pkg) || m?.get("cmd") != "incoming" }
    }

    fun appCallRemoved(key: String) {
        if (!::app.isInitialized) return
        send(appCalls.removed(key)) { true }
        if (appCalls.ringingKey == null) declineIntent = null
    }

    /** "Rifiuta" toccato sull'orologio. */
    @SuppressLint("MissingPermission")
    fun reject(ctx: Context) {
        if (testing != null) {
            handler.removeCallbacksAndMessages(null)
            testing = null
            handler.post { Toast.makeText(ctx.applicationContext, tr(R.string.test_call_rejected), Toast.LENGTH_LONG).show() }
            return
        }
        // Chiamata di un'app: si preme il suo pulsante "Rifiuta"
        if (appCalls.ringingKey != null) {
            val i = declineIntent
            if (i != null) runCatching { i.send() }.onFailure { Log.w("CallMonitor", "Rifiuto dell'app non riuscito", it) }
            return
        }
        if (ctx.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) return
        @Suppress("DEPRECATION")   // endCall è deprecato per le app normali, ma resta l'unico modo per un accessorio
        runCatching { ctx.getSystemService(TelecomManager::class.java).endCall() }.onFailure { Log.w("CallMonitor", "Rifiuto non riuscito", it) }
    }

    /** Agli orologi attivi che vogliono la chiamata: di serie quelli con le chiamate telefoniche accese. */
    private fun send(m: Map<String, Any?>?, wants: (WatchInfo) -> Boolean = { it.calls }) {
        if (m == null) return
        val cmds = EmojiText.commands(m)
        WatchStore.all(app).filter { it.enabled && wants(it) }.forEach { w -> cmds.forEach { WatchHub.sendTo(w.address, it) } }
    }
}
