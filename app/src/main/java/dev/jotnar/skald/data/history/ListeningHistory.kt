package dev.jotnar.skald.data.history

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import dev.jotnar.skald.data.music.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Última cola de música que sonó, para retomarla desde Inicio. Solo en este teléfono. */
@Serializable
data class LastMusic(
    val tracks: List<Track>, val index: Int, val positionMs: Long, val at: Long,
    /** Estado de la cola (fase 4): aleatorio y repetición (Player.REPEAT_MODE_*). */
    val shuffle: Boolean = false, val repeat: Int = 0,
    /** Si era un mix: su nombre (para seguir añadiendo). */
    val mix: String? = null,
) {
    val current get() = tracks.getOrNull(index)
}

class ListeningHistory(private val file: File, private val json: Json) {
    private val mutex = Mutex()
    private val _last = MutableStateFlow<LastMusic?>(null)
    private var loaded = false

    /** Se rellena con [load]; después se actualiza en cada [save]. */
    val last: StateFlow<LastMusic?> = _last

    suspend fun load(): LastMusic? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!loaded) { _last.value = suspendRunCatching { json.decodeFromString(LastMusic.serializer(), file.readText()) }.getOrNull(); loaded = true }
            _last.value
        }
    }

    suspend fun save(value: LastMusic) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _last.value = value; loaded = true
            suspendRunCatching { file.parentFile?.mkdirs(); file.writeAtomic(json.encodeToString(LastMusic.serializer(), value)) }
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) { mutex.withLock { _last.value = null; file.delete() } }
}
