package dev.jotnar.skald.data.backup

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import dev.jotnar.skald.AppGraph
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.first

/** Exporta e importa [BackupFile] usando los almacenes de la app. */
class BackupService(private val graph: AppGraph) {
    private val json get() = graph.json

    suspend fun export(): String {
        val m = graph.accounts.musicServer.first()
        val a = graph.accounts.audiobookshelf.first()
        val file = BackupFile(
            exportedAt = System.currentTimeMillis(),
            settings = BackupFile.encodeSettings(graph.settings.exportPrefs()),
            music = m?.let { ServerRef(it.url, it.awayUrl, it.username, it.useApiKey) },
            audiobookshelf = a?.let { ServerRef(it.url, it.awayUrl, it.username) },
            eq = graph.eq.state.value,
            spoken = graph.spoken.state.value,
            lastMusic = graph.history.load(),
            smart = graph.smart.state.value,
        )
        return Json(json) { prettyPrint = true }.encodeToString(BackupFile.serializer(), file)
    }

    /** Aplica la copia. Devuelve los servidores que quedan por conectar (para decirlo), o null si el archivo no vale. */
    suspend fun import(text: String): List<String>? {
        val file = BackupFile.parse(json, text) ?: return null
        // Una copia puede venir de cualquiera: solo ajustes conocidos y música de tus servidores.
        val connected = graph.accounts.musicServer.first()
        val servers = (if (connected != null) listOfNotNull(connected.url, connected.awayUrl) else listOfNotNull(file.music?.url, file.music?.awayUrl))
            .mapNotNull { it.toHttpUrlOrNull() }
        val trusted = listOfNotNull(connected?.url, connected?.awayUrl).mapNotNull { it.toHttpUrlOrNull() }
        graph.settings.importPrefs(importableSettings(BackupFile.decodeSettings(file.settings), trusted))
        file.eq?.let(graph.eq::replace)
        file.spoken?.let(graph.spoken::replace)
        file.smart?.let(graph.smart::replace)
        file.lastMusic?.onlyFrom(servers)?.let { graph.history.save(it) }
        val missing = mutableListOf<String>()
        // Los servidores no se conectan solos (falta la contraseña): se apuntan para rellenar "Connect".
        if (file.music != null && graph.accounts.musicServer.first() == null) {
            graph.settings.setImportedServer("music", json.encodeToString(ServerRef.serializer(), file.music)); missing += str(R.string.your_music_server)
        }
        if (file.audiobookshelf != null && graph.accounts.audiobookshelf.first() == null) {
            graph.settings.setImportedServer("abs", json.encodeToString(ServerRef.serializer(), file.audiobookshelf)); missing += "Audiobookshelf"
        }
        return missing
    }
}
