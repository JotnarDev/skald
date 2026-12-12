package dev.jotnar.skald.core.secure

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cifrado autenticado AES-256-GCM de cadenas cortas (contraseñas, tokens).
 * Formato: base64( versión(1) | iv(12) | texto cifrado + etiqueta(16) ).
 * Sin dependencias de Android, así se puede probar en la JVM.
 */
object SecretBox {
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val VERSION: Byte = 1
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun seal(key: SecretKey, plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key) // el proveedor genera un IV aleatorio
        val iv = cipher.iv
        require(iv.size == IV_BYTES) { "IV inesperado" }
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(byteArrayOf(VERSION) + iv + ct)
    }

    /** Devuelve null si el blob está dañado, es de otra versión o se cifró con otra clave. */
    fun open(key: SecretKey, blob: String): String? = runCatching {
        val bytes = Base64.getDecoder().decode(blob)
        require(bytes.size > 1 + IV_BYTES && bytes[0] == VERSION)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 1, IV_BYTES))
        String(cipher.doFinal(bytes, 1 + IV_BYTES, bytes.size - 1 - IV_BYTES), Charsets.UTF_8)
    }.getOrNull()
}
