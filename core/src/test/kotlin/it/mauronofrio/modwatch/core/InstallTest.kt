package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.CRC32

class InstallTest {
    @Test
    fun versionsCompareByNumber() {
        assertTrue(isNewer("1.10.0", "1.9.3"))
        assertTrue(isNewer("1.3.0", "1.2.0"))
        assertFalse(isNewer("1.3.0", "1.3.0"))
        assertFalse(isNewer("1.2.9", "1.3"))
        assertTrue(isNewer("1.3.0", null))       // non installato
    }

    @Test
    fun theWatchSaysWhichModWatchItHas() {
        assertEquals(WatchMessage.Version("2v29", "1.2.0"), parseLine("{\"t\":\"ver\",\"fw\":\"2v29\",\"hw\":2,\"mw\":\"1.2.0\"}"))
        assertEquals(WatchMessage.Version("2v29", null), parseLine("{\"t\":\"ver\",\"fw\":\"2v29\",\"hw\":2}"))
        assertTrue(requestStatus().contains("modwatch.info"))
    }

    @Test
    fun manifest() {
        val m = parseManifest("""{"app":"mauro-modwatch","version":"1.3.0","start":"modwatch.app.js",
            "files":[{"name":"modwatch.app.js","size":3,"sha256":"abc"}]}""")!!
        assertEquals("1.3.0", m.version)
        assertEquals("modwatch.app.js", m.start)
        assertEquals(listOf(ReleaseFile("modwatch.app.js", 3, "abc")), m.files)
        assertEquals(emptyList<EditorFile>(), m.editor)          // le versioni senza editor si leggono ancora
        val e = parseManifest("""{"app":"mauro-modwatch","version":"1.4.0","start":"a","files":[],
            "editor":[{"name":"index.html","asset":"editor-index.html","size":5,"sha256":"x"}]}""")!!
        assertEquals(listOf(EditorFile("index.html", "editor-index.html", 5, "x")), e.editor)
        assertNull(parseManifest("{rotto"))
        assertNull(parseManifest("""{"app":"altro","version":"1","start":"x","files":[]}"""))
    }

    @Test
    fun writeCommandsRebuildTheFileExactly() {
        val data = ByteArray(2000) { (it * 7).toByte() }      // tutti i byte, anche virgolette, barre e DLE
        val cmds = writeCommands("modwatch.app.js", data)
        assertEquals(3, cmds.size)                            // pezzi da 768 byte
        assertTrue(cmds[0].startsWith("require(\"Storage\").write(\"modwatch.app.js\",\""))
        assertTrue(cmds[0].endsWith(",0,2000)"))
        assertTrue(cmds[1].endsWith(",768)"))
        // Ricostruito come farebbe l'orologio, deve dare gli stessi byte
        val rebuilt = cmds.map { unescape(it.substringAfter(",\"").substringBeforeLast("\",")) }.reduce { a, b -> a + b }
        assertEquals(data.toList(), rebuilt.toList())
        assertTrue(cmds.none { it.contains('\u0010') || it.contains('\n') })
    }

    @Test
    fun anEmptyFileIsStillWritten() = assertEquals(listOf("require(\"Storage\").write(\"x\",\"\",0,0)"), writeCommands("x", ByteArray(0)))

    @Test
    fun crcLikeTheWatch() {
        val c = CRC32().apply { update("ciao".toByteArray()) }.value
        assertEquals(c, crc32("ciao".toByteArray()))
        assertEquals("(d=>d===undefined?-1:E.CRC32(d))(require(\"Storage\").read(\"a.js\"))", crcQuery("a.js"))
    }

    @Test
    fun aQuestionAndItsAnswer() {
        assertEquals("Bluetooth.println(JSON.stringify({t:\"mwr\",id:7,v:(1+1)}))", query(7, "1+1"))
        assertEquals(WatchMessage.Reply(7, "2"), parseLine("{\"t\":\"mwr\",\"id\":7,\"v\":2}"))
        assertEquals(WatchMessage.Reply(8, "-1"), parseLine("{\"t\":\"mwr\",\"id\":8,\"v\":-1}"))
        assertEquals(WatchMessage.Reply(9, null), parseLine("{\"t\":\"mwr\",\"id\":9}"))
    }

    // Come l'interprete dell'orologio legge le sequenze \xNN e i caratteri normali
    private fun unescape(s: String): ByteArray {
        val out = ArrayList<Byte>(); var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && s[i + 1] == 'x') { out += s.substring(i + 2, i + 4).toInt(16).toByte(); i += 4 }
            else { out += s[i].code.toByte(); i++ }
        }
        return out.toByteArray()
    }

    @Test
    fun base64CommandsAndFilePacks() {
        val data = ByteArray(1000) { (it * 7).toByte() }
        val c = writeCommandsBase64("mwfont.16", data)
        assertEquals(2, c.size)
        assertTrue(c[0].startsWith("require(\"Storage\").write(\"mwfont.16\",atob(\""))
        assertTrue(c[0].endsWith("\"),0,1000)"))
        assertTrue(c[1].endsWith("\"),768)"))
        val b64 = c[1].substringAfter("atob(\"").substringBefore("\")")
        assertTrue(java.util.Base64.getDecoder().decode(b64).contentEquals(data.copyOfRange(768, 1000)))

        fun rec(n: String, d: ByteArray) = byteArrayOf(n.length.toByte()) + n.toByteArray() +
            byteArrayOf(d.size.toByte(), (d.size shr 8).toByte(), 0, 0) + d
        val files = unpackFiles(rec("mwfont.json", "{}".toByteArray()) + rec("mwfont.12w", ByteArray(300) { 5 }))
        assertEquals(listOf("mwfont.json", "mwfont.12w"), files.keys.toList())
        assertEquals(300, files["mwfont.12w"]!!.size)
        assertEquals("{}", String(files["mwfont.json"]!!))
    }

    @Test
    fun manifestWithFonts() {
        val r = parseManifest("""{"app":"mauro-modwatch","version":"1.5.0","start":"a","files":[],
            "fonts":[{"id":"tondo","name":"Arrotondato","asset":"font-tondo.bin","size":10,"sha256":"ab"}]}""")!!
        assertEquals("Arrotondato", r.fonts.single().name)
        assertEquals(0, parseManifest("""{"app":"mauro-modwatch","version":"1.4.0","start":"a","files":[]}""")!!.fonts.size)
    }

    @Test
    fun manifestWithPathsIsRejected() {
        assertNull(parseManifest("""{"app":"mauro-modwatch","version":"../x","start":"a","files":[]}"""))
        assertNull(parseManifest("""{"app":"mauro-modwatch","version":"1.0.0","start":"a","files":[{"name":"../../a","size":1,"sha256":"x"}]}"""))
        assertNull(parseManifest("""{"app":"mauro-modwatch","version":"1.0.0","start":"a","files":[],
            "editor":[{"name":"a/b.js","asset":"editor-b.js","size":1,"sha256":"x"}]}"""))
    }

    @Test
    fun filesAreWrittenAsideAndSwappedTogether() {
        assertEquals("modwatch.app.js.new", tempFile("modwatch.app.js"))
        val js = swapQuery(linkedMapOf("modwatch.icons" to 5L, "modwatch.app.js" to 4294967295L))
        assertTrue(js, js.contains("""[["modwatch.icons",5],["modwatch.app.js",4294967295]]"""))
        assertTrue(js, js.contains("\".new\""))
    }

    @Test
    fun anInstallWaitsForTheFastLinkOnlyWhenModWatchKeepsItSlow() {
        assertEquals(false, isFastLink("160"))
        assertEquals(true, isFastLink("7"))
        assertEquals(true, isFastLink("0"))
        assertEquals(true, isFastLink(null))
    }
}
