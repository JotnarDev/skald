package dev.jotnar.skald.playback

import dev.jotnar.skald.core.io.writeAtomic
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/** Las portadas que sirve [ArtworkProvider]: qué URL es cada id y los archivos ya descargados, con un tope. */
object ArtworkCache {
    private const val MAX_BYTES = 50L * 1024 * 1024
    private val ID = Regex("[0-9a-f]{40}")
    /** Marca las direcciones de logos: ya descargados, el proveedor solo los sirve. */
    const val LOGO = "logo:"

    private fun ids(cacheDir: File) = File(cacheDir, "artwork-ids")
    private fun images(cacheDir: File) = File(cacheDir, "artwork")

    /** El id de una URL, apuntado en disco para que siga valiendo si la app se reinicia. */
    fun register(cacheDir: File, url: String): String {
        val id = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        val f = File(ids(cacheDir), id)
        if (f.length() == 0L) f.writeAtomic(url)
        return id
    }

    /** La URL de un id generado por [register]; null para cualquier otra cosa. */
    fun url(cacheDir: File, id: String): String? =
        if (!ID.matches(id)) null else File(ids(cacheDir), id).takeIf { it.isFile }?.readText()

    /** Olvida las imágenes; los ids siguen valiendo y se vuelven a descargar cuando se pidan. */
    fun clear(cacheDir: File) { images(cacheDir).listFiles()?.forEach { it.delete() } }

    fun file(cacheDir: File, id: String) = File(images(cacheDir).apply { mkdirs() }, id)

    /** Guarda la imagen entera o nada: cada descarga usa su propio temporal. */
    fun store(file: File, input: InputStream, maxBytes: Long = MAX_BYTES) {
        val tmp = File.createTempFile(file.name, ".tmp", file.parentFile)
        try {
            tmp.outputStream().use { input.copyTo(it) }
            if (!tmp.renameTo(file)) throw IOException("cannot store cover")
        } finally {
            tmp.delete()
        }
        prune(file.parentFile!!, maxBytes, keep = file)
    }

    /** Borra lo más antiguo hasta quedar por debajo del tope (nunca lo que se acaba de guardar). */
    private fun prune(dir: File, maxBytes: Long, keep: File) {
        val files = dir.listFiles { f -> !f.name.endsWith(".tmp") }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= maxBytes) return
            if (f == keep) continue
            val size = f.length()
            if (f.delete()) total -= size
        }
    }
}
