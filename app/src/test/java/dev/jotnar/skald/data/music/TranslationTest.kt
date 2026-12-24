package dev.jotnar.skald.data.music

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationTest {
    init { dev.jotnar.skald.l10n.L10n.texts = dev.jotnar.skald.l10n.TestTexts() }

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

    private fun synced(vararg lines: Pair<Long, String>) = Lyrics(true, lines.map { LyricLine(it.first, it.second) })

    @Test fun pairsByStartAndSkipsUnmatched() {
        val t = json.decodeFromString(Translation.serializer(), """
            {"lang":"es","same":false,"synced":true,
             "lines":[{"start":12500,"text":"Primera"},{"start":20000,"text":"Estribillo"},{"start":40010,"text":"Estribillo"}],
             "text":"Primera\nEstribillo"}
        """.trimIndent())
        val l = synced(12500L to "First", 15000L to "No pair", 20000L to "Chorus", 40000L to "Chorus", 50000L to "")
        val p = t.pair(l)!!
        assertEquals(listOf("Primera", null, "Estribillo", "Estribillo", null), p.under)
        assertNull(p.block)
        assertEquals("Spanish", t.language)
    }

    @Test fun sameLanguageShowsNothing() {
        val t = Translation(lang = "es", same = true, synced = true, lines = listOf(Translation.Line(0, "Hola")))
        assertFalse(t.usable)
        assertNull(t.pair(synced(0L to "Hola")))
    }

    @Test fun unsyncedInterleavesWhenCountsMatchElseBlock() {
        val orig = Lyrics(false, listOf(LyricLine(null, "One"), LyricLine(null, ""), LyricLine(null, "Two")))
        val match = Translation(lang = "es", text = "Uno\n\nDos").pair(orig)!!
        assertEquals(listOf("Uno", null, "Dos"), match.under)
        val other = Translation(lang = "es", text = "Uno, dos y tres").pair(orig)!!
        assertNull(other.under)
        assertTrue(other.block!!.startsWith("Uno"))
    }
}
