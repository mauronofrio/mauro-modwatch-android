package it.mauronofrio.modwatch.music

import it.mauronofrio.modwatch.link.EmojiText
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import it.mauronofrio.modwatch.core.gb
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

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { pick(it) }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = sendInfo()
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

    fun stop() {
        runCatching { msm?.removeOnActiveSessionsChangedListener(sessions) }
        controller?.unregisterCallback(callback)
        controller = null
    }

    /** Il lettore che sta suonando, o il primo attivo. */
    private fun pick(list: List<MediaController>?) {
        val c = list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list?.firstOrNull()
        if (c?.sessionToken == controller?.sessionToken) return
        controller?.unregisterCallback(callback)
        controller = c
        c?.registerCallback(callback, main)
        lastInfo = ""; lastState = ""
        sendInfo(); sendState()
    }

    private fun sendInfo() {
        val m = controller?.metadata ?: return
        val cmds = EmojiText.commands(linkedMapOf(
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
        val s = controller?.playbackState ?: return
        val js = gb(linkedMapOf("t" to "musicstate", "state" to if (s.state == PlaybackState.STATE_PLAYING) "play" else "pause",
            "position" to s.position / 1000))
        if (js.substringBefore(",position") != lastState.substringBefore(",position")) { lastState = js; WatchHub.send(js) }
    }

    /** Un comando dall'orologio; "info": ha appena aperto Musica e non sa che brano c'è. */
    fun command(ctx: Context, cmd: String) = main.post {
        if (cmd == "info") {
            lastInfo = ""; lastState = ""
            sendInfo(); sendState()
            return@post
        }
        val t = controller?.transportControls
        // Nessun lettore attivo: il tasto multimediale va all'ultimo usato, che Android riavvia (come le cuffie)
        if (t == null) {
            val key = when (cmd) {
                "play", "playpause" -> KeyEvent.KEYCODE_MEDIA_PLAY
                "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                else -> null
            }
            if (key != null) {
                val am = ctx.getSystemService(AudioManager::class.java)
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
                return@post
            }
        }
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
}
