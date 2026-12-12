package dev.jotnar.skald.core.net

import dev.jotnar.skald.data.music.SubsonicMusicSource
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Añade la autenticación Subsonic (token + salt nuevos en cada petición) a las peticiones de portadas
 * y audio del servidor conectado. Así las URLs guardadas en la cola o en la caché de imágenes nunca
 * llevan credenciales.
 */
class SubsonicMediaAuth(private val current: () -> SubsonicMusicSource?) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val signed = current()?.authorize(request.url) ?: return chain.proceed(request)
        return chain.proceed(request.newBuilder().url(signed).build())
    }
}
