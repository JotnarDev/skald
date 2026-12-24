package dev.jotnar.skald.data.eq

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import dev.jotnar.skald.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/** Un modelo de auriculares en AutoEq: [path] es la carpeta (ya codificada) dentro de results/. */
data class AutoEqEntry(val name: String, val path: String, val source: String)

/**
 * Perfiles de AutoEq (github.com/jaakkopasanen/AutoEq), solo cuando el usuario busca sus auriculares:
 * la lista (results/INDEX.md, ~850 KB, se guarda una semana) y luego solo el perfil elegido. No se
 * envía nada del usuario.
 */
class AutoEq(private val http: OkHttpClient, private val cacheDir: File, private val base: String = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results/") {
    private val mutex = Mutex()
    private var index: List<AutoEqEntry>? = null

    suspend fun index(): List<AutoEqEntry> = mutex.withLock {
        index ?: withContext(Dispatchers.IO) {
            val file = File(cacheDir, "autoeq-index.md")
            val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < 7 * 24 * 3600_000L
            val text = if (fresh) file.readText() else suspendRunCatching { get("INDEX.md").also { file.parentFile?.mkdirs(); file.writeAtomic(it) } }
                .getOrElse { e -> if (file.exists()) file.readText() else throw e }
            parseIndex(text)
        }.also { index = it }
    }

    suspend fun search(query: String, limit: Int = 60): List<AutoEqEntry> {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return index().filter { e -> val n = e.name.lowercase(); words.all { it in n } }
            .sortedBy { it.name.length }.take(limit)
    }

    suspend fun profile(e: AutoEqEntry): EqPreset = withContext(Dispatchers.IO) {
        val file = e.path.substringAfterLast('/')
        val text = get("${e.path}/$file%20ParametricEQ.txt")
        parseParametricEq(text, "autoeq:${e.path}", e.name, "AutoEQ · ${e.source}") ?: throw IOException(str(R.string.that_profile_has_no_filters))
    }

    private fun get(path: String): String {
        val req = Request.Builder().url(base + path).header("User-Agent", "Skald ${BuildConfig.VERSION_NAME} (https://github.com/JotnarDev/skald)").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("AutoEq answered ${r.code}")
            return r.body.string()
        }
    }

    companion object {
        private val line = Regex("""^- \[(.+)]\(\./(.+)\) by (.+)$""")

        /** "- [AKG K7XX](./oratory1990/over-ear/AKG%20K7XX) by oratory1990" → entrada. */
        fun parseIndex(text: String): List<AutoEqEntry> = text.lineSequence().mapNotNull { l ->
            line.find(l.trim())?.let { m -> AutoEqEntry(m.groupValues[1], m.groupValues[2], m.groupValues[3]) }
        }.toList()
    }
}
