package dev.jotnar.skald.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.InputStream

class ArtworkCacheTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun onlyRegisteredIdsResolve() {
        val url = "http://nas:4533/rest/getCoverArt?id=1"
        val id = ArtworkCache.register(tmp.root, url)
        assertEquals(url, ArtworkCache.url(tmp.root, id))
        assertNull(ArtworkCache.url(tmp.root, "0".repeat(40)))
        assertNull(ArtworkCache.url(tmp.root, "../artwork-ids/$id"))
    }

    @Test fun aFailedDownloadLeavesNothing() {
        val file = ArtworkCache.file(tmp.root, "a")
        val broken = object : InputStream() { override fun read(): Int = throw IOException("cut") }
        runCatching { ArtworkCache.store(file, broken) }
        assertTrue(file.parentFile!!.list()!!.isEmpty())
    }

    @Test fun oldestCoversGoFirst() {
        val old = ArtworkCache.file(tmp.root, "old").apply { writeBytes(ByteArray(60)); setLastModified(1_000) }
        val new = ArtworkCache.file(tmp.root, "new")
        ArtworkCache.store(new, ByteArray(60).inputStream(), maxBytes = 100)
        assertFalse(old.exists())
        assertTrue(new.exists())
    }
}
