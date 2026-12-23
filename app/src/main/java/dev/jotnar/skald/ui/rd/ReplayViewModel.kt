package dev.jotnar.skald.ui.rd

import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.jotnar.skald.data.books.BookRepository
import dev.jotnar.skald.data.replay.Replay
import dev.jotnar.skald.data.replay.ReplayPeriod
import dev.jotnar.skald.data.replay.ReplayStore
import dev.jotnar.skald.data.replay.ReplaySummary
import dev.jotnar.skald.data.replay.SpokenTime
import kotlinx.coroutines.launch

/**
 * Replay: las escuchas de música contadas en este teléfono más el tiempo de libros y podcasts que ya
 * guarda Audiobookshelf (solo se lee; no se escribe nada en ningún servidor).
 */
class ReplayViewModel(private val store: ReplayStore, private val books: BookRepository, private val abs: Boolean) : ViewModel() {
    var period by mutableStateOf(ReplayPeriod.Month)
    var spoken by mutableStateOf(cached.orEmpty()); private set
    /** Portadas de libros y podcasts por id. */
    var covers by mutableStateOf(cachedCovers); private set

    init {
        if (abs && (cached == null || System.currentTimeMillis() - cachedAt > 10 * 60_000L)) viewModelScope.launch {
            val sessions = suspendRunCatching { books.listeningSessions() }.getOrNull() ?: return@launch
            val list = sessions.filter { it.libraryItemId != null && it.timeListening > 0 }.map { s ->
                SpokenTime(
                    s.libraryItemId!!, s.episodeId, s.displayTitle.orEmpty(), s.displayAuthor.orEmpty(), s.timeListening,
                    s.updatedAt.takeIf { it > 0 } ?: s.startedAt,
                    if (s.duration > 0) (s.currentTime / s.duration).coerceIn(0.0, 1.0) else 0.0,
                    podcast = s.mediaType == "podcast" || s.episodeId != null,
                )
            }
            val ids = list.map { it.itemId }.distinct()
            val found = ids.associateWith { suspendRunCatching { books.coverOf(it) }.getOrNull() }.filterValues { it != null }.mapValues { it.value!! }
            cached = list; cachedAt = System.currentTimeMillis(); cachedCovers = found
            spoken = list; covers = found
        }
    }

    fun summary(plays: List<dev.jotnar.skald.data.replay.Play>, p: ReplayPeriod = period): ReplaySummary = Replay.summarize(plays, spoken, p)

    val plays get() = store.plays

    private companion object {
        var cached: List<SpokenTime>? = null
        var cachedAt = 0L
        var cachedCovers: Map<String, String> = emptyMap()
    }
}
