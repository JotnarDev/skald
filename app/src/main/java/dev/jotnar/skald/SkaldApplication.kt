package dev.jotnar.skald

import android.app.Application

/** Punto de entrada: crea el grafo de dependencias (DI manual, ver docs/ARCHITECTURE.md §2). */
class SkaldApplication : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}
