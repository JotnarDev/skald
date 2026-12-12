package dev.jotnar.skald

import android.content.Context
import dev.jotnar.skald.core.net.AbsMediaAuth
import dev.jotnar.skald.core.net.SubsonicMediaAuth
import dev.jotnar.skald.data.books.BookRepository
import dev.jotnar.skald.core.secure.CredentialStore
import dev.jotnar.skald.data.abs.AbsClient
import dev.jotnar.skald.data.music.LocalMusicSource
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.data.settings.SettingsStore
import dev.jotnar.skald.data.sources.AccountService
import dev.jotnar.skald.data.sources.AccountStore
import dev.jotnar.skald.data.subsonic.SubsonicClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Dependencias de la app, creadas una sola vez. */
class AppGraph(context: Context) {
    private val app = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    val credentials = CredentialStore(app)
    val settings = SettingsStore(app)
    val accounts = AccountStore(app, json, credentials)
    val subsonic = SubsonicClient(http, json)
    val abs = AbsClient(http, json)
    val accountService = AccountService(accounts, subsonic, abs)
    val music = MusicRepository(accounts, subsonic, json, LocalMusicSource(app), scope)

    val books = BookRepository(accounts, abs, http, json, { settings.deviceId() }, scope)

    /** Cliente para portadas y audio: firma las peticiones a los servidores conectados (y solo a ellos). */
    val mediaHttp: OkHttpClient = run {
        val absAuth = AbsMediaAuth { books.auth.value }
        http.newBuilder()
            .addInterceptor(SubsonicMediaAuth { music.server.value })
            .addInterceptor(absAuth)
            .authenticator(absAuth)
            .build()
    }
}
