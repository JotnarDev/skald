package dev.jotnar.skald.data.sources

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.net.ConnectError
import dev.jotnar.skald.core.net.ServerRoutes
import dev.jotnar.skald.core.net.ServerUrl
import okhttp3.HttpUrl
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
    private val routes: ServerRoutes,
    /** Borra lo guardado de esa cuenta (copia sin conexión, historial). "music" o "abs". */
    private val onSignedOut: suspend (String) -> Unit = {},
) {
    /**
     * Dirección con la que iniciar sesión: la de casa si responde; si no, la de fuera. Devuelve también
     * las dos normalizadas para guardarlas.
     */
    private suspend fun reachable(url: String, away: String?): Triple<HttpUrl, HttpUrl, HttpUrl?> {
        val home = ServerUrl.normalize(url) ?: throw ConnectError.InvalidUrl()
        val alt = away?.takeIf { it.isNotBlank() }?.let { ServerUrl.normalize(it) ?: throw ConnectError.InvalidUrl() }
        if (alt == null || routes.probe(home).ok || !routes.probe(alt).ok) return Triple(home, home, alt)
        return Triple(alt, home, alt)
    }

    suspend fun connectMusicServer(url: String, username: String, secret: String, useApiKey: Boolean, away: String? = null): MusicServerAccount {
        val (base, home, alt) = reachable(url, away)
        val c = SubsonicConnector(subsonic).connect(base, username.trim(), secret, useApiKey)
        val keep = store.musicServer.first()
        val account = MusicServerAccount(
            id = AccountStore.MUSIC_ID,
            url = home.toString(),
            awayUrl = alt?.toString(),
            addressMode = keep?.addressMode ?: AddressMode.Auto,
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

    suspend fun connectAudiobookshelf(url: String, username: String, password: String, away: String? = null): AbsAccount {
        val (base, home, alt) = reachable(url, away)
        val info = abs.status(base)
        if ("local" !in info.authMethods) throw ConnectError.Server(str(R.string.this_server_only_allows_single_sign))
        // Si ya había una cuenta, se cierra su sesión para no dejar refresh tokens vivos.
        store.audiobookshelf.first()?.let { old ->
            abs.logout(old.url.toHttpUrl(), store.tokenStore(old.id).load()?.refresh)
        }
        val tokens = abs.login(base, username.trim(), password)
        val mode = store.audiobookshelf.first()?.addressMode ?: AddressMode.Auto
        val account = AbsAccount(AccountStore.ABS_ID, home.toString(), tokens.username.ifEmpty { username.trim() }, tokens.userId, info.version, alt?.toString(), mode)
        store.saveAudiobookshelf(account, tokens)
        return account
    }

    suspend fun checkMusicServer(account: MusicServerAccount): AccountHealth = suspendRunCatching {
        val secret = store.musicSecret(account) ?: return AccountHealth.Problem(str(R.string.sign_in_again))
        val auth = if (account.useApiKey) SubsonicAuth.ApiKey(secret)
        else SubsonicAuth.Password(account.username, secret, account.legacyAuth)
        subsonic.ping(account.url.toHttpUrl(), auth, "formPost" in account.extensions)
        AccountHealth.Online
    }.getOrElse { AccountHealth.Problem(it.message ?: str(R.string.unknown_error)) }

    suspend fun checkAudiobookshelf(account: AbsAccount): AccountHealth = suspendRunCatching {
        abs.status(account.url.toHttpUrl())
        // Sin renovar el token aquí: Audiobookshelf limita las renovaciones y la app ya lo hace sola
        // cuando caduca (un 401 que no se arregla llega como "Sign in again").
        store.tokenStore(account.id).load() ?: return AccountHealth.Problem(str(R.string.sign_in_again))
        AccountHealth.Online
    }.getOrElse { AccountHealth.Problem(it.message ?: str(R.string.unknown_error)) }

    /**
     * Cambia solo las direcciones de una cuenta ya conectada (sin volver a iniciar sesión). La de casa
     * debe ser el mismo servidor: si cambia de servidor, hay que conectar de nuevo.
     */
    suspend fun saveAddresses(music: Boolean, url: String, away: String?) {
        val home = ServerUrl.normalize(url) ?: throw ConnectError.InvalidUrl()
        val alt = away?.takeIf { it.isNotBlank() }?.let { ServerUrl.normalize(it) ?: throw ConnectError.InvalidUrl() }
        if (!routes.probe(home).ok && (alt == null || !routes.probe(alt).ok)) throw ConnectError.Unreachable(java.io.IOException(str(R.string.no_address_answered)))
        if (music) store.updateMusicServer { it.copy(url = home.toString(), awayUrl = alt?.toString()) }
        else store.updateAudiobookshelf { it.copy(url = home.toString(), awayUrl = alt?.toString()) }
    }

    suspend fun setAddressMode(music: Boolean, mode: AddressMode) {
        if (music) store.updateMusicServer { it.copy(addressMode = mode) } else store.updateAudiobookshelf { it.copy(addressMode = mode) }
    }

    suspend fun signOutMusicServer() { store.removeMusicServer(); onSignedOut("music") }

    suspend fun signOutAudiobookshelf() {
        store.audiobookshelf.first()?.let { abs.logout(it.url.toHttpUrl(), store.tokenStore(it.id).load()?.refresh) }
        store.removeAudiobookshelf()
        onSignedOut("abs")
    }
}
