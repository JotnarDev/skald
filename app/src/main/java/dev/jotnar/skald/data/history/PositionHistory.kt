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
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.abs

/**
 * Un punto al que volver: dónde estaba el libro ([sec]) antes de un salto ([toSec] = adónde fue), al
 * pausar o cuando lo paró el temporizador. [at] = hora del reloj.
 */
@Serializable
data class PositionMark(val sec: Double, val kind: Kind, val at: Long, val toSec: Double? = null) {
    @Serializable enum class Kind { Jump, Pause, Sleep }
}

/**
 * Historial de posiciones por libro o episodio (lienzo "Bookmarks sheet · position history", aprobado):
 * los últimos [MAX], el más nuevo primero. Solo en este teléfono, en un archivo JSON.
 */
class PositionHistory(private val file: File, private val json: Json, private val scope: CoroutineScope) {
    private val mutex = Mutex()
    private val serializer = MapSerializer(String.serializer(), ListSerializer(PositionMark.serializer()))
    private val _marks = MutableStateFlow<Map<String, List<PositionMark>>>(emptyMap())
    val marks: StateFlow<Map<String, List<PositionMark>>> = _marks

    init {
        scope.launch(Dispatchers.IO) {
            val saved = suspendRunCatching { json.decodeFromString(serializer, file.readText()) }.getOrNull().orEmpty()
            _marks.update { now -> saved + now }
        }
    }

    /** Apunta [mark] en [key] (libro, o "libro/episodio"). */
    fun record(key: String, mark: PositionMark) {
        _marks.update { all -> all + (key to add(all[key].orEmpty(), mark)) }
        scope.launch(Dispatchers.IO) {
            mutex.withLock { suspendRunCatching { file.parentFile?.mkdirs(); file.writeAtomic(json.encodeToString(serializer, _marks.value)) } }
        }
    }

    companion object {
        const val MAX = 20
        /** Dos marcas a menos de esta distancia (s) y poco tiempo entre ellas son la misma. */
        private const val NEAR_SEC = 15.0
        private const val NEAR_MS = 120_000L

        /**
         * Junta las marcas casi iguales (pausar dos veces en el mismo sitio, la pausa que provoca el
         * temporizador): la del temporizador gana a una pausa; si no, se queda la nueva.
         */
        fun add(list: List<PositionMark>, mark: PositionMark): List<PositionMark> {
            val last = list.firstOrNull()
            val same = last != null && abs(last.sec - mark.sec) < NEAR_SEC && abs(mark.at - last.at) < NEAR_MS
            val rest = if (same) list.drop(1) else list
            val keep = if (same && last!!.kind == PositionMark.Kind.Sleep && mark.kind == PositionMark.Kind.Pause) last else mark
            return (listOf(keep) + rest).take(MAX)
        }
    }
}
