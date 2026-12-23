package dev.jotnar.skald.core

import kotlin.coroutines.cancellation.CancellationException

/**
 * Como runCatching, pero una corrutina cancelada (al salir de una pantalla) se sigue cancelando en lugar de
 * continuar como si hubiera fallado la red. Para todo bloque que pueda suspender.
 */
inline fun <T> suspendRunCatching(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
