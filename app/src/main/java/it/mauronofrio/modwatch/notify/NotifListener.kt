package it.mauronofrio.modwatch.notify

import it.mauronofrio.modwatch.link.EmojiText
import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import it.mauronofrio.modwatch.AppSettings
import it.mauronofrio.modwatch.WatchStore
import it.mauronofrio.modwatch.call.CallMonitor
import it.mauronofrio.modwatch.core.CallNotification
import it.mauronofrio.modwatch.core.NotificationRelay
import it.mauronofrio.modwatch.core.PhoneNotification
import it.mauronofrio.modwatch.core.gb
import it.mauronofrio.modwatch.core.messageText
import androidx.core.app.NotificationCompat
import androidx.core.os.BundleCompat
import it.mauronofrio.modwatch.core.watchAppName
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.music.MusicMonitor

/**
 * Riceve le notifiche del telefono (con l'accesso concesso dall'utente) e le inoltra a tutti gli orologi.
 * Cosa inoltrare lo decide NotificationRelay; qui si traduce soltanto da Android.
 */
class NotifListener : NotificationListenerService() {
    private lateinit var relay: NotificationRelay

    override fun onCreate() {
        super.onCreate()
        relay = NotificationRelay(packageName, (System.currentTimeMillis() / 1000).toInt(), AppSettings.sentNotifications(this))
        instance = this
    }

    override fun onDestroy() {
        if (instance == this) instance = null
        main.removeCallbacks(catchUp)
        super.onDestroy()
    }

    /** Notifica numero [id] eliminata sull'orologio [address]: si cancella anche sul telefono, se quell'orologio lo vuole. */
    fun act(address: String, id: Int, action: String) {
        if (action != "DISMISS") return
        val key = relay.keyOf(id) ?: return
        if (WatchStore.get(this, address)?.dismissOnPhone != false) runCatching { cancelNotification(key) }
    }

    override fun onListenerConnected() {
        MusicMonitor.start(this)
        main.removeCallbacks(catchUp)
        main.postDelayed(catchUp, 10_000)        // all'avvio dell'app i collegamenti nascono poco dopo
    }

    /** Le notifiche chiuse mentre l'app era ferma: l'orologio lo viene a sapere adesso. */
    private val catchUp = Runnable {
        val active = runCatching { activeNotifications?.map { it.key }?.toSet() }.getOrNull() ?: return@Runnable
        val gone = relay.keepOnly(active)
        gone.forEach { WatchHub.send(gb(it)) }
        if (gone.isNotEmpty()) AppSettings.setSentNotifications(this, relay.save())
    }
    private val main = Handler(Looper.getMainLooper())

    override fun onListenerDisconnected() = MusicMonitor.stop()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // La notifica della chiamata dà il nome di chi chiama: va alla parte delle chiamate, non alle notifiche
        if (sbn.notification.category == Notification.CATEGORY_CALL) {
            val n = sbn.notification
            val caller = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            if (CallMonitor.isPhoneApp(this, sbn.packageName)) CallMonitor.name(caller)
            else CallMonitor.appCallPosted(this, CallNotification(
                key = sbn.key, pkg = sbn.packageName, app = watchAppName(sbn.packageName, appName(this, sbn.packageName)), caller = caller,
                category = n.category, callType = n.extras.getInt("android.callType", 0),
                fullScreen = n.fullScreenIntent != null, actions = n.actions?.map { it.title?.toString().orEmpty() } ?: emptyList()
            ), n.actions?.map { it.actionIntent } ?: emptyList(),
                BundleCompat.getParcelable(n.extras, "android.declineIntent", PendingIntent::class.java))
        }
        AppSettings.markSeen(this, sbn.packageName)
        // Ogni orologio ha le sue scelte: si inoltra a chi la vuole
        val watches = WatchStore.all(this).filter { it.enabled && it.wants(sbn.packageName, phoneLocked()) }
        if (watches.isEmpty()) return
        val n = sbn.notification
        val x = n.extras
        var title = (x.getCharSequence(Notification.EXTRA_TITLE) ?: x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE))?.toString()
        var text = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT))?.toString()
        // Chat (WhatsApp, Telegram...): l'ultimo messaggio, e nei gruppi anche chi l'ha scritto
        NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.let { style ->
            val last = style.messages.lastOrNull() ?: return@let
            val (t, b) = messageText(style.conversationTitle?.toString() ?: title, style.isGroupConversation,
                last.person?.name?.toString(), last.text?.toString())
            title = t; text = b
        }
        val phone = PhoneNotification(
            key = sbn.key,
            pkg = sbn.packageName,
            app = watchAppName(sbn.packageName, appName(this, sbn.packageName)),
            title = title,
            text = text,
            ongoing = n.flags and Notification.FLAG_ONGOING_EVENT != 0,
            groupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            category = n.category,
        )
        relay.posted(phone) { true }?.let { m ->
            AppSettings.setSentNotifications(this, relay.save())
            val cmds = EmojiText.commands(m)
            watches.forEach { w -> cmds.forEach { WatchHub.sendTo(w.address, it) } }
        }
    }

    /** Bloccato o con lo schermo spento: chi non sta usando il telefono. */
    private fun phoneLocked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
        !getSystemService(PowerManager::class.java).isInteractive

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.notification.category == Notification.CATEGORY_CALL) CallMonitor.appCallRemoved(sbn.key)
        relay.removed(sbn.key)?.let {
            AppSettings.setSentNotifications(this, relay.save())
            WatchHub.send(gb(it))
        }
    }

    companion object {
        @Volatile var instance: NotifListener? = null

        fun appName(ctx: Context, pkg: String): String = runCatching {
            ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)

        /** L'utente ha concesso l'accesso alle notifiche? */
        fun hasAccess(ctx: Context): Boolean {
            val me = ComponentName(ctx, NotifListener::class.java).flattenToString()
            return Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")?.split(':')?.contains(me) == true
        }
    }
}
