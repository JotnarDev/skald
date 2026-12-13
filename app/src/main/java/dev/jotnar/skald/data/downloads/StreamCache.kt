@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.data.downloads

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import dev.jotnar.skald.data.settings.DataPrefs
import java.util.TreeSet

/**
 * Borra lo usado hace más tiempo cuando la caché pasa de [maxBytes] (como el LRU de Media3, pero el
 * tope se puede cambiar desde Ajustes sin rehacer la caché).
 */
class LruEvictor(@Volatile var maxBytes: Long) : CacheEvictor {
    private val spans = TreeSet<CacheSpan> { a, b ->
        val t = a.lastTouchTimestamp.compareTo(b.lastTouchTimestamp)
        if (t != 0) t else a.compareTo(b)
    }
    private var size = 0L

    override fun requiresCacheSpanTouches() = true
    override fun onCacheInitialized() = Unit
    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != C.LENGTH_UNSET.toLong()) evict(cache, length)
    }
    override fun onSpanAdded(cache: Cache, span: CacheSpan) { spans.add(span); size += span.length; evict(cache, 0) }
    override fun onSpanRemoved(cache: Cache, span: CacheSpan) { if (spans.remove(span)) size -= span.length }
    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) { onSpanRemoved(cache, oldSpan); onSpanAdded(cache, newSpan) }

    /** Aplica un tope nuevo ya mismo. */
    fun trim(cache: Cache) = synchronized(cache) { evict(cache, 0) }

    private fun evict(cache: Cache, required: Long) {
        while (size + required > maxBytes && spans.isNotEmpty()) {
            runCatching { cache.removeSpan(spans.first()) }.onFailure { spans.pollFirst()?.let { size -= it.length } }
        }
    }
}

/** Kbps a pedir según la red (0 = original): datos móviles o Wi-Fi. */
class NetworkQuality(context: Context, private val prefs: () -> DataPrefs) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    fun kbps(): Int = if (cm?.isActiveNetworkMetered == true) prefs().mobileKbps else prefs().wifiKbps
}

/**
 * Pide la música del servidor (Subsonic /rest/stream) convertida a MP3 a [NetworkQuality.kbps] cuando
 * no es "original". Va encima de la caché de streaming: la clave incluye la calidad, así nunca se
 * mezclan trozos de calidades distintas. Libros, podcasts y archivos del teléfono no cambian.
 */
class StreamQuality(private val quality: NetworkQuality) : ResolvingDataSource.Resolver {
    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        if (!isSubsonicStream(uri) || uri.getQueryParameter("maxBitRate") != null) return dataSpec
        val kbps = quality.kbps().takeIf { it > 0 } ?: return dataSpec
        return dataSpec.withUri(withQuality(uri, kbps))
    }

    companion object {
        fun isSubsonicStream(uri: Uri) = uri.scheme?.startsWith("http") == true &&
            (uri.path?.endsWith("/rest/stream") == true || uri.path?.endsWith("/rest/stream.view") == true)

        fun withQuality(uri: Uri, kbps: Int): Uri = uri.buildUpon()
            .appendQueryParameter("maxBitRate", "$kbps")
            .appendQueryParameter("format", "mp3")
            .appendQueryParameter("estimateContentLength", "true")
            .build()
    }
}

/** Lo de la red por [http] (con caché); el resto (archivos del teléfono) directo por [other], sin guardar copia. */
class SplitDataSourceFactory(private val http: DataSource.Factory, private val other: DataSource.Factory) : DataSource.Factory {
    override fun createDataSource(): DataSource = Split(http.createDataSource(), other.createDataSource())

    private class Split(private val http: DataSource, private val other: DataSource) : DataSource {
        private var current: DataSource? = null
        override fun addTransferListener(transferListener: TransferListener) {
            http.addTransferListener(transferListener); other.addTransferListener(transferListener)
        }
        override fun open(dataSpec: DataSpec): Long {
            val src = if (dataSpec.uri.scheme == "http" || dataSpec.uri.scheme == "https") http else other
            current = src
            return src.open(dataSpec)
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int) = current!!.read(buffer, offset, length)
        override fun getUri(): Uri? = current?.uri
        override fun getResponseHeaders(): Map<String, List<String>> = current?.responseHeaders ?: emptyMap()
        override fun close() { try { current?.close() } finally { current = null } }
    }
}
