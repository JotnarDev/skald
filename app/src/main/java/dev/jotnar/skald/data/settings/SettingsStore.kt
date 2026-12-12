package dev.jotnar.skald.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "settings")

/** Qué fuentes eligió el usuario en la bienvenida (se pueden cambiar en Ajustes). */
data class Sources(val server: Boolean = true, val local: Boolean = false, val audiobookshelf: Boolean = true) {
    val any get() = server || local || audiobookshelf
}

class SettingsStore(private val context: Context) {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val server = booleanPreferencesKey("source_server")
        val local = booleanPreferencesKey("source_local")
        val abs = booleanPreferencesKey("source_abs")
    }

    val onboarded: Flow<Boolean> = context.settingsStore.data.map { it[K.onboarded] ?: false }

    val sources: Flow<Sources> = context.settingsStore.data.map {
        Sources(it[K.server] ?: true, it[K.local] ?: false, it[K.abs] ?: true)
    }

    suspend fun completeOnboarding(sources: Sources) {
        context.settingsStore.edit {
            it[K.server] = sources.server
            it[K.local] = sources.local
            it[K.abs] = sources.audiobookshelf
            it[K.onboarded] = true
        }
    }

    suspend fun setSources(sources: Sources) {
        context.settingsStore.edit {
            it[K.server] = sources.server
            it[K.local] = sources.local
            it[K.abs] = sources.audiobookshelf
        }
    }

    /** Solo para pruebas: vuelve a mostrar la bienvenida. */
    suspend fun resetOnboarding() {
        context.settingsStore.edit { it[K.onboarded] = false }
    }
}
