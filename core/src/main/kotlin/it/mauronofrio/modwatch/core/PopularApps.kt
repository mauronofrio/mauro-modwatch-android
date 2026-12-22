package it.mauronofrio.modwatch.core

/**
 * Le app le cui notifiche arrivano all'orologio senza doverle accendere: messaggi, email, social,
 * calendario e telefono. Tutte le altre si accendono a mano (sono quasi sempre pubblicità o avvisi di servizio).
 */
object PopularApps {
    val PACKAGES = setOf(
        // messaggi
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus",
        "org.thoughtcrime.securesms",
        "com.facebook.orca", "com.viber.voip", "jp.naver.line.android", "com.skype.raider",
        "com.google.android.apps.messaging", "com.android.mms", "com.oneplus.mms", "com.samsung.android.messaging",
        "com.google.android.apps.dynamite", "com.microsoft.teams", "com.Slack", "com.discord",
        // email
        "com.google.android.gm", "com.microsoft.office.outlook", "ch.protonmail.android", "com.yahoo.mobile.client.android.mail",
        "it.libero.mail", "com.samsung.android.email.provider",
        // social
        "com.instagram.android", "com.instagram.barcelona", "com.facebook.katana", "com.twitter.android",
        "com.zhiliaoapp.musically", "com.snapchat.android", "com.linkedin.android", "com.reddit.frontpage",
        // calendario e telefono (chiamate perse, segreteria)
        "com.google.android.calendar", "com.samsung.android.calendar", "com.android.calendar",
        "com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer", "com.oplus.dialer",
    )
}
