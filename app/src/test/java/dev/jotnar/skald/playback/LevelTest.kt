package dev.jotnar.skald.playback

import dev.jotnar.skald.data.music.Gain
import dev.jotnar.skald.data.settings.Levelling
import org.junit.Assert.assertEquals
import org.junit.Test

class LevelTest {
    private val g = Gain(track = -3.7f, album = -3.0f, trackPeak = 0.99f, albumPeak = 1.02f)

    @Test fun picksTrackOrAlbumGain() {
        assertEquals(0f, levelDb(g, Levelling.Off, true, -6), 0.001f)
        assertEquals(-3.7f, levelDb(g, Levelling.Track, true, -6), 0.001f)
        assertEquals(-3.0f, levelDb(g, Levelling.Album, false, -6), 0.01f)
        assertEquals(-3.0f, levelDb(g, Levelling.Auto, true, -6), 0.01f)
        assertEquals(-3.7f, levelDb(g, Levelling.Auto, false, -6), 0.001f)
    }

    @Test fun withoutInfoUsesTheSetting() {
        assertEquals(-6f, levelDb(null, Levelling.Auto, false, -6), 0.001f)
        assertEquals(-9f, levelDb(Gain(), Levelling.Track, false, -9), 0.001f)
        // Solo la del álbum: se usa aunque se pida la de la canción.
        assertEquals(-2f, levelDb(Gain(album = -2f), Levelling.Track, false, -6), 0.001f)
    }

    @Test fun neverPushesPastThePeak() {
        // +6 dB con pico 0.8 (−1.94 dBFS): como mucho +1.94 dB.
        assertEquals(1.938f, levelDb(Gain(track = 6f, trackPeak = 0.8f), Levelling.Track, false, -6), 0.01f)
    }
}
