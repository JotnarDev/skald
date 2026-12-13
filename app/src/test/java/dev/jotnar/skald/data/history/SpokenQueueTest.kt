package dev.jotnar.skald.data.history

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class SpokenQueueTest {
    private fun ref(id: String, ep: String? = null) = SpokenRef(id, ep, "T $id", "A")
    private fun queue() = SpokenQueue(File.createTempFile("spoken", ".json").apply { delete() }, Json, CoroutineScope(Dispatchers.Unconfined))

    @Test fun playNextGoesFirstAndAddGoesLast() {
        val q = queue()
        q.add(ref("a"), next = false); q.add(ref("b"), next = false); q.add(ref("c"), next = true)
        assertEquals(listOf("c", "a", "b"), q.state.value.upNext.map { it.itemId })
        // Añadir otra vez lo mueve, no lo duplica.
        q.add(ref("b"), next = true)
        assertEquals(listOf("b", "c", "a"), q.state.value.upNext.map { it.itemId })
    }

    @Test fun whatPlaysLeavesUpNextAndIsNotAddedAgain() {
        val q = queue()
        q.add(ref("p", "e1"), next = false); q.add(ref("p", "e2"), next = false)
        q.setNow(ref("p", "e1"))
        assertEquals(listOf("e2"), q.state.value.upNext.map { it.episodeId })
        q.add(ref("p", "e1"), next = true)
        assertEquals(listOf("e2"), q.state.value.upNext.map { it.episodeId })
    }

    @Test fun takeNextAndMove() {
        val q = queue()
        listOf("a", "b", "c").forEach { q.add(ref(it), next = false) }
        q.move(0, 2)
        assertEquals(listOf("b", "c", "a"), q.state.value.upNext.map { it.itemId })
        assertEquals("b", q.takeNext()?.itemId)
        q.remove(ref("c").key); q.remove(ref("a").key)
        assertNull(q.takeNext())
    }
}
