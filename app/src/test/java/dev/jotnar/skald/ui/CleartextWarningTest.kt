package dev.jotnar.skald.ui

import dev.jotnar.skald.data.sources.AddressMode
import dev.jotnar.skald.core.net.Route
import dev.jotnar.skald.core.net.Which
import dev.jotnar.skald.ui.main.cleartextWarning
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CleartextWarningTest {
    private fun route(home: String, away: String? = null, using: Which = Which.Home) =
        Route(home.toHttpUrl(), away?.toHttpUrl(), AddressMode.Auto, using)

    @Test fun onlyHttpOutsideHome() {
        assertNull(cleartextWarning(route("http://192.168.1.10:4533"), false))
        assertNull(cleartextWarning(route("https://music.example.com"), true))
        assertNotNull(cleartextWarning(route("http://music.example.com"), false))
        assertNotNull(cleartextWarning(route("http://nas.local", "http://music.example.com", Which.Away), false))
    }

    @Test fun oldSignInWarnsEvenAtHome() {
        assertNotNull(cleartextWarning(route("http://192.168.1.10:4533"), true))
    }
}
