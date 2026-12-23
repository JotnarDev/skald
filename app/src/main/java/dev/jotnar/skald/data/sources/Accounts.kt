package dev.jotnar.skald.data.sources

import dev.jotnar.skald.core.suspendRunCatching
import java.util.concurrent.ConcurrentHashMap
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.jotnar.skald.core.secure.CredentialStore
import dev.jotnar.skald.data.abs.AbsTokenStore
import dev.jotnar.skald.data.abs.AbsTokens
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.accountsStore by preferencesDataStore(name = "accounts")

/** Cuenta de un servidor Subsonic. Sin secretos: la contraseña o la API key van en [CredentialStore]. */
@Serializable
data class MusicServerAccount(
    val id: String,
    val url: String,
    val username: String,
    val useApiKey: Boolean,
    val legacyAuth: Boolean,
    val serverType: String,
    val serverVersion: String,
    val extensions: Set<String>,
    /** Segunda dirección (p. ej. Tailscale) para cuando [url], la de casa, no responde. */
    val awayUrl: String? = null,
    val addressMode: AddressMode = AddressMode.Auto,
)

/** Cuenta de Audiobookshelf. Los tokens van en [CredentialStore]. */
@Serializable
data class AbsAccount(
    val id: String,
    val url: String,
    val username: String,
    val userId: String,
    val serverVersion: String,
    /** Segunda dirección (p. ej. Tailscale) para cuando [url], la de casa, no responde. */
    val awayUrl: String? = null,
    val addressMode: AddressMode = AddressMode.Auto,
)

/** Qué dirección usar: la que responda (prefiriendo la de casa) o una fija. */
@Serializable
enum class AddressMode { Auto, Home, Away }

/** Cuentas conectadas. Por ahora una de cada tipo; el modelo admite más (ids distintos) para el futuro. */
class AccountStore(private val context: Context, private val json: Json, private val credentials: CredentialStore) {
    private val musicKey = stringPreferencesKey("music_server")
    private val absKey = stringPreferencesKey("audiobookshelf")

    val musicServer: Flow<MusicServerAccount?> = context.accountsStore.data.map { p ->
        p[musicKey]?.let { suspendRunCatching { json.decodeFromString<MusicServerAccount>(it) }.getOrNull() }
    }
    val audiobookshelf: Flow<AbsAccount?> = context.accountsStore.data.map { p ->
        p[absKey]?.let { suspendRunCatching { json.decodeFromString<AbsAccount>(it) }.getOrNull() }
    }

    /**
     * La cuenta sin la dirección de fuera ni el modo: lo que necesitan los repositorios. Cambiar de
     * dirección lo resuelve [dev.jotnar.skald.core.net.ServerRoutes] sin recrear bibliotecas ni sesiones.
     */
    val musicServerCore: Flow<MusicServerAccount?> = musicServer.map { it?.copy(awayUrl = null, addressMode = AddressMode.Auto) }.distinctUntilChanged()
    val audiobookshelfCore: Flow<AbsAccount?> = audiobookshelf.map { it?.copy(awayUrl = null, addressMode = AddressMode.Auto) }.distinctUntilChanged()

    suspend fun saveMusicServer(account: MusicServerAccount, secret: String) {
        credentials.put(CredentialStore.secret(account.id, SECRET), secret)
        context.accountsStore.edit { it[musicKey] = json.encodeToString(MusicServerAccount.serializer(), account) }
    }

    suspend fun musicSecret(account: MusicServerAccount): String? =
        credentials.get(CredentialStore.secret(account.id, SECRET))

    /** Cambia datos de la cuenta que no son secretos (direcciones, modo). */
    suspend fun updateMusicServer(f: (MusicServerAccount) -> MusicServerAccount) {
        val a = musicServer.first() ?: return
        context.accountsStore.edit { it[musicKey] = json.encodeToString(MusicServerAccount.serializer(), f(a)) }
    }

    suspend fun updateAudiobookshelf(f: (AbsAccount) -> AbsAccount) {
        val a = audiobookshelf.first() ?: return
        context.accountsStore.edit { it[absKey] = json.encodeToString(AbsAccount.serializer(), f(a)) }
    }

    suspend fun removeMusicServer() {
        musicServer.first()?.let { credentials.remove(CredentialStore.secret(it.id, SECRET)) }
        context.accountsStore.edit { it.remove(musicKey) }
    }

    suspend fun saveAudiobookshelf(account: AbsAccount, tokens: AbsTokens) {
        tokenStore(account.id).save(tokens)
        context.accountsStore.edit { it[absKey] = json.encodeToString(AbsAccount.serializer(), account) }
    }

    suspend fun removeAudiobookshelf() {
        audiobookshelf.first()?.let { credentials.remove(CredentialStore.secret(it.id, TOKENS)); tokens.remove(it.id) }
        context.accountsStore.edit { it.remove(absKey) }
    }

    /** Tokens ya descifrados: se piden en cada portada y cada trozo de audio, y descifrar con el Keystore es lento. */
    private val tokens = ConcurrentHashMap<String, AbsTokens>()

    fun tokenStore(accountId: String) = object : AbsTokenStore {
        override suspend fun load(): AbsTokens? = tokens[accountId]
            ?: credentials.get(CredentialStore.secret(accountId, TOKENS))
                ?.let { suspendRunCatching { json.decodeFromString<AbsTokens>(it) }.getOrNull() }
                // Si mientras se descifraba llegó un token nuevo, vale ese.
                ?.let { tokens.putIfAbsent(accountId, it) ?: it }

        override suspend fun save(tokens: AbsTokens) {
            credentials.put(CredentialStore.secret(accountId, TOKENS), json.encodeToString(AbsTokens.serializer(), tokens))
            this@AccountStore.tokens[accountId] = tokens
        }
    }

    companion object {
        const val MUSIC_ID = "srv-1"
        const val ABS_ID = "abs-1"
        private const val SECRET = "secret"
        private const val TOKENS = "tokens"
    }
}
