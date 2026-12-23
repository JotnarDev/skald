package dev.jotnar.skald.data.history

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Un libro o episodio de Audiobookshelf en la cola de voz. */
@Serializable
data class SpokenRef(
    val itemId: String,
    val episodeId: String? = null,
    val title: String,
    /** Autor o nombre del podcast. */
    val subtitle: String = "",
    val cover: String? = null,
    val at: Long = 0,
) {
    val key get() = "$itemId/${episodeId.orEmpty()}"
    val isPodcast get() = episodeId != null
}

/** Lo último hablado que sonó ([now]), lo que va después ([upNext]) y si seguir solo al terminar. */
@Serializable
data class SpokenQueueState(
    val now: SpokenRef? = null,
    val upNext: List<SpokenRef> = emptyList(),
    val autoNext: Boolean = true,
)

/**
 * Cola de libros y podcasts (lienzo "Queues · books & podcasts · Up next", aprobado), separada de la de
 * música. Solo en este teléfono; la posición de cada uno sigue en Audiobookshelf.
 */
class SpokenQueue(private val file: File, private val json: Json, private val scope: CoroutineScope) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(SpokenQueueState())
    val state: StateFlow<SpokenQueueState> = _state

    init {
        scope.launch(Dispatchers.IO) {
            suspendRunCatching { json.decodeFromString(SpokenQueueState.serializer(), file.readText()) }.getOrNull()?.let { saved ->
                _state.update { now -> if (now == SpokenQueueState()) saved else now }
            }
        }
    }

    private fun change(f: (SpokenQueueState) -> SpokenQueueState) {
        _state.update(f)
        scope.launch(Dispatchers.IO) {
            mutex.withLock { suspendRunCatching { file.parentFile?.mkdirs(); file.writeAtomic(json.encodeToString(SpokenQueueState.serializer(), _state.value)) } }
        }
    }

    /** Empezó a sonar: pasa a "Now" y sale de Up next. */
    fun setNow(ref: SpokenRef) = change { s -> s.copy(now = ref, upNext = s.upNext.filter { it.key != ref.key }) }

    /** [next]: el primero de Up next; si no, al final. Lo que ya suena no se añade. */
    fun add(ref: SpokenRef, next: Boolean) = change { s ->
        if (s.now?.key == ref.key) s
        else {
            val rest = s.upNext.filter { it.key != ref.key }
            s.copy(upNext = if (next) listOf(ref) + rest else rest + ref)
        }
    }

    fun remove(key: String) = change { s -> s.copy(upNext = s.upNext.filter { it.key != key }) }

    fun move(from: Int, to: Int) = change { s ->
        if (from !in s.upNext.indices || to !in s.upNext.indices) s
        else s.copy(upNext = s.upNext.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** Copia importada. */
    fun replace(saved: SpokenQueueState) = change { saved }

    fun setAutoNext(on: Boolean) = change { it.copy(autoNext = on) }

    /** El siguiente para empezar (y lo quita de Up next), o null. */
    fun takeNext(): SpokenRef? {
        val next = _state.value.upNext.firstOrNull() ?: return null
        change { s -> s.copy(upNext = s.upNext.drop(1)) }
        return next
    }

    fun contains(key: String) = _state.value.upNext.any { it.key == key }
}
