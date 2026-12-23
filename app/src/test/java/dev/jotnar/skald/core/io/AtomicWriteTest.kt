package dev.jotnar.skald.core.io

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AtomicWriteTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun replacesAndLeavesNoTemporaries() {
        val f = tmp.root.resolve("sub/state.json")
        f.writeAtomic("one")
        f.writeAtomic("two")
        assertEquals("two", f.readText())
        assertEquals(listOf("state.json"), f.parentFile!!.list()!!.toList())
    }
}
