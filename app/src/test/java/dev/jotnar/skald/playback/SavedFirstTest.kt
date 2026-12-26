package dev.jotnar.skald.playback

import dev.jotnar.skald.data.cache.savedOnly
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedFirstTest {
    private var server = listOf("new")
    private var saved = listOf("old")
    private var requests = 0
    private val notices = mutableListOf<String>()

    /** Como la caché de verdad: con SavedOnly da la copia; si no, pide (tarda) y la renueva. */
    private suspend fun load(): List<String> = if (savedOnly()) saved.ifEmpty { error("nada guardado") } else {
        requests++
        delay(30_000)
        server.also { saved = it }
    }

    @Test fun `answers with the saved copy and announces the new one once`() = runTest {
        val folder = SavedFirst<String>(this, { a, b -> a == b }, { key, _ -> notices += key }, now = { testScheduler.currentTime })
        assertEquals(listOf("old"), folder.get("books", ::load))
        assertEquals(0L, testScheduler.currentTime) // sin esperar al servidor
        advanceUntilIdle()
        assertEquals(listOf("books"), notices)
        // Lo que hace el coche al recibir el aviso: no encadena otra petición.
        assertEquals(listOf("new"), folder.get("books", ::load))
        advanceUntilIdle()
        assertEquals(1, requests)
        assertEquals(listOf("books"), notices)
    }

    @Test fun `waits for the server when nothing is saved`() = runTest {
        saved = emptyList()
        val folder = SavedFirst<String>(this, { a, b -> a == b }, { key, _ -> notices += key }, now = { testScheduler.currentTime })
        assertEquals(listOf("new"), folder.get("books", ::load))
        assertEquals(emptyList<String>(), notices)
    }
}
