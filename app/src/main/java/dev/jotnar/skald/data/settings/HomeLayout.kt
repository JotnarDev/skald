package dev.jotnar.skald.data.settings

/** Las secciones de Inicio (teléfono y tablet), en el orden de partida. */
enum class HomeSection { MostPlayed, Continue, Replay, Mixes, Discover, Because, Added, Books, Episodes }

/** Orden de las secciones de Inicio y cuáles no se ven. */
data class HomeLayout(val order: List<HomeSection> = HomeSection.entries, val hidden: Set<HomeSection> = setOf(HomeSection.MostPlayed)) {
    val visible get() = order.filterNot { it in hidden }

    fun move(section: HomeSection, to: Int) = copy(order = order.toMutableList().apply { remove(section); add(to.coerceIn(0, size), section) })

    fun show(section: HomeSection, on: Boolean) = copy(hidden = if (on) hidden - section else hidden + section)

    fun encode() = order.joinToString(",") { if (it in hidden) "-${it.name}" else it.name }

    companion object {
        /**
         * Lee lo de [encode] (un "-" delante = oculta). Una sección que aún no existía cuando se guardó
         * entra detrás de la que la precede de partida, con su visibilidad de partida.
         */
        fun decode(saved: String?): HomeLayout {
            val base = HomeLayout()
            val order = mutableListOf<HomeSection>()
            val hidden = mutableSetOf<HomeSection>()
            saved.orEmpty().split(",").forEach { token ->
                val s = HomeSection.entries.firstOrNull { it.name == token.removePrefix("-") } ?: return@forEach
                if (s in order) return@forEach
                order += s
                if (token.startsWith("-")) hidden += s
            }
            if (order.isEmpty()) return base
            HomeSection.entries.filterNot { it in order }.forEach { s ->
                val before = HomeSection.entries.take(s.ordinal).lastOrNull { it in order }
                order.add(before?.let { order.indexOf(it) + 1 } ?: 0, s)
                if (s in base.hidden) hidden += s
            }
            return HomeLayout(order, hidden)
        }
    }
}
