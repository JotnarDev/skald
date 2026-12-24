package dev.jotnar.skald.data.backup

import dev.jotnar.skald.data.eq.EqState
import dev.jotnar.skald.data.eq.Presets
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTest {
    init { dev.jotnar.skald.l10n.L10n.texts = dev.jotnar.skald.l10n.TestTexts() }

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

    @Test fun settingsKeepTheirTypes() {
        val values = mapOf("pure_black" to true, "crossfade_sec" to 6, "speech_speed" to 1.3f, "levelling" to "Track", "book_speed:abc" to 1.5f)
        val back = BackupFile.decodeSettings(BackupFile.encodeSettings(values))
        assertEquals(values, back)
    }

    @Test fun roundTripWithoutSecrets() {
        val file = BackupFile(
            exportedAt = 1, settings = BackupFile.encodeSettings(mapOf("cache_mb" to 2048)),
            music = ServerRef("http://192.168.1.10:4533", "http://100.64.0.1:4533", "mara"),
            eq = EqState(enabled = true, selected = Presets.BassBoost.id),
        )
        val text = json.encodeToString(BackupFile.serializer(), file)
        assertFalse(text.contains("password", ignoreCase = true) || text.contains("token", ignoreCase = true))
        val back = BackupFile.parse(json, text)!!
        assertEquals(file.music, back.music)
        assertEquals(true, back.eq?.enabled)
        assertEquals(2048, BackupFile.decodeSettings(back.settings)["cache_mb"])
    }

    @Test fun otherFilesAreRejected() {
        assertNull(BackupFile.parse(json, """{"hello":1}"""))
        assertNull(BackupFile.parse(json, "not json"))
    }
}
