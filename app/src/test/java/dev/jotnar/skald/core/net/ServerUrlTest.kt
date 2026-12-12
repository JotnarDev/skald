package dev.jotnar.skald.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerUrlTest {
    @Test fun addsSchemeAndTrimsSlash() {
        assertEquals("http://192.168.1.10:4533/", ServerUrl.normalize(" 192.168.1.10:4533/ ").toString())
        assertEquals("https://music.example.com/navidrome", ServerUrl.normalize("https://music.example.com/navidrome/").toString())
    }

    @Test fun rejectsGarbageAndOtherSchemes() {
        assertNull(ServerUrl.normalize(""))
        assertNull(ServerUrl.normalize("ftp://host"))
        assertNull(ServerUrl.normalize("http://"))
    }

    @Test fun privateHostsNeedNoWarning() {
        listOf("192.168.1.10", "10.0.0.5", "172.20.1.1", "100.100.1.2", "nas", "server.local", "box.tail1234.ts.net", "localhost")
            .forEach { assertFalse(it, ServerUrl.needsCleartextWarning(ServerUrl.normalize("http://$it:4533")!!)) }
    }

    @Test fun publicHttpNeedsWarningButHttpsDoesNot() {
        assertTrue(ServerUrl.needsCleartextWarning(ServerUrl.normalize("http://music.example.com")!!))
        assertTrue(ServerUrl.needsCleartextWarning(ServerUrl.normalize("http://8.8.8.8:4533")!!))
        assertTrue(ServerUrl.needsCleartextWarning(ServerUrl.normalize("http://172.32.0.1")!!))
        assertFalse(ServerUrl.needsCleartextWarning(ServerUrl.normalize("https://music.example.com")!!))
    }
}
