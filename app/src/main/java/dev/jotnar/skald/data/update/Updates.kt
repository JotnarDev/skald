package dev.jotnar.skald.data.update

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.data.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/** Una versión publicada más nueva que la instalada. */
data class Update(val version: String, val current: String) {
    val page get() = "https://github.com/JotnarDev/skald/releases/tag/v$version"
}

/**
 * Pregunta a GitHub, como mucho una vez al día, cuál es la última release. No envía nada del usuario y no
 * descarga ni instala nada: la tarjeta de Inicio solo abre la página.
 */
class Updates(private val http: OkHttpClient, private val settings: SettingsStore, private val current: String) {
    private val lock = Mutex()

    /** Lo que hay que ofrecer: null si está apagado, al día o ya se dijo "Not now" a esa versión. */
    val available: Flow<Update?> = combine(settings.updateCheck, settings.latestVersion, settings.dismissedVersion) { on, latest, dismissed ->
        latest.takeIf { on && it != dismissed && isNewer(it, current) }?.let { Update(it, current) }
    }.distinctUntilChanged()

    suspend fun check(now: Long = System.currentTimeMillis()) = lock.withLock {
        if (!settings.updateCheck.first() || now - settings.updateCheckedAt() in 0 until DAY_MS) return@withLock
        // Sin red o con GitHub caído no se apunta nada: se vuelve a intentar al abrir.
        val latest = suspendRunCatching { fetch() }.getOrNull() ?: return@withLock
        settings.setLatestVersion(latest, now)
    }

    suspend fun dismiss(update: Update) = settings.setDismissedVersion(update.version)

    private suspend fun fetch(): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(LATEST).header("User-Agent", "Skald").header("Accept", "application/vnd.github+json").build()
        http.newCall(request).execute().use { r -> if (r.isSuccessful) latestVersion(r.body.string()) else null }
    }

    companion object {
        private const val LATEST = "https://api.github.com/repos/JotnarDev/skald/releases/latest"
        private const val DAY_MS = 24L * 60 * 60 * 1000
        private val VERSION = Regex("""v?(\d{1,4}(?:\.\d{1,4}){1,3})""")

        /** "0.5.0" de la respuesta de GitHub; null si es un borrador, una preliminar o no se entiende. */
        fun latestVersion(body: String): String? = runCatching {
            val o = Json.parseToJsonElement(body).jsonObject
            if (o["draft"]?.jsonPrimitive?.booleanOrNull == true || o["prerelease"]?.jsonPrimitive?.booleanOrNull == true) return null
            VERSION.matchEntire(o.getValue("tag_name").jsonPrimitive.content)?.groupValues?.get(1)
        }.getOrNull()

        /** Compara número a número: 0.10.0 es más nueva que 0.9.1. */
        fun isNewer(latest: String, current: String): Boolean {
            fun parts(v: String) = VERSION.matchEntire(v)?.groupValues?.get(1)?.split('.')?.map { it.toInt() }
            val a = parts(latest) ?: return false
            val b = parts(current) ?: return false
            return (0 until maxOf(a.size, b.size)).map { a.getOrElse(it) { 0 } - b.getOrElse(it) { 0 } }.firstOrNull { it != 0 }?.let { it > 0 } == true
        }
    }
}
