package de.lmaa.app

import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Constraints
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import de.lmaa.app.history.AnalysisJobRepository
import de.lmaa.app.history.AnalysisJobStatus
import de.lmaa.app.history.LmaaDatabase
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AnalysisWorkSchedulerInstrumentedTest {
    private lateinit var context: Context
    private lateinit var workManager: WorkManager
    private val databaseName = "lmaa-work-scheduler-instrumented-test.db"
    private val unmetConstraints = Constraints.Builder()
        .setRequiresCharging(true)
        .setRequiresDeviceIdle(true)
        .build()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        check(context.packageName == "de.lmaa.app.testbed") {
            "Instrumentierungstest darf nur gegen de.lmaa.app.testbed laufen"
        }
        workManager = WorkManager.getInstance(context)
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun enqueueUsesKeepPolicy_andDoesNotReplaceExistingWork() = runBlocking {
        val scheduler = AnalysisWorkScheduler(
            context = context,
            workManager = workManager,
            constraints = unmetConstraints,
        )
        val jobA = UUID.randomUUID()
        val uniqueName = AnalysisWorkScheduler.uniqueName(jobA)
        try {
            scheduler.enqueue(jobA)
            val firstInfos = workManager.getWorkInfosForUniqueWorkFlow(uniqueName).first()
            assertEquals(1, firstInfos.size)
            assertEquals(WorkInfo.State.ENQUEUED, firstInfos.single().state)
            val originalWorkId = firstInfos.single().id

            scheduler.enqueue(jobA)
            val secondInfos = workManager.getWorkInfosForUniqueWorkFlow(uniqueName).first()
            assertEquals(1, secondInfos.size)
            assertEquals(WorkInfo.State.ENQUEUED, secondInfos.single().state)
            assertEquals(originalWorkId, secondInfos.single().id)
        } finally {
            workManager.cancelUniqueWork(uniqueName).await()
        }
        Unit
    }

    @Test
    fun reconcileEnqueuesMultipleJobs_andSkipsCancelledJob() = runBlocking {
        val database = openDatabase()
        val scheduler = AnalysisWorkScheduler(
            context = context,
            workManager = workManager,
            constraints = unmetConstraints,
        )
        val createdIds = mutableListOf<UUID>()
        try {
            var now = 1_000L
            val repo = AnalysisJobRepository(database.analysisJobDao()) { ++now }
            val jobA = repo.create("https://www.youtube.com/watch?v=Rq5iOD-mcEI")
            val jobB = repo.create("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
            createdIds += listOf(jobA.jobId, jobB.jobId)

            scheduler.cancel(repo, jobA.jobId)
            scheduler.reconcile(repo)

            val infosA = workManager.getWorkInfosForUniqueWorkFlow(
                AnalysisWorkScheduler.uniqueName(jobA.jobId),
            ).first()
            val infosB = workManager.getWorkInfosForUniqueWorkFlow(
                AnalysisWorkScheduler.uniqueName(jobB.jobId),
            ).first()

            assertEquals(AnalysisJobStatus.CANCELLED, repo.find(jobA.jobId)?.status)
            assertTrue(infosA.all { it.state == WorkInfo.State.CANCELLED })
            assertEquals(1, infosB.size)
            assertEquals(WorkInfo.State.ENQUEUED, infosB.single().state)
        } finally {
            createdIds.forEach { id ->
                workManager.cancelUniqueWork(AnalysisWorkScheduler.uniqueName(id)).await()
            }
            database.close()
        }
        Unit
    }

    @Test
    fun cancelTargetsOnlySpecificJobId() = runBlocking {
        val database = openDatabase()
        val scheduler = AnalysisWorkScheduler(
            context = context,
            workManager = workManager,
            constraints = unmetConstraints,
        )
        val createdIds = mutableListOf<UUID>()
        try {
            var now = 1_000L
            val repo = AnalysisJobRepository(database.analysisJobDao()) { ++now }
            val jobA = repo.create("https://www.youtube.com/watch?v=Rq5iOD-mcEI")
            val jobB = repo.create("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
            createdIds += listOf(jobA.jobId, jobB.jobId)

            scheduler.enqueue(jobA.jobId)
            scheduler.enqueue(jobB.jobId)
            scheduler.cancel(repo, jobA.jobId)

            val infosA = workManager.getWorkInfosForUniqueWorkFlow(
                AnalysisWorkScheduler.uniqueName(jobA.jobId),
            ).first()
            val infosB = workManager.getWorkInfosForUniqueWorkFlow(
                AnalysisWorkScheduler.uniqueName(jobB.jobId),
            ).first()

            assertEquals(AnalysisJobStatus.CANCELLED, repo.find(jobA.jobId)?.status)
            assertEquals(AnalysisJobStatus.ENQUEUED, repo.find(jobB.jobId)?.status)
            assertTrue(infosA.any { it.state == WorkInfo.State.CANCELLED })
            assertEquals(1, infosB.size)
            assertEquals(WorkInfo.State.ENQUEUED, infosB.single().state)
        } finally {
            createdIds.forEach { id ->
                workManager.cancelUniqueWork(AnalysisWorkScheduler.uniqueName(id)).await()
            }
            database.close()
        }
        Unit
    }

    @Test
    fun workNotificationUsesNonZeroId_andResumeFlags() {
        val info = context.workNotification(UUID(0L, 0L), "Test")
        assertNotEquals(0, info.notificationId)
        assertTrue(info.notificationId > 0)

        val resumeIntent = createResumeMainActivityIntent(context)
        assertEquals(Intent.ACTION_MAIN, resumeIntent.action)
        assertTrue(resumeIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(resumeIntent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        assertTrue(resumeIntent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
    }

    private fun openDatabase(): LmaaDatabase = Room.databaseBuilder(
        context,
        LmaaDatabase::class.java,
        databaseName,
    ).build()
}
