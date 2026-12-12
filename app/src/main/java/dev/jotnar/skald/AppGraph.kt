package dev.jotnar.skald

import android.content.Context
import dev.jotnar.skald.core.secure.CredentialStore
import dev.jotnar.skald.data.settings.SettingsStore

/** Dependencias de la app, creadas una sola vez. Se irán añadiendo fuentes, repositorios y reproductor. */
class AppGraph(context: Context) {
    private val app = context.applicationContext
    val credentials = CredentialStore(app)
    val settings = SettingsStore(app)
}
