package dev.jotnar.skald.data.history

import dev.jotnar.skald.data.history.PositionMark.Kind
import org.junit.Assert.assertEquals
import org.junit.Test

class PositionHistoryTest {
    private fun m(sec: Double, kind: Kind, at: Long, to: Double? = null) = PositionMark(sec, kind, at, to)

    @Test fun newestFirstAndCapped() {
        var list = emptyList<PositionMark>()
        repeat(25) { list = PositionHistory.add(list, m(it * 100.0, Kind.Jump, it * 1_000_000L)) }
        assertEquals(PositionHistory.MAX, list.size)
        assertEquals(2400.0, list.first().sec, 0.0)
    }

    @Test fun samePlaceSoonReplacesButSleepWinsOverItsPause() {
        val sleep = m(500.0, Kind.Sleep, 1_000)
        val list = PositionHistory.add(listOf(sleep), m(501.0, Kind.Pause, 1_200))
        assertEquals(listOf(sleep), list)
        val paused = PositionHistory.add(listOf(m(500.0, Kind.Pause, 1_000)), m(505.0, Kind.Pause, 30_000))
        assertEquals(1, paused.size)
        assertEquals(505.0, paused.first().sec, 0.0)
        // Lejos en el libro: son dos marcas distintas.
        assertEquals(2, PositionHistory.add(paused, m(900.0, Kind.Pause, 31_000)).size)
    }
}
