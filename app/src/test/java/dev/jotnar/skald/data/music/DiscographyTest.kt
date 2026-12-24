package dev.jotnar.skald.data.music

import dev.jotnar.skald.ui.rd.albumCommand
import dev.jotnar.skald.ui.rd.discographyLabel
import dev.jotnar.skald.ui.rd.prettyDate
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class DiscographyTest {
    init { dev.jotnar.skald.l10n.L10n.texts = dev.jotnar.skald.l10n.TestTexts() }

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
    private val src = DiscographySource(OkHttpClient(), json, File("unused")) { emptyList() }

    private val sample = """
        {"artist":"Band","artistMbid":"x","musicbrainzUrl":"https://musicbrainz.org/artist/x","complete":false,
         "summary":{"studio":{"have":1,"total":3},"ep":{"have":0,"total":1},"single":{"have":0,"total":0}},
         "groups":[
          {"id":"c","title":"Third","year":"2010","date":"2010-05-01","kind":"studio","type":"Album","secondary":[],"upcoming":false,"coverUrl":"https://coverartarchive.org/release-group/c/front-250","have":null},
          {"id":"a","title":"First","year":"1998","date":"1998","kind":"studio","type":"Album","secondary":[],"upcoming":false,"coverUrl":null,
           "have":{"title":"First","year":"1998","releaseMbid":"r","releaseGroupMbid":"a","folder":"Band/First","matchedBy":"id"}},
          {"id":"b","title":"EP","year":"2001","date":"2001-02","kind":"ep","type":"EP","secondary":[],"upcoming":false,"have":null},
          {"id":"l","title":"Live","year":"2003","date":"2003","kind":"live","type":"Album","secondary":["Live"],"upcoming":false,"have":null},
          {"id":"n","title":"Next","year":"2027","date":"2027-03-20","kind":"studio","type":"Album","secondary":[],"upcoming":true,"have":null}
         ],
         "unmatched":[{"path":"p","album":"q","date":"2000"}]}
    """.trimIndent()

    @Test fun parsesAndPicksMissing() {
        val d = src.parse(sample)
        assertEquals(listOf("b", "c"), d.missing.map { it.id })
        assertEquals(listOf("n"), d.upcoming.map { it.id })
        assertEquals(listOf("Studio" to Discography.Count(1, 3), "EPs" to Discography.Count(0, 1)), d.progress)
        assertEquals("Discography 1/3", discographyLabel(d))
        assertEquals("https://coverartarchive.org/release-group/c/front-500", d.missing[1].bigCoverUrl)
        assertEquals("Live album", d.groups[3].kindLabel)
    }

    @Test fun labels() {
        assertEquals("Complete discography", discographyLabel(Discography(summary = mapOf("studio" to Discography.Count(13, 13)))))
        assertNull(discographyLabel(Discography()))
        assertNull(discographyLabel(null))
        assertEquals("Mar 20, 2026", prettyDate("2026-03-20"))
        assertEquals("Feb 2001", prettyDate("2001-02"))
        assertEquals("1998", prettyDate("1998"))
    }

    @Test fun albumCommandText() {
        assertEquals("/album Grom Behemoth", albumCommand("Grom", "Behemoth"))
        assertEquals("/album Sorrow Throughout the Nine Worlds Amon Amarth", albumCommand(" Sorrow Throughout the Nine Worlds ", "Amon Amarth"))
    }
}
