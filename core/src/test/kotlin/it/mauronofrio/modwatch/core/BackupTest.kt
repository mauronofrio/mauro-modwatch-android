package it.mauronofrio.modwatch.core

import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val watch = WatchInfo("CD:B5:24:15:6E:53", 17, "Bangle base", mutedApps = setOf("com.a"), calls = false)
    private val blocks = listOf(
        HealthBlock(LocalDateTime.of(2026, 12, 21, 22, 0), 120, 60, 70, 3, 2),
        HealthBlock(LocalDateTime.of(2026, 12, 22, 3, 10), 0, 0, 0, 1, 5),
    )

    @Test
    fun roundTrip() {
        val files = mapOf("modwatch.json" to """{"goal":10000}""".toByteArray(), "mwface.blu.json" to byteArrayOf(1, 2, 3))
        val b = decodeBackup(encodeBackup(WatchBackup("2026-12-23T18:00", watch, 10000, blocks, files)))!!
        assertEquals("2026-12-23T18:00", b.created)
        assertEquals(watch, b.watch)
        assertEquals(10000, b.stepGoal)
        assertEquals(blocks, b.health)
        assertEquals(files.keys, b.watchFiles.keys)
        assertArrayEquals(byteArrayOf(1, 2, 3), b.watchFiles["mwface.blu.json"])
    }

    @Test
    fun onlyKnownWatchFiles() {
        assertTrue(isBackupWatchFile("modwatch.json"))
        assertTrue(isBackupWatchFile("modwatch.log.json"))
        assertTrue(isBackupWatchFile("mwlang.json"))
        assertTrue(isBackupWatchFile("mwface.digitale.json"))
        assertFalse(isBackupWatchFile("modwatch.app.js"))
        assertFalse(isBackupWatchFile("modwatch.5.boot.js"))
        assertFalse(isBackupWatchFile(".boot0"))
        assertFalse(isBackupWatchFile("mwface.../x.json"))
        // Un file sconosciuto dentro il backup si ignora: non si scrive sull'orologio
        val z = zip(mapOf("backup.json" to """{"version":1,"created":"x","stepGoal":8000,"watch":${Watches.encode(listOf(watch))}}""",
            "health.csv" to "2026-12-21T22:00,120,60,70,3,2\nrotta\n", "watch/modwatch.app.js" to "evil", "watch/modwatch.json" to "{}"))
        val b = decodeBackup(z)!!
        assertEquals(setOf("modwatch.json"), b.watchFiles.keys)
        assertEquals(1, b.health.size)
    }

    @Test
    fun watchReplies() {
        assertEquals(listOf("modwatch.json", "mwface.blu.json"), parseBackupFileList("""["modwatch.json","modwatch.app.js","mwface.blu.json"]"""))
        assertEquals(emptyList<String>(), parseBackupFileList("null"))
        assertArrayEquals("ciao".toByteArray(), decodeBase64Reply("\"Y2lhbw==\""))
        assertNull(decodeBase64Reply("\"%%\""))
    }

    @Test
    fun listQueryRunsOnEspruino() {
        // Espruino ignores counted quantifiers like {1,30}: the watch faces would not be listed.
        assertFalse(Regex("""\{\d""").containsMatchIn(BACKUP_LIST_QUERY))
        assertTrue(BACKUP_LIST_QUERY.contains("""mwface\.[A-Za-z0-9_-]+\.json"""))
    }

    @Test
    fun notABackup() {
        assertNull(decodeBackup("ciao".toByteArray()))
        assertNull(decodeBackup(zip(mapOf("altro.txt" to "x"))))
        assertNull(decodeBackup(zip(mapOf("backup.json" to """{"version":99,"created":"x","stepGoal":1,"watch":[]}"""))))
    }

    private fun zip(m: Map<String, String>): ByteArray {
        val o = ByteArrayOutputStream()
        ZipOutputStream(o).use { z -> m.forEach { (k, v) -> z.putNextEntry(ZipEntry(k)); z.write(v.toByteArray()); z.closeEntry() } }
        return o.toByteArray()
    }
}
