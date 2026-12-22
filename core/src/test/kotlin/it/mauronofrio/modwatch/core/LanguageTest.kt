package it.mauronofrio.modwatch.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanguageTest {
    // Com'è fatto web/lang.js di ModWatch (ridotto)
    private val js = """
// Lingue per l'orologio
const LANGS = [["it", "Italiano"], ["en", "English"], ["de", "Deutsch"]];
const DAYS = { en: "Sun Mon Tue Wed Thu Fri Sat", de: "So Mo Di Mi Do Fr Sa" };
const MONTHS = { en: "Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec",
  de: "Jan Feb Mär Apr Mai Jun Jul Aug Sep Okt Nov Dez" };
const TEXTS = `
Batteria scarica|Low battery|Akku schwach
Sì|Yes|Ja
Ok|Ok|Ok
`.trim().split("\n").map(l => l.split("|"));
"""

    @Test
    fun theLanguagesOfTheWatch() =
        assertEquals(listOf(Language("it", "Italiano"), Language("en", "English"), Language("de", "Deutsch")), LanguageTable(js).languages)

    @Test
    fun italianNeedsNoPack() = assertNull(LanguageTable(js).pack("it"))

    @Test
    fun aPackLikeTheEditorMakes() {
        val p = Json.parseToJsonElement(LanguageTable(js).pack("de")!!).jsonObject
        assertEquals("de", p["id"]!!.jsonPrimitive.content)
        assertEquals("Deutsch", p["name"]!!.jsonPrimitive.content)
        assertEquals("So", p["days"]!!.jsonArray[0].jsonPrimitive.content)
        assertEquals("Mär", p["months"]!!.jsonArray[2].jsonPrimitive.content)
        val s = p["s"]!!.jsonObject
        assertEquals("Akku schwach", s["Batteria scarica"]!!.jsonPrimitive.content)
        assertEquals("Ja", s["Sì"]!!.jsonPrimitive.content)
        assertNull("uguale all'italiano: non serve", s["Ok"])
    }

    @Test
    fun anUnknownLanguageHasNoPack() = assertNull(LanguageTable(js).pack("xx"))
}
