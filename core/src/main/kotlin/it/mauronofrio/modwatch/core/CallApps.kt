package it.mauronofrio.modwatch.core

/** Le app di chiamata che squillano sull'orologio senza doverle accendere. */
object CallApps {
    val DEFAULT = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.thoughtcrime.securesms", "com.facebook.orca",
        "com.instagram.android", "com.viber.voip", "com.skype.raider", "com.microsoft.teams", "com.discord",
    ) + TELEGRAM

    /** Telegram e le sue versioni alternative: stesso codice, stessa icona sull'orologio. */
    val TELEGRAM: Set<String> get() = setOf(
        "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram",
        "tw.nekomimi.nekogram", "xyz.nextalone.nagram", "com.exteragram.messenger", "it.octogram.android",
        "uz.unnarsx.cherrygram", "org.forkgram.messenger", "app.nicegram", "ir.ilmili.telegraph", "org.telegram.bgram",
        "com.iMe.android", "app.owlgram.android", "org.telegram.mdgram", "com.radolyn.ayugram",
    )
}

/**
 * Il nome dell'app come lo deve vedere l'orologio, che ne ricava l'icona: le versioni di Telegram
 * diventano "Telegram" (anche quelle non in elenco, se il pacchetto contiene "telegram").
 */
fun watchAppName(pkg: String, label: String): String =
    if (pkg in CallApps.TELEGRAM || "telegram" in pkg.lowercase()) "Telegram" else label
