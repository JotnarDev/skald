package dev.jotnar.skald.data.search

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/** Búsquedas recientes (las 8 últimas), solo en este teléfono. */
class RecentSearches(private val file: File, private val json: Json, private val scope: CoroutineScope) {
    private val _items = MutableStateFlow<List<String>>(emptyList())
    val items: StateFlow<List<String>> = _items
    private val ser = ListSerializer(String.serializer())

    init {
        scope.launch(Dispatchers.IO) { suspendRunCatching { json.decodeFromString(ser, file.readText()) }.getOrNull()?.let { _items.value = it } }
    }

    private fun save() = scope.launch(Dispatchers.IO) { suspendRunCatching { file.writeAtomic(json.encodeToString(ser, _items.value)) } }

    fun add(q: String) {
        val t = q.trim()
        if (t.length < 2) return
        _items.update { (listOf(t) + it.filterNot { o -> o.equals(t, ignoreCase = true) }).take(8) }
        save()
    }

    fun remove(q: String) { _items.update { it - q }; save() }
    fun clear() { _items.value = emptyList(); save() }
}
