package dev.jotnar.skald.playback

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import dev.jotnar.skald.SkaldApplication
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest

/**
 * Portadas para Android Auto y otras pantallas externas: no pueden pedirlas al servidor (necesitan
 * credenciales), así que piden content://…/cover?u=<url> y la app la descarga firmada y la sirve.
 *
 * Solo sirve portadas (getCoverArt de Subsonic, /api/items/<id>/cover de Audiobookshelf) de los
 * servidores conectados: nunca audio ni otras rutas de la API.
 */
class ArtworkProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val target = uri.getQueryParameter("u")?.toHttpUrlOrNull() ?: throw FileNotFoundException("no url")
        val graph = (context!!.applicationContext as SkaldApplication).graph
        if (!allowed(target, graph)) throw FileNotFoundException("not a cover of a connected server")
        val dir = File(context!!.cacheDir, "artwork").apply { mkdirs() }
        val file = File(dir, MessageDigest.getInstance("SHA-1").digest(target.toString().toByteArray()).joinToString("") { "%02x".format(it) })
        if (!file.exists() || file.length() == 0L) {
            graph.mediaHttp.newCall(Request.Builder().url(target).build()).execute().use { r ->
                val type = r.header("Content-Type").orEmpty()
                if (!r.isSuccessful || !type.startsWith("image/")) throw FileNotFoundException("cover unavailable")
                val tmp = File(dir, file.name + ".tmp")
                tmp.outputStream().use { r.body.byteStream().copyTo(it) }
                tmp.renameTo(file)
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
        fun uriFor(url: String?): Uri? = url?.let { Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("cover").appendQueryParameter("u", it).build() }
    }
}
