package dev.jotnar.skald.data.sources

import dev.jotnar.skald.core.net.ConnectError
import dev.jotnar.skald.core.net.ServerUrl
import dev.jotnar.skald.data.abs.AbsClient
import dev.jotnar.skald.data.subsonic.SubsonicAuth
import dev.jotnar.skald.data.subsonic.SubsonicClient
import dev.jotnar.skald.data.subsonic.SubsonicConnector
import kotlinx.coroutines.flow.first
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Estado de una cuenta guardada, para Ajustes. */
sealed interface AccountHealth {
    data object Checking : AccountHealth
    data object Online : AccountHealth
    data class Problem(val message: String) : AccountHealth
}

/** Conecta, comprueba y desconecta cuentas. La UI nunca toca secretos directamente. */
class AccountService(
    private val store: AccountStore,
    private val subsonic: SubsonicClient,
    private val abs: AbsClient,
    /** Borra lo guardado de esa cuenta (copia sin conexión, historial). "music" o "abs". */
    private val onSignedOut: suspend (String) -> Unit = {},
) {
    suspend fun connectMusicServer(url: String, username: String, secret: String, useApiKey: Boolean): MusicServerAccount {
        val base = ServerUrl.normalize(url) ?: throw ConnectError.InvalidUrl()
        val c = SubsonicConnector(subsonic).connect(base, username.trim(), secret, useApiKey)
        val account = MusicServerAccount(
            id = AccountStore.MUSIC_ID,
            url = base.toString(),
            username = if (useApiKey) "" else username.trim(),
            useApiKey = useApiKey,
            legacyAuth = c.legacyAuth,
            serverType = c.info.type,
            serverVersion = c.info.version,
            extensions = c.info.extensions,
        )
        store.saveMusicServer(account, secret)
        return account
    }

    suspend fun connectAudiobookshelf(url: String, username: String, password: String): AbsAccount {
        val base = ServerUrl.normalize(url) ?: throw ConnectError.InvalidUrl()
        val info = abs.status(base)
        if ("local" !in info.authMethods) throw ConnectError.Server("this server only allows single sign-on, which Skald doesn't support yet")
        // Si ya había una cuenta, se cierra su sesión para no dejar refresh tokens vivos.
        store.audiobookshelf.first()?.let { old ->
            abs.logout(old.url.toHttpUrl(), store.tokenStore(old.id).load()?.refresh)
        }
        val tokens = abs.login(base, username.trim(), password)
        val account = AbsAccount(AccountStore.ABS_ID, base.toString(), tokens.username.ifEmpty { username.trim() }, tokens.userId, info.version)
        store.saveAudiobookshelf(account, tokens)
        return account
    }

    suspend fun checkMusicServer(account: MusicServerAccount): AccountHealth = runCatching {
        val secret = store.musicSecret(account) ?: return AccountHealth.Problem("Sign in again")
        val auth = if (account.useApiKey) SubsonicAuth.ApiKey(secret)
        else SubsonicAuth.Password(account.username, secret, account.legacyAuth)
        subsonic.ping(account.url.toHttpUrl(), auth, "formPost" in account.extensions)
        AccountHealth.Online
    }.getOrElse { AccountHealth.Problem(it.message ?: "Unknown error") }

    suspend fun checkAudiobookshelf(account: AbsAccount): AccountHealth = runCatching {
        val base = account.url.toHttpUrl()
        abs.status(base)
        val tokens = store.tokenStore(account.id)
        val current = tokens.load() ?: return AccountHealth.Problem("Sign in again")
        // Renovar demuestra que la sesión sigue viva sin depender de la caducidad del access token.
        current.refresh?.let { r -> abs.refresh(base, r)?.let { tokens.save(it) } ?: return AccountHealth.Problem("Session expired. Sign in again") }
        AccountHealth.Online
    }.getOrElse { AccountHealth.Problem(it.message ?: "Unknown error") }

    suspend fun signOutMusicServer() { store.removeMusicServer(); onSignedOut("music") }

    suspend fun signOutAudiobookshelf() {
        store.audiobookshelf.first()?.let { abs.logout(it.url.toHttpUrl(), store.tokenStore(it.id).load()?.refresh) }
        store.removeAudiobookshelf()
        onSignedOut("abs")
    }
}
