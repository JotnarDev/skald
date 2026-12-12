package dev.jotnar.skald.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "settings")

/**
 * Música del teléfono. [folder]: ruta relativa que se lee ("Music/"; vacío = todo el almacenamiento).
 * [tree]: permiso del selector de carpetas (hace falta para leer los .lrc/.txt, que no son audio).
 */
data class LocalOptions(
    val folder: String = "Music/",
    val tree: String? = null,
    val lyrics: Boolean = true,
    val mixed: Boolean = true,
    val skipShort: Boolean = true,
)

/** Qué bibliotecas de Audiobookshelf mostrar. */
data class AbsShow(val books: Boolean = true, val podcasts: Boolean = true)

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
        val deviceId = stringPreferencesKey("device_id")
        val speechSpeed = floatPreferencesKey("speech_speed")
        val wallpaperColors = booleanPreferencesKey("wallpaper_colors")
        val coverColors = booleanPreferencesKey("cover_colors")
        val wifiOnly = booleanPreferencesKey("download_wifi_only")
        val localFolder = stringPreferencesKey("local_folder")
        val localTree = stringPreferencesKey("local_tree")
        val localLyrics = booleanPreferencesKey("local_lyrics")
        val localMixed = booleanPreferencesKey("local_mixed")
        val localSkipShort = booleanPreferencesKey("local_skip_short")
        val absBooks = booleanPreferencesKey("abs_books")
        val absPodcasts = booleanPreferencesKey("abs_podcasts")
    }

    val localOptions: Flow<LocalOptions> = context.settingsStore.data.map {
        LocalOptions(it[K.localFolder] ?: "Music/", it[K.localTree], it[K.localLyrics] ?: true, it[K.localMixed] ?: true, it[K.localSkipShort] ?: true)
    }.distinctUntilChanged()

    suspend fun setLocalOptions(o: LocalOptions) {
        context.settingsStore.edit {
            it[K.localFolder] = o.folder
            if (o.tree != null) it[K.localTree] = o.tree else it.remove(K.localTree)
            it[K.localLyrics] = o.lyrics; it[K.localMixed] = o.mixed; it[K.localSkipShort] = o.skipShort
        }
    }

    val absShow: Flow<AbsShow> = context.settingsStore.data.map { AbsShow(it[K.absBooks] ?: true, it[K.absPodcasts] ?: true) }.distinctUntilChanged()

    suspend fun setAbsShow(show: AbsShow) {
        context.settingsStore.edit { it[K.absBooks] = show.books; it[K.absPodcasts] = show.podcasts }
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

    /** Identificador aleatorio de esta instalación, para que Audiobookshelf distinga el dispositivo. */
    suspend fun deviceId(): String {
        context.settingsStore.data.first()[K.deviceId]?.let { return it }
        val id = java.util.UUID.randomUUID().toString()
        context.settingsStore.edit { it[K.deviceId] = id }
        return id
    }

    /** Velocidad para audiolibros y podcasts (la música siempre va a 1×). */
    val speechSpeed: Flow<Float> = context.settingsStore.data.map { it[K.speechSpeed] ?: 1f }
    suspend fun setSpeechSpeed(speed: Float) { context.settingsStore.edit { it[K.speechSpeed] = speed } }

    /** Colores del fondo de pantalla (Material You) en vez de los de Skald. */
    val wallpaperColors: Flow<Boolean> = context.settingsStore.data.map { it[K.wallpaperColors] ?: false }
    suspend fun setWallpaperColors(on: Boolean) { context.settingsStore.edit { it[K.wallpaperColors] = on } }

    /** El reproductor toma los colores de la portada. */
    val coverColors: Flow<Boolean> = context.settingsStore.data.map { it[K.coverColors] ?: true }
    suspend fun setCoverColors(on: Boolean) { context.settingsStore.edit { it[K.coverColors] = on } }

    /** Descargar solo con Wi-Fi (por defecto sí). */
    val downloadWifiOnly: Flow<Boolean> = context.settingsStore.data.map { it[K.wifiOnly] ?: true }
    suspend fun setDownloadWifiOnly(on: Boolean) { context.settingsStore.edit { it[K.wifiOnly] = on } }

    /** Solo para pruebas: vuelve a mostrar la bienvenida. */
    suspend fun resetOnboarding() {
        context.settingsStore.edit { it[K.onboarded] = false }
    }
}
