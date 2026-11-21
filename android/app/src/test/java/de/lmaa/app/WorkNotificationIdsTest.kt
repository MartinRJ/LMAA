package de.lmaa.app

import android.content.Intent
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkNotificationIdsTest {
    @Test
    fun `notificationId is never zero or negative even for degenerate UUIDs`() {
        val minIntHashUuid = UUID(0L, 1L shl 31)
        assertEquals(Int.MIN_VALUE, minIntHashUuid.hashCode())

        val degenerateUuids = listOf(
            UUID(0L, 0L),
            UUID(0L, Int.MIN_VALUE.toLong()),
            UUID(Long.MIN_VALUE, 0L),
            minIntHashUuid,
        )

        val allUuids = degenerateUuids + List(100) { UUID.randomUUID() }
        allUuids.forEach { uuid ->
            val first = WorkNotificationIds.notificationId(uuid)
            val second = WorkNotificationIds.notificationId(uuid)
            assertTrue("Expected positive notificationId for $uuid, got $first", first in 1..Int.MAX_VALUE)
            assertEquals(first, second)
            assertEquals(first, WorkNotificationIds.requestCode(uuid))
        }
    }

    @Test
    fun `resumeMainActivityIntentSpec uses ACTION_MAIN and single-task resume flags`() {
        val spec = resumeMainActivityIntentSpec()

        assertEquals(Intent.ACTION_MAIN, spec.action)
        assertTrue(spec.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(spec.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        assertTrue(spec.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
    }
}
