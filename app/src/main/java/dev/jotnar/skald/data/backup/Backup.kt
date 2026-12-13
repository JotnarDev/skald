package dev.jotnar.skald.data.backup

import dev.jotnar.skald.data.eq.EqState
import dev.jotnar.skald.data.history.LastMusic
import dev.jotnar.skald.data.history.SpokenQueueState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Dirección y usuario de un servidor. Nunca la contraseña, la API key ni los tokens. */
@Serializable
data class ServerRef(val url: String, val awayUrl: String? = null, val username: String, val useApiKey: Boolean = false)

/**
 * Archivo de copia (lienzo "Backup · export / import", aprobado): ajustes, ecualizador y perfiles por
 * salida, colas y servidores (dirección y usuario). Sin secretos ni descargas.
 */
@Serializable
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
data class BackupFile(
    /** Marca del archivo (versión): siempre se escribe, aunque sea el valor por defecto. */
    @kotlinx.serialization.EncodeDefault val skald: Int = 1,
    val exportedAt: Long = 0,
    /** Ajuste → {"b": true} / {"i": 3} / {"f": 1.2} / {"s": "Auto"}: el tipo hace falta para volver a guardarlo. */
    val settings: JsonObject = JsonObject(emptyMap()),
    val music: ServerRef? = null,
    val audiobookshelf: ServerRef? = null,
    val eq: EqState? = null,
    val spoken: SpokenQueueState? = null,
    val lastMusic: LastMusic? = null,
    val smart: dev.jotnar.skald.data.smart.SmartState? = null,
) {
    companion object {
        fun encodeSettings(values: Map<String, Any>): JsonObject = buildJsonObject {
            for ((k, v) in values.toSortedMap()) when (v) {
                is Boolean -> put(k, buildJsonObject { put("b", v) })
                is Int -> put(k, buildJsonObject { put("i", v) })
                is Float -> put(k, buildJsonObject { put("f", v) })
                is String -> put(k, buildJsonObject { put("s", v) })
            }
        }

        fun decodeSettings(o: JsonObject): Map<String, Any> = o.mapNotNull { (k, e) ->
            val t = runCatching { e.jsonObject }.getOrNull() ?: return@mapNotNull null
            val (type, value) = t.entries.firstOrNull() ?: return@mapNotNull null
            val p = value as? JsonPrimitive ?: return@mapNotNull null
            val v: Any? = when (type) { "b" -> p.booleanOrNull; "i" -> p.intOrNull; "f" -> p.floatOrNull; "s" -> p.content.takeIf { p.isString }; else -> null }
            v?.let { k to it }
        }.toMap()

        /** Lee un archivo; null si no es una copia de Skald. */
        fun parse(json: Json, text: String): BackupFile? = runCatching {
            val root = json.parseToJsonElement(text).jsonObject
            if (root["skald"]?.jsonPrimitive?.intOrNull == null) return null
            json.decodeFromJsonElement(serializer(), root as JsonElement)
        }.getOrNull()
    }
}
