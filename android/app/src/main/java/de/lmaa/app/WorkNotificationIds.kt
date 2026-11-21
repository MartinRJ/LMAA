package de.lmaa.app

import java.util.UUID

internal object WorkNotificationIds {
    fun notificationId(jobId: UUID): Int {
        val masked = jobId.hashCode() and Int.MAX_VALUE
        return if (masked == 0) 1 else masked
    }

    fun requestCode(jobId: UUID): Int = notificationId(jobId)
}
