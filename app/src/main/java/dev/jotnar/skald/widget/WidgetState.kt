package dev.jotnar.skald.widget

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import android.content.Context
import android.graphics.Bitmap
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Lo que enseña el widget: lo escribe el servicio de reproducción en un archivo (para widgets
 * nuevos y para "reanudar") y en el estado de cada widget (para redibujarlos).
 */
@Serializable
data class NowPlaying(
    val title: String = "",
    val subtitle: String = "",
    val playing: Boolean = false,
    val spoken: Boolean = false,
    /** Qué reanudar con ▶ si no hay nada cargado: "lastmusic", "book:<id>" o "ep:<item>/<ep>". */
    val resume: String = "lastmusic",
    /** Cambia cuando cambia la portada (para no volver a decodificarla). */
    val coverVersion: Long = 0,
) {
    val empty get() = title.isBlank()
}

object WidgetState {
    private val json = Json { ignoreUnknownKeys = true }
    val TITLE = stringPreferencesKey("title")
    val SUBTITLE = stringPreferencesKey("subtitle")
    val PLAYING = booleanPreferencesKey("playing")
    val SPOKEN = booleanPreferencesKey("spoken")
    val COVER = longPreferencesKey("cover")

    private fun dir(c: Context) = File(c.filesDir, "widget").apply { mkdirs() }
    fun coverFile(c: Context) = File(dir(c), "cover.png")
    private fun stateFile(c: Context) = File(dir(c), "now-playing.json")

    fun load(c: Context): NowPlaying = suspendRunCatching { json.decodeFromString(NowPlaying.serializer(), stateFile(c).readText()) }.getOrDefault(NowPlaying())

    fun fromPrefs(p: Preferences) = NowPlaying(p[TITLE].orEmpty(), p[SUBTITLE].orEmpty(), p[PLAYING] ?: false, p[SPOKEN] ?: false, coverVersion = p[COVER] ?: 0)

    /** Guarda y redibuja todos los widgets. [cover] null = sin cambios de portada; [clearCover] la quita. */
    suspend fun publish(c: Context, state: NowPlaying, cover: Bitmap? = null, clearCover: Boolean = false) = withContext(Dispatchers.IO) {
        var s = state
        when {
            cover != null -> {
                val scaled = if (cover.width > 360) Bitmap.createScaledBitmap(cover, 360, 360 * cover.height / cover.width, true) else cover
                val tmp = File(dir(c), "cover.tmp")
                tmp.outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
                tmp.renameTo(coverFile(c))
                s = s.copy(coverVersion = System.currentTimeMillis())
            }
            clearCover -> { coverFile(c).delete(); s = s.copy(coverVersion = 0) }
            else -> s = s.copy(coverVersion = load(c).coverVersion)
        }
        stateFile(c).writeAtomic(json.encodeToString(NowPlaying.serializer(), s))
        val ids = GlanceAppWidgetManager(c).getGlanceIds(NowPlayingWidget::class.java)
        ids.forEach { id ->
            updateAppWidgetState(c, PreferencesGlanceStateDefinition, id) { p ->
                p.toMutablePreferences().apply {
                    this[TITLE] = s.title; this[SUBTITLE] = s.subtitle; this[PLAYING] = s.playing; this[SPOKEN] = s.spoken; this[COVER] = s.coverVersion
                }
            }
            NowPlayingWidget().update(c, id)
        }
        s
    }
}
