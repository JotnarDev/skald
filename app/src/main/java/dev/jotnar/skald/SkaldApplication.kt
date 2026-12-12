package dev.jotnar.skald

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade

class SkaldApplication : Application(), SingletonImageLoader.Factory {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        // Las descargas se preparan justo después del arranque (hilo principal, sin retrasar la primera pantalla).
        android.os.Handler(android.os.Looper.getMainLooper()).post { graph.downloads }
    }

    /** Coil usa el cliente que firma las portadas del servidor. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { graph.mediaHttp })) }
        .crossfade(true)
        .build()
}
