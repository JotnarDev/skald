package dev.jotnar.skald

import android.content.Context
import dev.jotnar.skald.core.secure.CredentialStore
import dev.jotnar.skald.data.abs.AbsClient
import dev.jotnar.skald.data.settings.SettingsStore
import dev.jotnar.skald.data.sources.AccountService
import dev.jotnar.skald.data.sources.AccountStore
import dev.jotnar.skald.data.subsonic.SubsonicClient
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Dependencias de la app, creadas una sola vez. Se irán añadiendo fuentes, repositorios y reproductor. */
class AppGraph(context: Context) {
    private val app = context.applicationContext
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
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
}
