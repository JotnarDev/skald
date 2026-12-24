package dev.jotnar.skald

import android.app.Application
import kotlinx.coroutines.launch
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
        dev.jotnar.skald.l10n.L10n.init(this)
        graph = AppGraph(this)
        // Las descargas se preparan justo después del arranque (hilo principal, sin retrasar la primera pantalla).
        android.os.Handler(android.os.Looper.getMainLooper()).post { graph.downloads }
        // Proceso recién arrancado: nada puede estar sonando. Si Android cerró la app mientras sonaba,
        // el widget se quedó en "pausa" y su botón mandaría pausar en vez de reproducir.
        val ctx = this
        graph.scope.launch {
            val last = dev.jotnar.skald.widget.WidgetState.load(ctx)
            if (last.playing) dev.jotnar.skald.widget.WidgetState.publish(ctx, last.copy(playing = false))
        }
    }

    /** Coil usa el cliente que firma las portadas del servidor. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { graph.mediaHttp })) }
        .crossfade(true)
        .build()
}
