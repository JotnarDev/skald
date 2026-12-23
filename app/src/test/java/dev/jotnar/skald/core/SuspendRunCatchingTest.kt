package dev.jotnar.skald.core

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuspendRunCatchingTest {
    @Test fun keepsOrdinaryFailures() {
        assertEquals(1, suspendRunCatching { 1 }.getOrNull())
        assertTrue(suspendRunCatching { error("no") }.isFailure)
    }

    @Test(expected = CancellationException::class) fun lettingCancellationThrough() {
        suspendRunCatching { throw CancellationException() }
    }
}
