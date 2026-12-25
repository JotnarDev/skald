package dev.jotnar.skald.data.cache

import kotlinx.coroutines.currentCoroutineContext
import kotlin.coroutines.CoroutineContext
import dev.jotnar.skald.core.suspendRunCatching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Copia en disco de lo último que respondió cada servidor (listas y fichas, nunca credenciales ni
 * audio). Si el servidor no responde se enseña esa copia y la fuente se marca como sin conexión.
 */
class DiskCache(private val dir: File, private val json: Json) {
    private val _offline = MutableStateFlow<Set<String>>(emptySet())
    /** Fuentes ("music", "books") que ahora mismo enseñan datos guardados. */
    val offline: StateFlow<Set<String>> = _offline

    private fun file(key: String): File {
        val name = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
        return File(dir, "$name.json")
    }

    /** Cuándo se guardó (ms), o null si no hay copia. */
    suspend fun savedAt(key: String): Long? = withContext(Dispatchers.IO) { file(key).lastModified().takeIf { it > 0 } }

    suspend fun <T> get(key: String, s: KSerializer<T>): T? = withContext(Dispatchers.IO) {
        suspendRunCatching { json.decodeFromString(s, file(key).readText()) }.getOrNull()
    }

    suspend fun <T> put(key: String, s: KSerializer<T>, value: T) = withContext(Dispatchers.IO) {
        suspendRunCatching {
            dir.mkdirs()
            val tmp = File(dir, "${file(key).name}.tmp")
            tmp.writeText(json.encodeToString(s, value))
            tmp.renameTo(file(key))
        }
    }

    /**
     * Pide al servidor y guarda la respuesta; si falla, devuelve la copia guardada (y marca [source]
     * como sin conexión). Sin copia, el error sigue su camino.
     */
    suspend fun <T> fetch(source: String, key: String, s: KSerializer<T>, load: suspend () -> T): T = if (savedOnly()) {
        get(key, s) ?: throw NothingSaved()
    } else try {
        load().also { put(key, s, it); _offline.update { set -> set - source } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val saved = get(key, s) ?: throw e
        // Solo el tipo de fallo (p. ej. "HTTP 429", "timeout"): nunca la dirección ni datos de la cuenta.
        suspendRunCatching { android.util.Log.w("Skald", "$source offline: ${e.javaClass.simpleName} ${e.message?.take(60)?.replace(Regex("https?://\\S+"), "<url>")}") } // en pruebas JVM Log no existe
        _offline.update { it + source }
        saved
    }

    /** Al cerrar sesión: la copia tiene datos personales (títulos, progreso). */
    suspend fun clear() = withContext(Dispatchers.IO) { dir.deleteRecursively(); _offline.value = emptySet() }
}

/**
 * Con `withContext(SavedOnly)`, nada va al servidor: se devuelve lo guardado. Para pintar una pantalla
 * al momento y pedir lo nuevo después.
 */
object SavedOnly : CoroutineContext.Element, CoroutineContext.Key<SavedOnly> {
    override val key: CoroutineContext.Key<*> get() = this
}

suspend fun savedOnly() = currentCoroutineContext()[SavedOnly] != null

/** Se pidió [SavedOnly] y no hay copia. */
class NothingSaved : Exception()

