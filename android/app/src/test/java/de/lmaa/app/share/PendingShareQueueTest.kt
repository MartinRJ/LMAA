package de.lmaa.app.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingShareQueueTest {
    private val urlA = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
    private val urlB = "https://www.youtube.com/watch?v=Rq5iOD-mcEI"
    private val urlC = "https://www.youtube.com/watch?v=ABCDEFGHIJK"

    @Test
    fun `enqueue preserves FIFO order and monotonic sequences`() {
        val queue = PendingShareQueueState()
            .enqueue("  $urlA  ")
            .enqueue(urlB)

        assertEquals(
            listOf(
                IncomingShare(sequence = 1L, text = urlA),
                IncomingShare(sequence = 2L, text = urlB),
            ),
            queue.items,
        )
        assertEquals(IncomingShare(sequence = 1L, text = urlA), queue.head)
        assertEquals(2L, queue.nextSequence)
        assertEquals(2L, queue.latestEnqueuedSequence)
    }

    @Test
    fun `enqueue ignores blank strings without advancing sequence`() {
        val initial = PendingShareQueueState()
        val afterBlank = initial.enqueue("   \n\t ")

        assertEquals(initial, afterBlank)
        assertEquals(0L, afterBlank.nextSequence)
        assertEquals(0L, afterBlank.latestEnqueuedSequence)
        assertTrue(afterBlank.isEmpty)
        assertNull(afterBlank.head)
    }

    @Test
    fun `consume removes only matching sequence and is idempotent`() {
        val queue = PendingShareQueueState()
            .enqueue(urlA)
            .enqueue(urlB)

        val afterConsume1 = queue.consume(1L)
        assertEquals(listOf(IncomingShare(sequence = 2L, text = urlB)), afterConsume1.items)
        assertEquals(IncomingShare(sequence = 2L, text = urlB), afterConsume1.head)
        assertEquals(2L, afterConsume1.latestEnqueuedSequence)

        assertEquals(afterConsume1, afterConsume1.consume(1L))
        assertEquals(afterConsume1, afterConsume1.consume(99L))
    }

    @Test
    fun `restore roundtrips multiple shares and preserves nextSequence`() {
        val original = PendingShareQueueState()
            .enqueue(urlA)
            .enqueue(urlB)
            .consume(1L)
            .enqueue(urlC)

        val restored = PendingShareQueueState.restore(
            texts = original.savedTexts(),
            sequences = original.savedSequences(),
            nextSequence = original.nextSequence,
            latestEnqueuedSequence = original.latestEnqueuedSequence,
        )

        assertEquals(original, restored)
        val next = restored.enqueue(urlA)
        assertEquals(original.nextSequence + 1L, next.items.last().sequence)
        assertEquals(original.nextSequence + 1L, next.latestEnqueuedSequence)
    }

    @Test
    fun `restore guarantees unique positive sequences for null, truncated, zero or duplicate arrays`() {
        val restored = PendingShareQueueState.restore(
            texts = listOf("  u1  ", "   ", "u2", "u3"),
            sequences = longArrayOf(2L, 0L, 2L),
            nextSequence = 1L,
        )

        assertEquals(listOf("u1", "u2", "u3"), restored.items.map { it.text })
        assertTrue(restored.items.all { it.sequence > 0L })
        assertEquals(3, restored.items.map { it.sequence }.distinct().size)
        assertTrue(restored.nextSequence >= restored.items.maxOf { it.sequence })

        val fromNullSequences = PendingShareQueueState.restore(
            texts = listOf("a", "b"),
            sequences = null,
            nextSequence = 0L,
            latestEnqueuedSequence = 99L,
        )
        assertEquals(listOf(1L, 2L), fromNullSequences.items.map { it.sequence })
        assertEquals(99L, fromNullSequences.nextSequence)
        assertEquals(99L, fromNullSequences.latestEnqueuedSequence)
    }
}
