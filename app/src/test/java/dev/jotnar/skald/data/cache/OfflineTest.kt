package dev.jotnar.skald.data.cache

import dev.jotnar.skald.data.books.PendingPosition
import dev.jotnar.skald.data.books.PendingProgress
import dev.jotnar.skald.data.history.LastMusic
import dev.jotnar.skald.data.history.ListeningHistory
import dev.jotnar.skald.data.music.Album
import dev.jotnar.skald.data.music.Track
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class OfflineTest {
    @get:Rule val tmp = TemporaryFolder()
    private val json = Json { ignoreUnknownKeys = true }
    private val albums = ListSerializer(Album.serializer())
    private val sample = listOf(Album("srv:1", "Paper Moons", "Lumen Drive", null, 2020, null, 10, 2400))

    @Test fun freshDataIsSavedAndServedWhenServerFails() = runTest {
        val cache = DiskCache(tmp.newFolder("c"), json)
        assertEquals(sample, cache.fetch("music", "albums", albums) { sample })
        assertTrue(cache.offline.value.isEmpty())
        val again = cache.fetch("music", "albums", albums) { throw IOException("unreachable") }
        assertEquals(sample, again)
        assertEquals(setOf("music"), cache.offline.value)
        // Vuelve la conexión: deja de estar sin conexión
        cache.fetch("music", "albums", albums) { sample }
        assertTrue(cache.offline.value.isEmpty())
    }

    @Test fun withoutSavedCopyTheErrorIsThrown() = runTest {
        val cache = DiskCache(tmp.newFolder("c"), json)
        val r = runCatching { cache.fetch("books", "nothing", albums) { throw IOException("down") } }
        assertTrue(r.exceptionOrNull() is IOException)
        assertFalse("books" in cache.offline.value)
    }

    @Test fun clearRemovesEverything() = runTest {
        val cache = DiskCache(tmp.newFolder("c"), json)
        cache.fetch("music", "albums", albums) { sample }
        cache.clear()
        assertNull(cache.get("albums", albums))
    }

    @Test fun pendingKeepsLatestPerItem() = runTest {
        val p = PendingProgress(tmp.root.resolve("p.json"), json)
        p.put(PendingPosition("b1", null, 10.0, 100.0, 1))
        p.put(PendingPosition("b1", null, 20.0, 100.0, 2))
        p.put(PendingPosition("p1", "e1", 5.0, 50.0, 3))
        val all = p.all()
        assertEquals(2, all.size)
        assertEquals(20.0, all.first { it.itemId == "b1" }.currentSec, 0.0)
        p.remove(all.first { it.itemId == "b1" })
        assertEquals(listOf("e1"), p.all().map { it.episodeId })
    }

    @Test fun historySurvivesRestart() = runTest {
        val f = tmp.root.resolve("last.json")
        val t = Track("srv:9", "Song", "Artist", null, "Album", "srv:a", 200_000, 1, 1, null, "http://x/rest/stream?id=9")
        ListeningHistory(f, json).save(LastMusic(listOf(t), 0, 42_000, 7))
        val loaded = ListeningHistory(f, json).load()
        assertEquals(42_000L, loaded?.positionMs)
        assertEquals("Song", loaded?.current?.title)
    }
}
