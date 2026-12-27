package dev.jotnar.skald.playback

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import dev.jotnar.skald.SkaldApplication
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File
import java.io.FileNotFoundException

/**
 * Portadas para Android Auto y otras pantallas externas: no pueden pedirlas al servidor (necesitan
 * credenciales), así que piden content://…/cover/<id> y la app la descarga firmada y la sirve. El id solo
 * existe si la propia app lo generó: la dirección del servidor no va en la URI y nadie puede pedir otra cosa.
 *
 * Solo sirve portadas (getCoverArt de Subsonic, /api/items/<id>/cover de Audiobookshelf) de los
 * servidores conectados: nunca audio ni otras rutas de la API.
 */
class ArtworkProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val cache = context!!.cacheDir
        val id = uri.pathSegments.takeIf { it.size == 2 && it[0] == "cover" }?.get(1) ?: throw FileNotFoundException("no cover")
        val url = ArtworkCache.url(cache, id) ?: throw FileNotFoundException("unknown cover")
        // Los logos los descarga el servicio; aquí solo se entrega lo ya guardado.
        if (url.startsWith(ArtworkCache.LOGO)) return ParcelFileDescriptor.open(ArtworkCache.file(cache, id), ParcelFileDescriptor.MODE_READ_ONLY)
        val target = url.toHttpUrlOrNull() ?: throw FileNotFoundException("unknown cover")
        val graph = (context!!.applicationContext as SkaldApplication).awaitGraph() ?: throw FileNotFoundException("still starting")
        // Recién arrancada, las cuentas aún se están leyendo y el coche no vuelve a pedir una portada fallida.
        if (!allowed(target, graph)) runBlocking { graph.music.hasServer(); graph.books.connected() }
        if (!allowed(target, graph)) throw FileNotFoundException("not a cover of a connected server")
        val file = ArtworkCache.file(cache, id)
        if (file.length() == 0L) {
            // El coche pide muchas a la vez y cada una ocupa un hilo de la app: con el servidor sin responder,
            // que no se queden esperando hasta atascar también el catálogo.
            graph.mediaHttp.newBuilder().callTimeout(8, java.util.concurrent.TimeUnit.SECONDS).build()
                .newCall(Request.Builder().url(target).build()).execute().use { r ->
                val type = r.header("Content-Type").orEmpty()
                if (!r.isSuccessful || !type.startsWith("image/")) throw FileNotFoundException("cover unavailable")
                ArtworkCache.store(file, r.body.byteStream())
            }
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun allowed(url: okhttp3.HttpUrl, graph: dev.jotnar.skald.AppGraph): Boolean {
        val segs = url.pathSegments
        graph.music.server.value?.base?.let { b ->
            if (url.host == b.host && url.port == b.port && segs.takeLast(2) == listOf("rest", "getCoverArt")) return true
        }
        graph.books.library.value?.base?.let { b ->
            val i = segs.indexOf("items")
            if (url.host == b.host && url.port == b.port && i > 0 && segs.getOrNull(i - 1) == "api" && segs.getOrNull(i + 2) == "cover" && segs.size == i + 3) return true
        }
        return false
    }

    override fun getType(uri: Uri) = "image/*"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0

    companion object {
        const val AUTHORITY = "dev.jotnar.skald.artwork"
        fun uriFor(cacheDir: File, url: String?): Uri? =
            url?.let { uriOf(ArtworkCache.register(cacheDir, it)) }

        fun uriOf(id: String): Uri = Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("cover").appendPath(id).build()
    }
}
