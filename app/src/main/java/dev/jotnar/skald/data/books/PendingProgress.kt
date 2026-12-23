package dev.jotnar.skald.data.books

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** Posición que no llegó al servidor (sin conexión). Se envía en cuanto vuelve a responder. */
@Serializable
data class PendingPosition(val itemId: String, val episodeId: String?, val currentSec: Double, val durationSec: Double, val at: Long)

class PendingProgress(private val file: File, private val json: Json) {
    private val mutex = Mutex()
    private val s = ListSerializer(PendingPosition.serializer())

    private fun read(): List<PendingPosition> = suspendRunCatching { json.decodeFromString(s, file.readText()) }.getOrDefault(emptyList())
    private fun write(list: List<PendingPosition>) {
        if (list.isEmpty()) { file.delete(); return }
        file.parentFile?.mkdirs(); file.writeAtomic(json.encodeToString(s, list))
    }

    /** Guarda (o sustituye) la última posición de un libro o episodio. */
    suspend fun put(p: PendingPosition) = withContext(Dispatchers.IO) {
        mutex.withLock { write(read().filterNot { it.itemId == p.itemId && it.episodeId == p.episodeId } + p) }
    }

    suspend fun all(): List<PendingPosition> = withContext(Dispatchers.IO) { mutex.withLock { read() } }

    suspend fun remove(p: PendingPosition) = withContext(Dispatchers.IO) {
        mutex.withLock { write(read().filterNot { it.itemId == p.itemId && it.episodeId == p.episodeId && it.at == p.at }) }
    }

    suspend fun clear() = withContext(Dispatchers.IO) { mutex.withLock { file.delete() } }
}
