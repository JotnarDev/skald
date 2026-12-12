package dev.jotnar.skald.data.subsonic

import java.security.MessageDigest
import java.security.SecureRandom

/** Formas de identificarse ante un servidor Subsonic/OpenSubsonic. */
sealed interface SubsonicAuth {
    /** Usuario + contraseña. Normalmente se envía un token md5(contraseña + salt); [legacy] usa "enc:" (servidores LDAP). */
    data class Password(val username: String, val password: String, val legacy: Boolean = false) : SubsonicAuth
    /** Extensión OpenSubsonic apiKeyAuthentication: solo la clave, sin usuario. */
    data class ApiKey(val key: String) : SubsonicAuth

    companion object {
        private val random = SecureRandom()

        fun newSalt(): String = ByteArray(8).also(random::nextBytes).toHex()

        /** Parámetros de autenticación para una petición. Un salt nuevo por petición. */
        fun params(auth: SubsonicAuth, salt: String = newSalt()): List<Pair<String, String>> = when (auth) {
            is ApiKey -> listOf("apiKey" to auth.key)
            is Password ->
                if (auth.legacy) listOf("u" to auth.username, "p" to "enc:" + auth.password.toByteArray(Charsets.UTF_8).toHex())
                else listOf("u" to auth.username, "t" to md5Hex(auth.password + salt), "s" to salt)
        }

        fun md5Hex(s: String): String = MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8)).toHex()

        private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
    }
}
