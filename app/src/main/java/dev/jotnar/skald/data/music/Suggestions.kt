package dev.jotnar.skald.data.music

/**
 * Recomendaciones de Inicio. Todo se calcula aquí, con las escuchas, favoritas y valoraciones que ya
 * tiene el servidor: se empuja lo poco escuchado hacia los gustos de quien escucha. La app de
 * escritorio usa las mismas reglas (`desktop/src/mix.rs`).
 */
enum class MixKind { Discover, Daily, Unheard, Forgotten, Repeat }

data class HomeMix(val id: String, val kind: MixKind, val songs: List<SongMeta>, val genre: String = "", val number: Int = 0) {
    val tracks get() = songs.map { it.track }
}

data class AlbumPick(val id: String, val title: String, val artist: String, val cover: String?)

/** "Porque escuchas [artist]": álbumes de otros artistas de sus géneros. */
data class Because(val artist: String, val albums: List<AlbumPick>)

data class Suggestions(val mixes: List<HomeMix> = emptyList(), val albums: List<AlbumPick> = emptyList(), val because: Because? = null)

private const val DAY = 86_400_000L

/** Número estable a partir de una semilla y un texto: el mismo "azar" todo el día. */
private fun noise(seed: Long, text: String): Long {
    var h = -0x340d631b7bdddcdbL xor (seed * -0x61c8864680b583ebL)
    for (b in text.encodeToByteArray()) h = (h xor (b.toLong() and 0xff)) * 0x100000001b3L
    h = h xor (h ushr 33)
    h *= -0xae502812aa7333L
    return h xor (h ushr 33)
}

private val SongMeta.genreName get() = genre.orEmpty()
private val SongMeta.disliked get() = rating == 1 || rating == 2

/** Cuánto gusta cada artista y cada género, de 0 a 1. */
private class Taste(songs: List<SongMeta>) {
    val artists: Map<String, Float>
    val genres: Map<String, Float>

    /** Hasta cuántas escuchas se considera "poco escuchada". */
    val low: Long

    init {
        val a = HashMap<String, Float>()
        val g = HashMap<String, Float>()
        songs.forEach { s ->
            val weight = s.plays + (if (s.starred) 3f else 0f) + (if (s.rating >= 4) 2f else 0f)
            if (weight > 0) {
                a.merge(s.track.artist, weight, Float::plus)
                if (s.genreName.isNotEmpty()) g.merge(s.genreName, weight, Float::plus)
            }
        }
        fun normalized(m: Map<String, Float>) = m.values.maxOrNull()?.let { max -> m.mapValues { it.value / max } } ?: m
        artists = normalized(a)
        genres = normalized(g)
        // La quinta parte menos escuchada, y como poco las de dos escuchas o menos.
        val plays = songs.map { it.plays }.sorted()
        low = maxOf(2L, plays.getOrElse(plays.size / 5) { 0L })
    }

    /** Poco escuchada y sin una mala valoración. */
    fun fresh(s: SongMeta) = s.plays <= low && !s.disliked

    fun affinity(artist: String, genre: String, seed: Long, id: String): Float =
        (genres[genre] ?: 0f) + 0.5f * (artists[artist] ?: 0f) + 0.8f * ((noise(seed, id) ushr 1) % 1000) / 1000f

    fun ranked(songs: List<SongMeta>, seed: Long): List<SongMeta> =
        songs.map { affinity(it.track.artist, it.genreName, seed, it.track.id) to it }.sortedByDescending { it.first }.map { it.second }
}

/** Con como mucho [cap] por artista, en su orden; si faltan hasta [limit], se completa con el resto. */
private fun spread(ranked: List<SongMeta>, cap: Int, limit: Int): List<SongMeta> {
    val count = HashMap<String, Int>()
    val chosen = ArrayList<SongMeta>()
    val rest = ArrayList<SongMeta>()
    ranked.forEach { s ->
        val n = count[s.track.artist] ?: 0
        if (n < cap && chosen.size < limit) {
            count[s.track.artist] = n + 1
            chosen += s
        } else rest += s
    }
    return chosen + rest.take((limit - chosen.size).coerceAtLeast(0))
}

private class Record(val id: String, val first: SongMeta, val average: Float)

private fun records(songs: List<SongMeta>): List<Record> = songs.filter { !it.track.albumId.isNullOrEmpty() }
    .groupBy { it.track.albumId!! }
    .map { (id, l) -> Record(id, l.first(), l.sumOf { it.plays }.toFloat() / l.size) }

/** Álbumes poco escuchados que encajan con los gustos; como mucho dos por artista. */
private fun best(taste: Taste, from: List<Record>, every: List<Record>, seed: Long, limit: Int): List<AlbumPick> {
    // "Poco" es relativo: la parte menos escuchada de la biblioteca, por álbumes.
    val averages = every.map { it.average }.sorted()
    val low = maxOf(averages.getOrElse(averages.size * 2 / 5) { 0f }, taste.low.toFloat())
    val count = HashMap<String, Int>()
    return from.filter { it.average <= low }
        .map { taste.affinity(it.first.track.artist, it.first.genreName, seed, it.id) - 0.2f * it.average to it }
        .sortedWith(compareByDescending<Pair<Float, Record>> { it.first }.thenBy { it.second.id })
        .map { it.second }
        .filter { count.merge(it.first.track.artist, 1, Int::plus)!! <= 2 }
        .take(limit)
        .map { AlbumPick(it.id, it.first.track.album, it.first.track.artist, it.first.track.cover) }
}

private fun mixes(taste: Taste, songs: List<SongMeta>, now: Long, seed: Long): List<HomeMix> {
    val out = ArrayList<HomeMix>()
    fun add(mix: HomeMix, min: Int) { if (mix.songs.size >= min) out += mix }

    add(HomeMix("discover", MixKind.Discover, spread(taste.ranked(songs.filter(taste::fresh), seed), 3, 30)), 1)

    // Un mix por cada uno de los géneros que más se escuchan: conocidas con otras por descubrir.
    var number = 0
    for (genre in taste.genres.entries.sortedWith(compareByDescending<Map.Entry<String, Float>> { it.value }.thenBy { it.key }).map { it.key }) {
        val of = songs.filter { it.genreName == genre && !it.disliked }
        if (of.size < 8) continue
        val known = spread(taste.ranked(of.filterNot(taste::fresh), seed), 6, 18)
        val new = spread(taste.ranked(of.filter(taste::fresh), seed xor 1), 4, 30 - known.size)
        number++
        add(HomeMix("daily:$genre", MixKind.Daily, (known + new).sortedBy { noise(seed xor 2, it.track.id) }, genre, number), 8)
        if (number == 3) break
    }

    fun age(s: SongMeta) = s.lastPlayed?.let { now - it }
    fun shuffled(filter: (SongMeta) -> Boolean) = songs.filter(filter).sortedBy { noise(seed xor 3, it.track.id) }.take(50)
    add(HomeMix("unheard", MixKind.Unheard, shuffled { it.plays == 0L && !it.disliked }), 5)
    add(HomeMix("forgotten", MixKind.Forgotten, shuffled { s -> (s.starred || s.rating >= 4) && age(s).let { it == null || it > 60 * DAY } }), 3)
    val repeat = songs.filter { s -> s.plays >= 3 && age(s).let { it != null && it <= 30 * DAY } }.sortedByDescending { it.plays }.take(50)
    add(HomeMix("repeat", MixKind.Repeat, repeat), 5)
    return out
}

/** [now] en ms; [seed] suele ser el día, para que no bailen entre una visita y otra. */
fun suggest(songs: List<SongMeta>, now: Long, seed: Long): Suggestions {
    if (songs.isEmpty()) return Suggestions()
    val taste = Taste(songs)
    val every = records(songs)
    // Cambia de artista cada día entre los tres que más se escuchan; si el de hoy no tiene a nadie
    // parecido, se prueba con los otros dos.
    val top = taste.artists.entries.sortedWith(compareByDescending<Map.Entry<String, Float>> { it.value }.thenBy { it.key }).take(3).map { it.key }
    val because = top.indices.firstNotNullOfOrNull { turn ->
        val artist = top[((seed + turn) % top.size).toInt()]
        val genres = songs.filter { it.track.artist == artist && it.genreName.isNotEmpty() }.map { it.genreName }.toSet()
        val similar = records(songs.filter { it.track.artist != artist && it.genreName in genres })
        best(taste, similar, every, seed, 12).takeIf { it.isNotEmpty() }?.let { Because(artist, it) }
    }
    return Suggestions(mixes(taste, songs, now, seed), best(taste, every, every, seed, 12), because)
}
