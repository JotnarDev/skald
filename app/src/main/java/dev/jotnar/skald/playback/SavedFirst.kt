package dev.jotnar.skald.playback

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.data.cache.SavedOnly
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Para el coche: cada carpeta responde con lo guardado, sin esperar al servidor (esperando, Android Auto
 * se quedaba cargando), y pide lo nuevo por detrás. Si cambió, [changed] avisa para que la vuelva a pedir.
 * [minGapMs] evita que ese aviso encadene otra petición.
 */
internal class SavedFirst<T>(
    private val scope: CoroutineScope,
    private val same: (List<T>, List<T>) -> Boolean,
    private val changed: (key: String, count: Int) -> Unit,
    private val minGapMs: Long = 30_000,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val asked = HashMap<String, Long>()

    suspend fun get(key: String, load: suspend () -> List<T>): List<T> {
        val saved = withContext(SavedOnly) { suspendRunCatching { load() }.getOrNull() }
        if (saved.isNullOrEmpty()) return load().also { asked[key] = now() }
        val last = asked[key]
        if (last == null || now() - last >= minGapMs) {
            asked[key] = now()
            scope.launch {
                val fresh = suspendRunCatching { load() }.getOrNull() ?: return@launch
                asked[key] = now() // desde que llega: con un servidor lento, el aviso no la pide otra vez
                if (!same(saved, fresh)) changed(key, fresh.size)
            }
        }
        return saved
    }
}
