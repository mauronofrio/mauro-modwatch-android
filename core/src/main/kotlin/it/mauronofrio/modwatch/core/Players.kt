package it.mauronofrio.modwatch.core

/**
 * Quale lettore comandare dall'orologio. Android non distingue i lettori di musica dalle altre app che suonano
 * qualcosa (un lettore di PDF che legge ad alta voce si dichiara allo stesso modo): qui i nomi conosciuti.
 */
private val KNOWN_PLAYERS = setOf(
    "com.spotify.music", "com.spotify.lite", "com.google.android.apps.youtube.music", "com.amazon.mp3", "com.apple.android.music",
    "deezer.android.app", "com.aspiro.tidal", "com.soundcloud.android", "com.qobuz.music", "com.pandora.android", "com.bandcamp.android",
    "com.google.android.apps.podcasts", "au.com.shiftyjelly.pocketcasts", "com.audible.application", "tunein.player",
    "com.maxmpz.audioplayer", "org.videolan.vlc", "com.foobar2000.foobar2000", "in.krosbits.musicolet", "com.kodarkooperativet.blackplayerfree",
    "org.fossify.musicplayer", "org.oxycblt.auxio", "code.name.monkey.retromusic", "com.poupa.vinylmusicplayer", "org.schabi.newpipe",
    "com.plexapp.plexamp", "org.jellyfin.mobile", "com.heytap.music", "com.sec.android.app.music", "com.miui.player", "com.huawei.music",
    "com.sonyericsson.music", "com.google.android.music", "com.netease.cloudmusic", "com.tencent.qqmusic", "ru.yandex.music",
)

/** Un'app che può suonare; [music]: quasi certamente un lettore di musica (in cima all'elenco, e usabile da sola). */
data class Player(val pkg: String, val music: Boolean)

/** [declared]: l'app si presenta ad Android come app di musica. */
fun isMusicPlayer(pkg: String, declared: Boolean) = declared || pkg in KNOWN_PLAYERS

/**
 * Il lettore da avviare quando nessuno è pronto: quello scelto, altrimenti l'ultimo usato, altrimenti l'unico
 * lettore di musica installato. Null se la scelta tocca alla persona.
 */
fun playerToStart(chosen: String?, last: String?, installed: List<Player>): String? {
    if (installed.any { it.pkg == chosen }) return chosen
    val music = installed.filter { it.music }.map { it.pkg }
    return last?.takeIf { it in music } ?: music.singleOrNull()
}

/** Un lettore già aperto. */
data class OpenPlayer(val pkg: String, val playing: Boolean)

/**
 * L'indice del lettore da comandare: quello che sta suonando (qualunque app sia), altrimenti il primo in pausa
 * accettato da [trusted]. -1 se nessuno: un'app qualsiasi ferma non deve ricevere il Play dell'orologio.
 */
fun playerToControl(open: List<OpenPlayer>, trusted: (String) -> Boolean): Int =
    open.indexOfFirst { it.playing }.takeIf { it >= 0 } ?: open.indexOfFirst { trusted(it.pkg) }
