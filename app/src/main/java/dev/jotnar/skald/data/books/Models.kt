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
    /** Bytes de sus archivos (0 si el servidor no lo dice). */
    val size: Long = 0,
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

/** Una serie y sus libros, en orden. */
data class BookSeries(val id: String, val name: String, val bookIds: List<String>)

/**
 * Las series que tienen alguno de [books], cada una con los suyos en orden. Sin la lista del servidor
 * se sacan del texto de cada libro ("Discworld #8, City Watch #1"); es peor, porque un nombre con
 * comas se parte.
 */
fun groupBySeries(books: List<Book>, series: List<BookSeries>): List<Pair<BookSeries, List<Book>>> {
    val byId = books.associateBy { it.id }
    return series.ifEmpty { seriesFromNames(books) }
        .mapNotNull { s -> s.bookIds.mapNotNull(byId::get).takeIf { it.isNotEmpty() }?.let { s to it } }
        .sortedBy { it.first.name.lowercase() }
}

/** El número de [book] dentro de la serie [name] ("Nombre #3" en el texto de series); null si no lo dice. */
fun seriesNumber(book: Book, name: String): String? = book.series?.split(", ")
    ?.firstOrNull { it.substringBeforeLast(" #").trim() == name }
    ?.substringAfterLast(" #", "")?.takeIf { it.isNotBlank() }

/** Por dónde seguir una serie (posición y libro): el que está a medias; si no, el primero sin terminar. */
fun nextInSeries(books: List<Book>): Pair<Int, Book>? {
    val indexed = books.withIndex()
    val next = indexed.firstOrNull { (_, b) -> b.progress?.let { !it.finished && it.fraction > 0.0 } == true }
        ?: indexed.firstOrNull { (_, b) -> b.progress?.finished != true }
    return next?.let { it.index to it.value }
}

private fun seriesFromNames(books: List<Book>): List<BookSeries> = books
    .flatMap { b -> b.series?.split(", ").orEmpty().map { Triple(it.substringBeforeLast(" #").trim(), it.substringAfterLast(" #", ""), b) } }
    .groupBy { it.first }
    .map { (name, entries) ->
        // "1-3" (un tomo con varios) va donde el 1; sin número, al final.
        val sorted = entries.sortedWith(compareBy({ it.second.substringBefore('-').toDoubleOrNull() ?: Double.MAX_VALUE }, { it.third.title.lowercase() }))
        BookSeries(name, name, sorted.map { it.third.id }.distinct())
    }

/**
 * Adónde salta "capítulo anterior" o "siguiente" desde [pos], dados los segundos en que empieza cada uno.
 * Hacia atrás vuelve primero al principio del actual. Null si no hay siguiente.
 */
fun chapterTarget(starts: List<Double>, pos: Double, forward: Boolean): Double? {
    val i = starts.indexOfLast { it <= pos + 0.5 }
    if (forward) return starts.getOrNull(i + 1)
    val current = starts.getOrNull(i) ?: return 0.0
    return if (pos - current > 3) current else starts.getOrNull(i - 1) ?: 0.0
}

/**
 * Cómo llamar al capítulo [i]: el título del libro, que puede llevar su propia numeración ("Chapter 39" en la
 * posición 42, con prólogos o partes delante). La posición solo se usa, con [fallback], si no tiene título.
 */
fun chapterName(chapters: List<Chapter>, i: Int, fallback: (Int) -> String): String =
    chapters.getOrNull(i)?.title?.trim()?.ifEmpty { null } ?: fallback(i + 1)

/** El número que va junto a un capítulo en la lista: null si los títulos ya numeran, para no contradecirlos. */
fun chapterPosition(chapters: List<Chapter>, i: Int): Int? =
    (i + 1).takeUnless { chapters.any { c -> c.title.any(Char::isDigit) } }
