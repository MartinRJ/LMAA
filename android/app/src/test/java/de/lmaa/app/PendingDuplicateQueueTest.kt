package de.lmaa.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingDuplicateQueueTest {
    private val urlA = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
    private val urlB = "https://www.youtube.com/watch?v=Rq5iOD-mcEI"

    @Test
    fun `enqueue preserves FIFO order and ignores blank URLs`() {
        val queue = PendingDuplicateQueueState()
            .enqueue("  $urlA  ", 10L)
            .enqueue("   ", 11L)
            .enqueue(urlB, 12L)

        assertEquals(
            listOf(
                PendingDuplicateEntry(urlA, 10L),
                PendingDuplicateEntry(urlB, 12L),
            ),
            queue.items,
        )
        assertEquals(PendingDuplicateEntry(urlA, 10L), queue.head)
    }

    @Test
    fun `pop advances FIFO head across all dialog exits and is safe when empty`() {
        val queue = PendingDuplicateQueueState()
            .enqueue(urlA, 10L)
            .enqueue(urlB, 12L)

        val afterFirstPop = queue.pop()
        assertEquals(listOf(PendingDuplicateEntry(urlB, 12L)), afterFirstPop.items)
        assertEquals(PendingDuplicateEntry(urlB, 12L), afterFirstPop.head)

        val afterSecondPop = afterFirstPop.pop()
        assertTrue(afterSecondPop.isEmpty)
        assertNull(afterSecondPop.head)

        val afterThirdPop = afterSecondPop.pop()
        assertTrue(afterThirdPop.isEmpty)
        assertEquals(afterSecondPop, afterThirdPop)
    }

    @Test
    fun `encode and restore roundtrip preserves queue and ignores malformed rows`() {
        val original = PendingDuplicateQueueState()
            .enqueue(urlA, 10L)
            .enqueue(urlB, 12L)

        assertEquals(original, PendingDuplicateQueueState.restore(original.encode()))

        val filtered = PendingDuplicateQueueState.restore(
            listOf("bad", "\n$urlA", "abc\n$urlA", "5\n   ", "7\n  $urlA  "),
        )
        assertEquals(listOf(PendingDuplicateEntry(urlA, 7L)), filtered.items)
        assertTrue(PendingDuplicateQueueState.restore(null).isEmpty)
    }
}
