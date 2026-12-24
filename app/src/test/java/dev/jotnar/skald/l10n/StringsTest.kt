package dev.jotnar.skald.l10n

import org.junit.Assert.assertEquals
import org.junit.Test

class StringsTest {
    private val en = TestTexts("values")
    private val es = TestTexts("values-es")
    private fun placeholders(s: String) = Regex("""%(\d\$)?[sd]""").findAll(s).map { it.value }.sorted().toList()

    @Test fun `spanish has every text with the same placeholders`() {
        // app_name no se traduce.
        assertEquals(en.strings.keys - "app_name", es.strings.keys)
        for ((k, v) in es.strings) assertEquals(k, placeholders(en.strings.getValue(k)), placeholders(v))
    }

    @Test fun `spanish has every plural`() {
        assertEquals(en.plurals.keys, es.plurals.keys)
        for ((k, v) in es.plurals) assertEquals(k, setOf("one", "many", "other"), v.keys)
    }
}
