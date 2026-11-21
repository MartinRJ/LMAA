package de.lmaa.app.share

internal data class IncomingShare(
    val sequence: Long,
    val text: String,
)

internal data class PendingShareQueueState(
    val nextSequence: Long = 0L,
    val items: List<IncomingShare> = emptyList(),
    val latestEnqueuedSequence: Long = 0L,
) {
    val head: IncomingShare?
        get() = items.firstOrNull()

    val isEmpty: Boolean
        get() = items.isEmpty()

    fun enqueue(rawText: String): PendingShareQueueState {
        val normalized = rawText.trim()
        if (normalized.isEmpty()) return this
        val next = nextSequence + 1L
        return copy(
            nextSequence = next,
            items = items + IncomingShare(sequence = next, text = normalized),
            latestEnqueuedSequence = next,
        )
    }

    fun consume(sequence: Long): PendingShareQueueState {
        if (items.none { it.sequence == sequence }) return this
        return copy(items = items.filterNot { it.sequence == sequence })
    }

    fun savedTexts(): ArrayList<String> = ArrayList(items.map { it.text })

    fun savedSequences(): LongArray = items.map { it.sequence }.toLongArray()

    companion object {
        fun restore(
            texts: List<String>?,
            sequences: LongArray?,
            nextSequence: Long,
            latestEnqueuedSequence: Long = 0L,
        ): PendingShareQueueState {
            val used = HashSet<Long>()
            var fallbackSequence = 0L
            val restored = buildList {
                texts.orEmpty().forEachIndexed { index, raw ->
                    val trimmed = raw.trim()
                    if (trimmed.isEmpty()) return@forEachIndexed
                    val fromSaved = sequences?.getOrNull(index)
                        ?.takeIf { it > 0L && used.add(it) }
                    val seq = if (fromSaved != null) {
                        fromSaved
                    } else {
                        do {
                            fallbackSequence += 1L
                        } while (!used.add(fallbackSequence))
                        fallbackSequence
                    }
                    add(IncomingShare(sequence = seq, text = trimmed))
                }
            }
            val safeLatest = latestEnqueuedSequence.coerceAtLeast(0L)
            val effectiveNext = maxOf(
                nextSequence.coerceAtLeast(0L),
                restored.maxOfOrNull { it.sequence } ?: 0L,
                safeLatest,
            )
            return PendingShareQueueState(
                nextSequence = effectiveNext,
                items = restored,
                latestEnqueuedSequence = safeLatest.coerceAtMost(effectiveNext),
            )
        }
    }
}
