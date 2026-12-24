package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    @Test
    fun readsTheLatestRelease() {
        val r = parseLatestRelease("""{"tag_name":"v1.1.0","html_url":"https://github.com/x/y/releases/tag/v1.1.0",
            "assets":[{"name":"notes.txt","browser_download_url":"https://a/notes.txt"},
                      {"name":"mauro-modwatch-1.1.0.APK","browser_download_url":"https://a/app.apk"}]}""")!!
        assertEquals(LatestRelease("v1.1.0", "https://a/app.apk", "https://github.com/x/y/releases/tag/v1.1.0"), r)
        // Senza APK si apre la pagina della versione; senza pagina, l'elenco delle versioni
        assertEquals("https://p", parseLatestRelease("""{"tag_name":"v2","html_url":"https://p","assets":[]}""")!!.downloadUrl)
        assertEquals(APP_RELEASES_PAGE, parseLatestRelease("""{"tag_name":"v2","assets":[{"name":"a.apk","browser_download_url":"https://a"}]}""")!!.notesUrl)
        // Niente versione (404, testo rotto): nessun aggiornamento, nessun errore
        assertNull(parseLatestRelease("""{"message":"Not Found"}"""))
        assertNull(parseLatestRelease("[]"))
        assertNull(parseLatestRelease("non è json"))
    }

    @Test
    fun comparesVersions() {
        assertTrue(isNewerVersion(current = "1.0.0", latest = "v1.0.1"))
        assertTrue(isNewerVersion(current = "1.0.5", latest = "V1.1"))
        assertTrue(isNewerVersion(current = "0.9.9", latest = "1.0.0-beta"))
        assertFalse(isNewerVersion(current = "1.1.0", latest = "v1.1.0"))
        assertFalse(isNewerVersion(current = "1.2.0", latest = "v1.1.9+5"))
        assertFalse(isNewerVersion(current = "1.0.0", latest = "boh"))
    }

    @Test
    fun checksAgainAfterAWhileAndSoonerIfItFailed() {
        val min = 60_000L; val now = 1_000_000_000L
        assertTrue(updateCheckDue(now, null, null))
        assertFalse(updateCheckDue(now, lastOk = now - 60 * min, lastTry = now - 60 * min))
        assertTrue(updateCheckDue(now, lastOk = now - 6 * 60 * min, lastTry = now - 6 * 60 * min))
        // Senza rete: si riprova riaprendo l'app, ma non a raffica
        assertFalse(updateCheckDue(now, lastOk = null, lastTry = now - 1 * min))
        assertTrue(updateCheckDue(now, lastOk = null, lastTry = now - 2 * min))
        assertTrue(updateCheckDue(now, lastOk = now - 7 * 60 * min, lastTry = now - 2 * min))
        // Ora del telefono spostata indietro
        assertTrue(updateCheckDue(now, lastOk = now + min, lastTry = now + min))
    }
}
