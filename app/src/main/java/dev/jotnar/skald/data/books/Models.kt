package dev.jotnar.skald.data.books

import kotlinx.serialization.Serializable

/** Libro o podcast de Audiobookshelf, tal como lo enseñan las listas. */
@Serializable data class Book(
    val id: String,
    val libraryId: String,
    val title: String,
    val author: String,
    val narrator: String?,
    val series: String?,
    val year: String?,
    val cover: String,
    val durationSec: Double,
    val progress: Progress?,
    /** Cuándo se añadió a la biblioteca (ms). */
    val addedAt: Long = 0,
)

@Serializable data class Chapter(val index: Int, val startSec: Double, val endSec: Double, val title: String)

/** Marcador de Audiobookshelf: segundo del libro, texto (la nota, o el capítulo si no hay) y cuándo se creó. */
data class Bookmark(val timeSec: Double, val title: String, val createdAt: Long)

@Serializable data class BookDetail(val book: Book, val description: String?, val chapters: List<Chapter>)

@Serializable data class Podcast(val id: String, val libraryId: String, val title: String, val author: String, val cover: String, val episodeCount: Int)

@Serializable data class Episode(
    val id: String,
    val podcastId: String,
    val title: String,
    val description: String?,
    val publishedAt: Long?,
    val durationSec: Double,
    val progress: Progress?,
)

@Serializable data class PodcastDetail(val podcast: Podcast, val description: String?, val episodes: List<Episode>)

/** Progreso guardado en el servidor. [fraction] 0..1. */
@Serializable data class Progress(val currentSec: Double, val fraction: Double, val finished: Boolean, val updatedAt: Long)

/** "Seguir escuchando": un libro o un episodio concreto. */
@Serializable data class InProgress(val book: Book?, val podcast: Podcast?, val episode: Episode?)

/** Sesión de reproducción abierta en el servidor; las pistas se reproducen como una sola línea de tiempo. */
@Serializable data class PlaybackSession(
    val id: String,
    val itemId: String,
    val episodeId: String?,
    val title: String,
    val author: String,
    val cover: String,
    val durationSec: Double,
    val startSec: Double,
    val chapters: List<Chapter>,
    val tracks: List<SessionTrack>,
    val isPodcast: Boolean,
)
@Serializable data class SessionTrack(val index: Int, val startOffsetSec: Double, val durationSec: Double, val url: String, val title: String?)
