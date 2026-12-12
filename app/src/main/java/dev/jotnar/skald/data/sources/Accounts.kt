package dev.jotnar.skald.data.sources

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.jotnar.skald.core.secure.CredentialStore
import dev.jotnar.skald.data.abs.AbsTokenStore
import dev.jotnar.skald.data.abs.AbsTokens
import kotlinx.coroutines.flow.Flow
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
)

/** Cuenta de Audiobookshelf. Los tokens van en [CredentialStore]. */
@Serializable
data class AbsAccount(
    val id: String,
    val url: String,
    val username: String,
    val userId: String,
    val serverVersion: String,
)

/** Cuentas conectadas. Por ahora una de cada tipo; el modelo admite más (ids distintos) para el futuro. */
class AccountStore(private val context: Context, private val json: Json, private val credentials: CredentialStore) {
    private val musicKey = stringPreferencesKey("music_server")
    private val absKey = stringPreferencesKey("audiobookshelf")

    val musicServer: Flow<MusicServerAccount?> = context.accountsStore.data.map { p ->
        p[musicKey]?.let { runCatching { json.decodeFromString<MusicServerAccount>(it) }.getOrNull() }
    }
    val audiobookshelf: Flow<AbsAccount?> = context.accountsStore.data.map { p ->
        p[absKey]?.let { runCatching { json.decodeFromString<AbsAccount>(it) }.getOrNull() }
    }

    suspend fun saveMusicServer(account: MusicServerAccount, secret: String) {
        credentials.put(CredentialStore.secret(account.id, SECRET), secret)
        context.accountsStore.edit { it[musicKey] = json.encodeToString(MusicServerAccount.serializer(), account) }
    }

    suspend fun musicSecret(account: MusicServerAccount): String? =
        credentials.get(CredentialStore.secret(account.id, SECRET))

    suspend fun removeMusicServer() {
        musicServer.first()?.let { credentials.remove(CredentialStore.secret(it.id, SECRET)) }
        context.accountsStore.edit { it.remove(musicKey) }
    }

    suspend fun saveAudiobookshelf(account: AbsAccount, tokens: AbsTokens) {
        tokenStore(account.id).save(tokens)
        context.accountsStore.edit { it[absKey] = json.encodeToString(AbsAccount.serializer(), account) }
    }

    suspend fun removeAudiobookshelf() {
        audiobookshelf.first()?.let { credentials.remove(CredentialStore.secret(it.id, TOKENS)) }
        context.accountsStore.edit { it.remove(absKey) }
    }

    fun tokenStore(accountId: String) = object : AbsTokenStore {
        override suspend fun load(): AbsTokens? = credentials.get(CredentialStore.secret(accountId, TOKENS))
            ?.let { runCatching { json.decodeFromString<AbsTokens>(it) }.getOrNull() }
        override suspend fun save(tokens: AbsTokens) =
            credentials.put(CredentialStore.secret(accountId, TOKENS), json.encodeToString(AbsTokens.serializer(), tokens))
    }

    companion object {
        const val MUSIC_ID = "srv-1"
        const val ABS_ID = "abs-1"
        private const val SECRET = "secret"
        private const val TOKENS = "tokens"
    }
}
