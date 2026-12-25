package it.mauronofrio.modwatch.music

import it.mauronofrio.modwatch.link.EmojiText
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import it.mauronofrio.modwatch.AppSettings
import it.mauronofrio.modwatch.R
import it.mauronofrio.modwatch.core.OpenPlayer
import it.mauronofrio.modwatch.core.gb
import it.mauronofrio.modwatch.core.playerToControl
import it.mauronofrio.modwatch.core.playerToStart
import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.notify.NotifListener

/**
 * La musica del telefono sull'orologio: segue il lettore che sta suonando (Spotify, YouTube Music...),
 * manda titolo, artista e stato, ed esegue i comandi dell'orologio. Serve l'accesso alle notifiche.
 */
object MusicMonitor {
    private val main = Handler(Looper.getMainLooper())
    private var msm: MediaSessionManager? = null
    private var component: ComponentName? = null
    private var controller: MediaController? = null
    private lateinit var app: Context
    private var lastInfo = ""
    private var lastState = ""
    private var musicApps = emptySet<String>()       // i lettori di musica installati
    private var wanted: String? = null               // il lettore appena avviato dall'orologio, finché non suona

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { pick(it) }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { if (metadata != null) sendInfo() }   // null: sta cambiando brano
        override fun onPlaybackStateChanged(state: PlaybackState?) = sendState()
        override fun onSessionDestroyed() = pick(component?.let { msm?.getActiveSessions(it) })
    }

    fun start(ctx: Context) {
        app = ctx.applicationContext
        val m = app.getSystemService(MediaSessionManager::class.java)
        val c = ComponentName(app, NotifListener::class.java)
        msm = m; component = c
        runCatching {
            m.addOnActiveSessionsChangedListener(sessions, c, main)
            pick(m.getActiveSessions(c))
        }
    }

    private fun trusted(pkg: String): Boolean {
        if (pkg !in musicApps) musicApps = PlayerApps.installed(app).filter { it.music }.map { it.pkg }.toSet()
        return pkg in musicApps || pkg == AppSettings.player(app) || pkg == controller?.packageName
    }

    fun stop() {
        runCatching { msm?.removeOnActiveSessionsChangedListener(sessions) }
        controller?.unregisterCallback(callback)
        controller = null
    }

    /** Il lettore che sta suonando, o il primo in pausa tra quelli di musica (non un'app qualsiasi che sa parlare). */
    private fun pick(list: List<MediaController>?) {
        val open = list.orEmpty()
        val c = open.firstOrNull { it.packageName == wanted }
            ?: open.getOrNull(playerToControl(open.map { OpenPlayer(it.packageName, it.playbackState?.state == PlaybackState.STATE_PLAYING) }, ::trusted))
        if (c?.sessionToken == controller?.sessionToken) return
        controller?.unregisterCallback(callback)
        controller = c
        c?.registerCallback(callback, main)
        lastInfo = ""; lastState = ""
        sendInfo(); sendState()
    }

    /** Il brano; senza un lettore aperto (o senza brano) l'orologio toglie il titolo che mostrava. */
    private fun sendInfo() {
        val m = controller?.metadata
        val cmds = EmojiText.commands(if (m == null) mapOf("t" to "musicinfo", "track" to "", "artist" to "") else linkedMapOf(
            "t" to "musicinfo",
            "track" to m.getString(MediaMetadata.METADATA_KEY_TITLE),
            "artist" to (m.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)),
            "album" to m.getString(MediaMetadata.METADATA_KEY_ALBUM),
            "dur" to m.getLong(MediaMetadata.METADATA_KEY_DURATION).takeIf { it > 0 }?.div(1000),
        ))
        val js = cmds.joinToString("\n")
        if (js != lastInfo) { lastInfo = js; cmds.forEach { WatchHub.send(it) } }
    }

    private fun sendState() {
        val s = controller?.playbackState
        if (s?.state == PlaybackState.STATE_PLAYING) controller?.packageName?.let {
            if (it == wanted) wanted = null
            if (it != AppSettings.lastPlayer(app) && trusted(it) && it in musicApps) AppSettings.setLastPlayer(app, it)
        }
        val js = gb(linkedMapOf("t" to "musicstate", "state" to if (s?.state == PlaybackState.STATE_PLAYING) "play" else "pause",
            "position" to (s?.position ?: 0) / 1000))
        if (js.substringBefore(",position") != lastState.substringBefore(",position")) { lastState = js; WatchHub.send(js) }
    }

    /** Un comando dall'orologio; "info": ha appena aperto Musica e non sa che brano c'è (o si è appena collegato). */
    fun command(ctx: Context, cmd: String) = main.post {
        if (cmd == "info") {
            lastInfo = ""; lastState = ""
            sendInfo(); sendState()
            return@post
        }
        val t = controller?.transportControls
        if (t == null && cmd in listOf("play", "playpause", "next", "previous")) return@post startPlayer(ctx)
        when (cmd) {
            "play" -> t?.play()
            "pause" -> t?.pause()
            "playpause" -> if (controller?.playbackState?.state == PlaybackState.STATE_PLAYING) t?.pause() else t?.play()
            "next" -> t?.skipToNext()
            "previous" -> t?.skipToPrevious()
            "volumeup", "volumedown" -> ctx.getSystemService(AudioManager::class.java).adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (cmd == "volumeup") AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                AudioManager.FLAG_SHOW_UI
            )
        }
    }

    /** Nessun lettore pronto: si avvia quello scelto nelle impostazioni (o l'ultimo usato), mai uno a caso. */
    private fun startPlayer(ctx: Context) {
        val pkg = playerToStart(AppSettings.player(ctx), AppSettings.lastPlayer(ctx), PlayerApps.installed(ctx))
        if (pkg == null) {
            WatchHub.send(gb(linkedMapOf("t" to "musicinfo", "track" to tr(R.string.player_choose), "artist" to "")))
            WatchHub.send(gb(linkedMapOf("t" to "musicstate", "state" to "pause")))
            return
        }
        if (wanted == pkg) return                    // sta già partendo
        wanted = pkg
        PlayerApps.play(ctx, pkg)
        // Il lettore c'è ma non suona: gli si ripete Play; se non c'è, lo si apre
        main.postDelayed({
            if (wanted != pkg) return@postDelayed
            val c = controller?.takeIf { it.packageName == pkg }
            if (c != null) c.transportControls.play() else PlayerApps.open(ctx, pkg)
        }, 6_000)
        main.postDelayed({
            if (wanted != pkg) return@postDelayed
            controller?.takeIf { it.packageName == pkg }?.transportControls?.play()
            wanted = null
        }, 12_000)
    }
}
