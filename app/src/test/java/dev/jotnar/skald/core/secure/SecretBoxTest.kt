package dev.jotnar.skald.core.secure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64
import javax.crypto.KeyGenerator

class SecretBoxTest {
    private fun newKey() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test fun roundTrip() {
        val key = newKey()
        assertEquals("contraseña con ñ y emoji 🎧", SecretBox.open(key, SecretBox.seal(key, "contraseña con ñ y emoji 🎧")))
    }

    @Test fun sameTextGivesDifferentBlobs() {
        val key = newKey()
        assertNotEquals(SecretBox.seal(key, "x"), SecretBox.seal(key, "x"))
    }

    @Test fun wrongKeyFails() {
        assertNull(SecretBox.open(newKey(), SecretBox.seal(newKey(), "secreto")))
    }

    @Test fun tamperedBlobFails() {
        val key = newKey()
        val bytes = Base64.getDecoder().decode(SecretBox.seal(key, "secreto"))
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 1).toByte()
        assertNull(SecretBox.open(key, Base64.getEncoder().encodeToString(bytes)))
    }

    @Test fun garbageFails() {
        assertNull(SecretBox.open(newKey(), "no es base64 válido"))
    }
}
