package dev.jotnar.skald.data.settings

import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.Preferences
import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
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

/**
 * Ajustes de escucha de libros y podcasts. [skipBack]/[skipForward] en segundos (reproductor,
 * notificación, auriculares y coche). [silence]/[boost]: valor para libros sin ajuste propio.
 * [shake]: agitar para alargar el temporizador, [shakeMinutes] cuánto.
 */
data class Listening(
    val skipBack: Int = 10,
    val skipForward: Int = 30,
    val silence: Boolean = false,
    val boost: Boolean = false,
    val shake: Boolean = true,
    val shakeMinutes: Int = 5,
)

/** Cómo suena un libro o podcast: su velocidad ([ownSpeed] = propia, no la general) y el sonido. */
data class Sound(val speed: Float = 1f, val ownSpeed: Boolean = false, val silence: Boolean = false, val boost: Boolean = false)

/**
 * Datos y almacenamiento (lienzo "Settings · data & storage", aprobado). Calidad en kbps (0 = original)
 * con Wi-Fi y con datos móviles; "Get ahead": canciones siguientes y minutos de libro que se guardan
 * por adelantado (0 = no); tope de la caché en MB.
 */
data class DataPrefs(
    val wifiKbps: Int = 0,
    val mobileKbps: Int = 0,
    val aheadSongs: Int = 3,
    val aheadMinutes: Int = 30,
    val cacheMb: Int = 2048,
)

/** Nivelado de volumen: Auto usa el del álbum si suena un álbum en orden y el de la canción si no. */
enum class Levelling { Off, Track, Album, Auto }

/**
 * Música (lienzo "Settings · volume levelling, lyrics online, pure black", aprobado): nivelado,
 * cuánto bajar las canciones sin datos de nivelado (dB), letras de LRCLIB, fondo negro puro y que el
 * mix siga añadiendo canciones.
 */
data class MusicPrefs(
    val levelling: Levelling = Levelling.Auto,
    val noInfoDb: Int = -6,
    val lyricsOnline: Boolean = false,
    val pureBlack: Boolean = false,
    val mixKeepGoing: Boolean = true,
    /** Fase 5: segundos de fundido entre canciones (0 = sin crossfade) y no fundir álbumes en orden. */
    val crossfadeSec: Int = 0,
    val gaplessAlbums: Boolean = true,
)

/** Cómo se ve la biblioteca en Android Auto; [style] null = lo que mejor va en cada carpeta. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
enum class CarView(val style: Int?) {
    Auto(null),
    Grid(androidx.media3.session.MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM),
    List(androidx.media3.session.MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM),
}

/** Cómo se ve la portada en el reproductor: llenando el hueco (recorta) o entera, sea cuadrada o vertical. */
enum class PlayerCover { Fill, Whole }

/** Cómo se ven las series de libros: cuadrícula de pilas o un abanico ancho por serie. */
enum class SeriesView { Grid, Fan }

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
        val skipBack = intPreferencesKey("skip_back")
        val skipForward = intPreferencesKey("skip_forward")
        val silence = booleanPreferencesKey("skip_silence")
        val boost = booleanPreferencesKey("voice_boost")
        val shake = booleanPreferencesKey("shake_extend")
        val shakeMinutes = intPreferencesKey("shake_minutes")
        val levelling = stringPreferencesKey("levelling")
        val noInfoDb = intPreferencesKey("no_info_db")
        val lyricsOnline = booleanPreferencesKey("lyrics_online")
        val pureBlack = booleanPreferencesKey("pure_black")
        val mixKeepGoing = booleanPreferencesKey("mix_keep_going")
        val crossfade = intPreferencesKey("crossfade_sec")
        val gaplessAlbums = booleanPreferencesKey("gapless_albums")
        val wifiKbps = intPreferencesKey("wifi_kbps")
        val mobileKbps = intPreferencesKey("mobile_kbps")
        val aheadSongs = intPreferencesKey("ahead_songs")
        val aheadMinutes = intPreferencesKey("ahead_minutes")
        val cacheMb = intPreferencesKey("cache_mb")
        val taggerUrl = stringPreferencesKey("tagger_url")
        val showMissingAlbums = booleanPreferencesKey("show_missing_albums")
        val showTranslation = booleanPreferencesKey("show_translation")
        val artistLogos = booleanPreferencesKey("artist_logos")
        val carView = stringPreferencesKey("car_view")
        val chapterProgress = booleanPreferencesKey("chapter_progress")
        val playerCover = stringPreferencesKey("player_cover")
        val seriesView = stringPreferencesKey("series_view")
        val homeLayout = stringPreferencesKey("home_layout")
        val updateCheck = booleanPreferencesKey("update_check")
        val updateCheckedAt = longPreferencesKey("update_checked_at")
        val updateLatest = stringPreferencesKey("update_latest")
        val updateDismissed = stringPreferencesKey("update_dismissed")
        fun bookSpeed(id: String) = floatPreferencesKey("book_speed:$id")
        fun bookSilence(id: String) = booleanPreferencesKey("book_silence:$id")
        fun bookBoost(id: String) = booleanPreferencesKey("book_boost:$id")
    }

    private fun musicOf(p: Preferences) = MusicPrefs(
        p[K.levelling]?.let { v -> Levelling.entries.firstOrNull { it.name == v } } ?: Levelling.Auto,
        p[K.noInfoDb] ?: -6, p[K.lyricsOnline] ?: false, p[K.pureBlack] ?: false, p[K.mixKeepGoing] ?: true,
        p[K.crossfade] ?: 0, p[K.gaplessAlbums] ?: true,
    )

    val music: Flow<MusicPrefs> = context.settingsStore.data.map { musicOf(it) }.distinctUntilChanged()

    suspend fun setMusic(f: (MusicPrefs) -> MusicPrefs) {
        context.settingsStore.edit {
            val m = f(musicOf(it))
            it[K.levelling] = m.levelling.name; it[K.noInfoDb] = m.noInfoDb; it[K.lyricsOnline] = m.lyricsOnline
            it[K.pureBlack] = m.pureBlack; it[K.mixKeepGoing] = m.mixKeepGoing
            it[K.crossfade] = m.crossfadeSec; it[K.gaplessAlbums] = m.gaplessAlbums
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    val carView: Flow<CarView> = context.settingsStore.data.map { p -> CarView.entries.firstOrNull { it.name == p[K.carView] } ?: CarView.Auto }.distinctUntilChanged()

    /** La barra de un libro, por capítulo (en el coche, la notificación y el reproductor). */
    val chapterProgress: Flow<Boolean> = context.settingsStore.data.map { it[K.chapterProgress] ?: true }.distinctUntilChanged()

    suspend fun setChapterProgress(on: Boolean) { context.settingsStore.edit { it[K.chapterProgress] = on } }

    suspend fun setCarView(v: CarView) { context.settingsStore.edit { it[K.carView] = v.name } }

    val playerCover: Flow<PlayerCover> = context.settingsStore.data.map { p -> PlayerCover.entries.firstOrNull { it.name == p[K.playerCover] } ?: PlayerCover.Fill }.distinctUntilChanged()
    suspend fun setPlayerCover(v: PlayerCover) { context.settingsStore.edit { it[K.playerCover] = v.name } }

    val seriesView: Flow<SeriesView> = context.settingsStore.data.map { p -> SeriesView.entries.firstOrNull { it.name == p[K.seriesView] } ?: SeriesView.Grid }.distinctUntilChanged()
    suspend fun setSeriesView(v: SeriesView) { context.settingsStore.edit { it[K.seriesView] = v.name } }

    val homeLayout: Flow<HomeLayout> = context.settingsStore.data.map { HomeLayout.decode(it[K.homeLayout]) }.distinctUntilChanged()
    suspend fun setHomeLayout(v: HomeLayout) { context.settingsStore.edit { it[K.homeLayout] = v.encode() } }

    /** Dirección de Music Tags (vacío = el servidor de Navidrome, puerto 4541). */
    val taggerUrl: Flow<String> = context.settingsStore.data.map { it[K.taggerUrl] ?: "" }.distinctUntilChanged()

    suspend fun setTaggerUrl(url: String) { context.settingsStore.edit { it[K.taggerUrl] = url.trim() } }

    /** Álbumes que faltan (discografía de Music Tags) en la página del artista. */
    val showMissingAlbums: Flow<Boolean> = context.settingsStore.data.map { it[K.showMissingAlbums] ?: true }.distinctUntilChanged()

    suspend fun setShowMissingAlbums(on: Boolean) { context.settingsStore.edit { it[K.showMissingAlbums] = on } }

    /** Traducción de Music Tags debajo de la letra (se recuerda entre canciones). */
    val showTranslation: Flow<Boolean> = context.settingsStore.data.map { it[K.showTranslation] ?: true }.distinctUntilChanged()

    suspend fun setShowTranslation(on: Boolean) { context.settingsStore.edit { it[K.showTranslation] = on } }

    val data: Flow<DataPrefs> = context.settingsStore.data.map {
        DataPrefs(it[K.wifiKbps] ?: 0, it[K.mobileKbps] ?: 0, it[K.aheadSongs] ?: 3, it[K.aheadMinutes] ?: 30, it[K.cacheMb] ?: 2048)
    }.distinctUntilChanged()

    suspend fun setData(f: (DataPrefs) -> DataPrefs) {
        context.settingsStore.edit {
            val d = f(DataPrefs(it[K.wifiKbps] ?: 0, it[K.mobileKbps] ?: 0, it[K.aheadSongs] ?: 3, it[K.aheadMinutes] ?: 30, it[K.cacheMb] ?: 2048))
            it[K.wifiKbps] = d.wifiKbps; it[K.mobileKbps] = d.mobileKbps; it[K.aheadSongs] = d.aheadSongs
            it[K.aheadMinutes] = d.aheadMinutes; it[K.cacheMb] = d.cacheMb
        }
    }

    val listening: Flow<Listening> = context.settingsStore.data.map {
        Listening(
            it[K.skipBack] ?: 10, it[K.skipForward] ?: 30, it[K.silence] ?: false, it[K.boost] ?: false,
            it[K.shake] ?: true, it[K.shakeMinutes] ?: 5,
        )
    }.distinctUntilChanged()

    suspend fun setListening(f: (Listening) -> Listening) {
        context.settingsStore.edit {
            val l = f(Listening(it[K.skipBack] ?: 10, it[K.skipForward] ?: 30, it[K.silence] ?: false, it[K.boost] ?: false, it[K.shake] ?: true, it[K.shakeMinutes] ?: 5))
            it[K.skipBack] = l.skipBack; it[K.skipForward] = l.skipForward; it[K.silence] = l.silence
            it[K.boost] = l.boost; it[K.shake] = l.shake; it[K.shakeMinutes] = l.shakeMinutes
        }
    }

    /**
     * Sonido de un libro o podcast ([itemId] de Audiobookshelf; null = música, siempre 1× y sin efectos).
     * Lo propio del libro manda; si no tiene, la velocidad general y los valores por defecto.
     */
    fun sound(itemId: String?): Flow<Sound> = context.settingsStore.data.map {
        if (itemId == null) return@map Sound()
        val own = it[K.bookSpeed(itemId)]
        Sound(
            speed = own ?: it[K.speechSpeed] ?: 1f, ownSpeed = own != null,
            silence = it[K.bookSilence(itemId)] ?: it[K.silence] ?: false,
            boost = it[K.bookBoost(itemId)] ?: it[K.boost] ?: false,
        )
    }.distinctUntilChanged()

    /** Velocidad solo para este libro ([book] = true) o para todos (quita la propia del libro). */
    suspend fun setSpeed(itemId: String, speed: Float, book: Boolean) {
        context.settingsStore.edit {
            if (book) it[K.bookSpeed(itemId)] = speed else { it.remove(K.bookSpeed(itemId)); it[K.speechSpeed] = speed }
        }
    }

    suspend fun setBookSilence(itemId: String, on: Boolean) { context.settingsStore.edit { it[K.bookSilence(itemId)] = on } }
    suspend fun setBookBoost(itemId: String, on: Boolean) { context.settingsStore.edit { it[K.bookBoost(itemId)] = on } }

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

    // --- Copia de ajustes (Backup) ---

    /** Ajustes que solo valen en este móvil: no se exportan ni se importan. */
    /** Buscar los logos de artistas en TheAudioDB (se le envía el nombre del artista). */
    val artistLogos: Flow<Boolean> = context.settingsStore.data.map { it[K.artistLogos] ?: true }
    suspend fun setArtistLogos(on: Boolean) { context.settingsStore.edit { it[K.artistLogos] = on } }

    /** Aviso de versión nueva: el interruptor, y lo último que se supo (de este aparato, no va en las copias). */
    val updateCheck: Flow<Boolean> = context.settingsStore.data.map { it[K.updateCheck] ?: true }
    val latestVersion: Flow<String> = context.settingsStore.data.map { it[K.updateLatest] ?: "" }
    val dismissedVersion: Flow<String> = context.settingsStore.data.map { it[K.updateDismissed] ?: "" }
    suspend fun setUpdateCheck(on: Boolean) { context.settingsStore.edit { it[K.updateCheck] = on } }
    suspend fun updateCheckedAt(): Long = context.settingsStore.data.first()[K.updateCheckedAt] ?: 0
    suspend fun setLatestVersion(version: String, at: Long) { context.settingsStore.edit { it[K.updateLatest] = version; it[K.updateCheckedAt] = at } }
    suspend fun setDismissedVersion(version: String) { context.settingsStore.edit { it[K.updateDismissed] = version } }

    private val deviceOnly = setOf("device_id", "onboarded", "local_folder", "local_tree", "update_checked_at", "update_latest", "update_dismissed")

    /** Todos los ajustes como (clave → valor), sin los de este móvil. */
    suspend fun exportPrefs(): Map<String, Any> =
        context.settingsStore.data.first().asMap().mapKeys { it.key.name }.filterKeys { it !in deviceOnly && !it.startsWith("imported_") }

    suspend fun importPrefs(values: Map<String, Any>) {
        context.settingsStore.edit { p ->
            for ((k, v) in values) {
                if (k in deviceOnly || k.startsWith("imported_")) continue
                when (v) {
                    is Boolean -> p[booleanPreferencesKey(k)] = v
                    is Int -> p[intPreferencesKey(k)] = v
                    is Float -> p[floatPreferencesKey(k)] = v
                    is String -> p[stringPreferencesKey(k)] = v
                }
            }
        }
    }

    /** Dirección y usuario de un servidor de una copia importada, para rellenar "Connect" (nunca la contraseña). */
    fun importedServer(kind: String): Flow<String?> = context.settingsStore.data.map { it[stringPreferencesKey("imported_$kind")] }
    suspend fun setImportedServer(kind: String, json: String?) {
        context.settingsStore.edit { if (json == null) it.remove(stringPreferencesKey("imported_$kind")) else it[stringPreferencesKey("imported_$kind")] = json }
    }
}
