package dev.jotnar.skald.data.music

import kotlin.random.Random

/**
 * Orden de un mix: baraja un poco (las más parecidas siguen delante) y evita dos seguidas del mismo
 * artista cuando se puede. Devuelve como mucho [size].
 */
fun mixOrder(list: List<Track>, size: Int, random: Random = Random.Default): List<Track> {
    // Barajar por bloques de 6 mantiene las más parecidas al principio sin que salgan siempre igual.
    val shuffled = list.chunked(6).flatMap { it.shuffled(random) }.toMutableList()
    val out = ArrayList<Track>(size)
    while (out.size < size && shuffled.isNotEmpty()) {
        val last = out.lastOrNull()?.artist
        val i = shuffled.indexOfFirst { it.artist != last }.takeIf { it >= 0 } ?: 0
        out += shuffled.removeAt(i)
    }
    return out
}
