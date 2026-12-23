package dev.jotnar.skald.data.music

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.secure.CredentialStore

/** El token de Music Tags, cifrado con las demás credenciales (no entra en las copias de seguridad). */
class EddaToken(private val store: CredentialStore) {
    @Volatile private var loaded: String? = null

    /** "" = no hay. */
    suspend fun get(): String = loaded ?: suspendRunCatching { store.get(KEY) }.getOrNull().orEmpty().also { loaded = it }

    suspend fun set(value: String) {
        val v = value.trim()
        if (v.isEmpty()) store.remove(KEY) else store.put(KEY, v)
        loaded = v
    }

    companion object {
        private const val KEY = "edda:token"

        /** Lo que cabe en una cabecera HTTP (vacío vale: quita el token). */
        fun valid(text: String) = text.trim().all { it in '!'..'~' }
    }
}
