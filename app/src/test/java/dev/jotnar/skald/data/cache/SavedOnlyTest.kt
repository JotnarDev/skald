package dev.jotnar.skald.data.cache

import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SavedOnlyTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun `gives what is saved without asking the server`() = runTest {
        val cache = DiskCache(folder.root, Json)
        cache.fetch("music", "k", String.serializer()) { "first" }
        val shown = withContext(SavedOnly) { cache.fetch("music", "k", String.serializer()) { error("no debe pedirlo") } }
        assertEquals("first", shown)
        assertEquals("second", cache.fetch("music", "k", String.serializer()) { "second" })
    }

    @Test fun `fails when there is nothing saved`() {
        val cache = DiskCache(folder.root, Json)
        assertThrows(NothingSaved::class.java) {
            kotlinx.coroutines.runBlocking { withContext(SavedOnly) { cache.fetch("music", "none", String.serializer()) { "x" } } }
        }
    }
}
