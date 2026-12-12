package dev.jotnar.skald.data.music

/** Lee letras .lrc ("[01:23.45] texto") o texto plano (cada línea, sin tiempos). */
object Lrc {
    private val stamp = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val tag = Regex("""^\[[a-zA-Z]+:.*]$""")

    fun parse(text: String): Lyrics? {
        val raw = text.removePrefix("\uFEFF").lines()
        val timed = mutableListOf<LyricLine>()
        for (line in raw) {
            val stamps = stamp.findAll(line).toList()
            if (stamps.isEmpty()) continue
            val words = line.substring(stamps.last().range.last + 1).trim()
            for (m in stamps) {
                val (mm, ss, frac) = m.destructured
                val ms = frac.takeIf { it.isNotEmpty() }?.padEnd(3, '0')?.take(3)?.toLong() ?: 0L
                timed += LyricLine(mm.toLong() * 60_000 + ss.toLong() * 1000 + ms, words)
            }
        }
        if (timed.isNotEmpty()) return Lyrics(true, timed.sortedBy { it.startMs })
        val plain = raw.map { it.trim() }.filterNot { tag.matches(it) }.dropWhile { it.isEmpty() }.dropLastWhile { it.isEmpty() }
        return if (plain.isEmpty()) null else Lyrics(false, plain.map { LyricLine(null, it) })
    }
}
