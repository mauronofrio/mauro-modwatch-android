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
}
