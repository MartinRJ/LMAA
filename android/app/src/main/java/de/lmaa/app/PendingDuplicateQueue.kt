package de.lmaa.app

internal data class PendingDuplicateEntry(
    val canonicalUrl: String,
    val briefingId: Long,
)

internal data class PendingDuplicateQueueState(
    val items: List<PendingDuplicateEntry> = emptyList(),
) {
    val head: PendingDuplicateEntry?
        get() = items.firstOrNull()

    val isEmpty: Boolean
        get() = items.isEmpty()

    fun enqueue(canonicalUrl: String, briefingId: Long): PendingDuplicateQueueState {
        val normalized = canonicalUrl.trim()
        if (normalized.isEmpty()) return this
        return copy(items = items + PendingDuplicateEntry(normalized, briefingId))
    }

    fun pop(): PendingDuplicateQueueState {
        if (items.isEmpty()) return this
        return copy(items = items.drop(1))
    }

    fun encode(): List<String> = items.map { "${it.briefingId}\n${it.canonicalUrl}" }

    companion object {
        fun restore(encoded: List<String>?): PendingDuplicateQueueState {
            val restored = encoded.orEmpty().mapNotNull { raw ->
                val separator = raw.indexOf('\n')
                if (separator <= 0) return@mapNotNull null
                val briefingId = raw.substring(0, separator).toLongOrNull() ?: return@mapNotNull null
                val canonicalUrl = raw.substring(separator + 1).trim()
                if (canonicalUrl.isEmpty()) null else PendingDuplicateEntry(canonicalUrl, briefingId)
            }
            return PendingDuplicateQueueState(restored)
        }
    }
}
