package dev.jotnar.skald.core.net

import dev.jotnar.skald.data.sources.MusicServerAccount
import dev.jotnar.skald.data.music.SubsonicMusicSource
import dev.jotnar.skald.data.subsonic.SubsonicAuth
import dev.jotnar.skald.data.subsonic.SubsonicClient
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las credenciales solo acompañan a portadas y audio, venga la URL de donde venga. */
class MediaAuthPathsTest {
    private fun abs(path: String) = AbsMediaAuth.isMediaRequest(Request.Builder().url("http://nas:13378$path").build())

    @Test fun absCoversAndAudio() {
        listOf(
            "/api/items/li_1/cover?width=600", "/api/items/li_1/file/11", "/api/items/li_1/file/11/download",
            "/audiobookshelf/api/items/li_1/file/11", "/public/session/s1/track/1", "/hls/s1/output.m3u8",
            "/s/item/li_1/part%201.mp3",
        ).forEach { assertTrue(it, abs(it)) }
    }

    @Test fun absRestOfTheApi() {
        listOf(
            "/api/users", "/api/me", "/api/items/li_1", "/api/items/li_1/file", "/api/items/li_1/cover/x",
            "/api/libraries/1/items", "/hls", "/api/items/li_1/cover/../../../users",
        ).forEach { assertFalse(it, abs(it)) }
    }

    @Test fun absOnlyReads() {
        val delete = Request.Builder().url("http://nas/api/items/li_1/file/11").delete().build()
        val post = Request.Builder().url("http://nas/api/items/li_1/cover").post("".toRequestBody()).build()
        assertFalse(AbsMediaAuth.isMediaRequest(delete))
        assertFalse(AbsMediaAuth.isMediaRequest(post))
    }

    private val source = SubsonicMusicSource(
        SubsonicClient(OkHttpClient(), Json), Json, MusicServerAccount("id", "http://nas:4533/music", "me", true, false, "navidrome", "1", emptySet()), SubsonicAuth.ApiKey("k"),
    )

    private fun signed(path: String) = source.authorize("http://nas:4533$path".toHttpUrl())

    @Test fun subsonicSignsMediaOnly() {
        listOf("/music/rest/stream?id=1", "/music/rest/stream.view?id=1", "/music/rest/download?id=1", "/music/rest/getCoverArt?id=1")
            .forEach { assertNotNull(it, signed(it)) }
        listOf(
            "/music/rest/deletePlaylist?id=1", "/music/rest/changePassword?username=a&password=b", "/music/rest/createUser.view",
            "/music/rest/stream/../deletePlaylist?id=1", "/music/api/stream", "/music/rest",
        ).forEach { assertNull(it, signed(it)) }
    }
}
