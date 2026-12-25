package it.mauronofrio.modwatch.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.ComponentInfo
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.os.Handler
import android.os.Looper
import android.service.media.MediaBrowserService
import android.util.Log
import android.view.KeyEvent
import it.mauronofrio.modwatch.core.Player
import it.mauronofrio.modwatch.core.isMusicPlayer

/** Le app del telefono che possono suonare, e come avviarne una precisa. */
object PlayerApps {
    private const val TAG = "PlayerApps"
    private val BROWSER = Intent(MediaBrowserService.SERVICE_INTERFACE)
    private val BUTTON = Intent(Intent.ACTION_MEDIA_BUTTON)
    private val MUSIC = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC)
    private val main = Handler(Looper.getMainLooper())

    fun installed(ctx: Context): List<Player> {
        val pm = ctx.packageManager
        val declared = pm.queryIntentActivities(MUSIC, 0).map { it.activityInfo.packageName }.toSet()
        val able = pm.queryIntentServices(BROWSER, 0).map { it.serviceInfo.packageName } +
            pm.queryBroadcastReceivers(BUTTON, 0).map { it.activityInfo.packageName }
        return (declared + able).filter { it != ctx.packageName && pm.getLaunchIntentForPackage(it) != null }.map {
            val audio = runCatching { pm.getApplicationInfo(it, 0).category }.getOrNull() == ApplicationInfo.CATEGORY_AUDIO
            Player(it, isMusicPlayer(it, audio || it in declared))
        }
    }

    fun name(ctx: Context, pkg: String): String =
        runCatching { ctx.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg)

    /** Fa suonare [pkg] senza aprirlo sullo schermo: dal suo servizio multimediale, o con il tasto Play mandato solo a lui. */
    fun play(ctx: Context, pkg: String) {
        val service = ctx.packageManager.queryIntentServices(Intent(BROWSER).setPackage(pkg), 0).firstOrNull()?.serviceInfo?.takeIf(::usable)
        if (service == null) return button(ctx, pkg)
        var browser: MediaBrowser? = null
        var done = false
        fun fallback() { if (!done) { done = true; button(ctx, pkg) } }
        browser = MediaBrowser(ctx, ComponentName(pkg, service.name), object : MediaBrowser.ConnectionCallback() {
            override fun onConnected() {
                if (done) return
                done = true
                runCatching { MediaController(ctx, browser!!.sessionToken).transportControls.play() }
                    .onFailure { Log.w(TAG, "Play non riuscito", it); button(ctx, pkg) }
            }
            // Alcuni lettori accettano solo le app che conoscono
            override fun onConnectionFailed() = fallback()
        }, null)
        runCatching { browser.connect() }.onFailure { fallback() }
        main.postDelayed({ fallback() }, 4_000)
        // Il collegamento tiene vivo il lettore finché non è partito
        main.postDelayed({ runCatching { browser.disconnect() } }, 15_000)
    }

    private fun button(ctx: Context, pkg: String) {
        val r = ctx.packageManager.queryBroadcastReceivers(Intent(BUTTON).setPackage(pkg), 0).firstOrNull()?.activityInfo?.takeIf(::usable) ?: return
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) runCatching {
            ctx.sendOrderedBroadcast(
                Intent(BUTTON).setComponent(ComponentName(pkg, r.name)).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY)), null)
        }.onFailure { Log.w(TAG, "Tasto Play non riuscito", it) }
    }

    /** Apre l'app sullo schermo: l'ultima possibilità, se non parte da sola. */
    fun open(ctx: Context, pkg: String) {
        runCatching { ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Log.w(TAG, "Lettore non aperto", it) }
    }

    private fun usable(c: ComponentInfo) = c.exported && when (c) {
        is android.content.pm.ServiceInfo -> c.permission == null
        is android.content.pm.ActivityInfo -> c.permission == null
        else -> false
    }
}
