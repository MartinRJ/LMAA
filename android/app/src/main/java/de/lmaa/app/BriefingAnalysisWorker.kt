package de.lmaa.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import de.lmaa.app.history.AnalysisJobRepository
import de.lmaa.app.history.AnalysisJobStatus
import de.lmaa.app.history.BriefingHistoryRepository
import de.lmaa.app.history.LmaaDatabase
import de.lmaa.app.history.ProviderUsageRepository
import de.lmaa.app.secrets.ProviderSecretStore
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal class BriefingAnalysisWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val jobId = inputData.getString(INPUT_JOB_ID)?.let(::parseUuid)
            ?: return Result.failure()
        val database = LmaaDatabase.getInstance(applicationContext)
        val jobs = AnalysisJobRepository(database.analysisJobDao())
        val job = jobs.find(jobId) ?: return Result.failure()
        when (job.status) {
            AnalysisJobStatus.SUCCEEDED -> return job.briefingId
                ?.let { Result.success(outputData(it)) }
                ?: Result.failure()
            AnalysisJobStatus.FAILED,
            AnalysisJobStatus.CANCELLED,
            -> return Result.success()
            AnalysisJobStatus.ENQUEUED,
            AnalysisJobStatus.RUNNING,
            -> Unit
        }

        try {
            val foregroundStages = ForegroundStageDeduplicator()
            suspend fun updateForegroundStage(stage: AnalysisStage) {
                foregroundStages.updateIfChanged(stage) {
                    trySetForegroundBestEffort(jobId, it)
                }
            }
            updateForegroundStage(AnalysisStage.TRANSCRIPT)
            val store = try {
                ProviderSecretStore.getInstance(applicationContext)
            } catch (_: Exception) {
                jobs.markFailed(jobId, "SECRET_STORE_ERROR")
                return Result.success()
            }
            val providerStatus = store.status.first()
            if (!providerStatus.hasOpenAiKey) {
                jobs.markFailed(jobId, "OPENAI_KEY_MISSING")
                return Result.success()
            }

            val usageRepository = ProviderUsageRepository(database.providerUsageDao())
            val rapidApiConfiguration = RapidApiSettingsRepository
                .getInstance(applicationContext)
                .state
                .first()
            val rapidApiProvider = if (providerStatus.hasRapidApiKey) {
                object : TranscriptProvider {
                    override suspend fun fetch(
                        videoId: String,
                        preferredLanguages: List<String>,
                    ): TranscriptFetchResult = store.useRapidApiKey { apiKey ->
                        RapidApiTranscriptProvider(
                            apiKey = apiKey,
                            profile = rapidApiConfiguration.profile,
                            onRequestFinished = usageRepository::recordRapidApiAttempt,
                        ).fetch(videoId, preferredLanguages)
                    }
                }
            } else {
                null
            }
            val transcriptResolver = TranscriptFallbackResolver(
                primary = LocalTranscriptProvider(applicationContext),
                fallback = rapidApiProvider,
            )
            val configuredTranscriptProvider = object : TranscriptProvider {
                override suspend fun fetch(
                    videoId: String,
                    preferredLanguages: List<String>,
                ): TranscriptFetchResult = transcriptResolver.fetch(
                    videoId = videoId,
                    preferredLanguages = preferredLanguages,
                    routingMode = rapidApiConfiguration.routingMode,
                )
            }

            val pipeline = BriefingPipeline(
                transcriptProvider = configuredTranscriptProvider,
                metadataProvider = YoutubeOEmbedMetadataProvider(),
                briefingCreator = BriefingService(OpenAiBriefingTextGenerator(store)),
            )
            return when (
                val result = pipeline.analyze(job.canonicalUrl, job.style) { stage ->
                    updateForegroundStage(stage)
                    check(jobs.markRunning(jobId, stage)) { "Analyseauftrag wurde abgebrochen" }
                }
            ) {
                is AnalysisResult.Success -> {
                    updateForegroundStage(AnalysisStage.PERSISTING)
                    check(jobs.markRunning(jobId, AnalysisStage.PERSISTING)) {
                        "Analyseauftrag wurde abgebrochen"
                    }
                    val briefing = BriefingHistoryRepository(database.briefingDao())
                        .saveForJob(jobId, result.analysis)
                    Result.success(outputData(briefing.briefingId))
                }
                is AnalysisResult.Failure -> {
                    jobs.markFailed(jobId, result.code)
                    Result.success()
                }
            }
        } catch (exception: CancellationException) {
            withContext(NonCancellable) { jobs.markEnqueuedIfRunning(jobId) }
            throw exception
        } catch (_: Exception) {
            jobs.markFailed(jobId, "BRIEFING_PIPELINE_ERROR")
            return Result.success()
        }
    }

    private fun parseUuid(value: String): UUID? = try {
        UUID.fromString(value)
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun outputData(briefingId: Long): Data = Data.Builder()
        .putLong(OUTPUT_BRIEFING_ID, briefingId)
        .build()

    private suspend fun trySetForegroundBestEffort(jobId: UUID, stage: AnalysisStage) {
        runBestEffortForeground {
            setForeground(foregroundInfo(jobId, stage))
        }
    }

    private fun foregroundInfo(jobId: UUID, stage: AnalysisStage) =
        applicationContext.workNotification(jobId, applicationContext.getString(stage.messageResource))

    companion object {
        internal const val INPUT_JOB_ID = "analysis_job_id"
        internal const val OUTPUT_BRIEFING_ID = "briefing_id"
    }
}

private const val NOTIFICATION_CHANNEL_ID = "lmaa-analysis"

internal fun shouldUpdateForegroundStage(
    lastStage: AnalysisStage?,
    nextStage: AnalysisStage,
): Boolean = lastStage != nextStage

internal class ForegroundStageDeduplicator(
    private var lastStage: AnalysisStage? = null,
) {
    suspend fun updateIfChanged(
        stage: AnalysisStage,
        update: suspend (AnalysisStage) -> Unit,
    ): Boolean {
        if (!shouldUpdateForegroundStage(lastStage, stage)) return false
        update(stage)
        lastStage = stage
        return true
    }
}

internal suspend fun runBestEffortForeground(block: suspend () -> Unit) {
    try {
        block()
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: IllegalStateException) {
        // Android 12+ (API 31-36): ForegroundServiceStartNotAllowedException inherits from
        // IllegalStateException. Continue background execution instead of aborting the job.
    }
}

internal data class ResumeActivityIntentSpec(
    val action: String,
    val flags: Int,
)

internal fun resumeMainActivityIntentSpec(): ResumeActivityIntentSpec = ResumeActivityIntentSpec(
    action = Intent.ACTION_MAIN,
    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
        Intent.FLAG_ACTIVITY_SINGLE_TOP or
        Intent.FLAG_ACTIVITY_CLEAR_TOP,
)

internal fun createResumeMainActivityIntent(context: Context): Intent {
    val spec = resumeMainActivityIntentSpec()
    return Intent(context.applicationContext, MainActivity::class.java).apply {
        action = spec.action
        addFlags(spec.flags)
    }
}

internal fun Context.workNotification(jobId: UUID, status: String): ForegroundInfo {
    val notificationManager = applicationContext.getSystemService(NotificationManager::class.java)
    notificationManager.createNotificationChannel(
        NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            applicationContext.getString(R.string.analysis_notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        ),
    )
    val notificationId = WorkNotificationIds.notificationId(jobId)
    val openApp = PendingIntent.getActivity(
        applicationContext,
        WorkNotificationIds.requestCode(jobId),
        createResumeMainActivityIntent(applicationContext),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(applicationContext, NOTIFICATION_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_lmaa_notification)
        .setContentTitle(applicationContext.getString(R.string.analysis_notification_title))
        .setContentText(status)
        .setContentIntent(openApp)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .build()
    return ForegroundInfo(
        notificationId,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
    )
}

private val AnalysisStage.messageResource: Int
    get() = when (this) {
        AnalysisStage.TRANSCRIPT -> R.string.analysis_transcript
        AnalysisStage.METADATA -> R.string.analysis_metadata
        AnalysisStage.BRIEFING -> R.string.analysis_briefing
        AnalysisStage.PERSISTING -> R.string.analysis_persisting
    }

internal interface AnalysisWorkEnqueuer {
    suspend fun enqueueUniqueKeep(uniqueName: String, jobId: UUID)
    suspend fun cancelUnique(uniqueName: String)
}

internal class WorkManagerAnalysisEnqueuer(
    private val workManager: WorkManager,
    private val constraints: Constraints = AnalysisWorkScheduler.DEFAULT_CONSTRAINTS,
) : AnalysisWorkEnqueuer {
    override suspend fun enqueueUniqueKeep(uniqueName: String, jobId: UUID) {
        workManager.enqueueUniqueWork(
            uniqueName,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequest.Builder(BriefingAnalysisWorker::class.java)
                .setInputData(
                    Data.Builder()
                        .putString(BriefingAnalysisWorker.INPUT_JOB_ID, jobId.toString())
                        .build(),
                )
                .setConstraints(constraints)
                .addTag(AnalysisWorkScheduler.WORK_TAG)
                .build(),
        ).await()
    }

    override suspend fun cancelUnique(uniqueName: String) {
        workManager.cancelUniqueWork(uniqueName).await()
    }
}

internal class AnalysisWorkScheduler internal constructor(
    private val enqueuer: AnalysisWorkEnqueuer,
) {
    constructor(
        context: Context,
        workManager: WorkManager = WorkManager.getInstance(context.applicationContext),
        constraints: Constraints = DEFAULT_CONSTRAINTS,
    ) : this(WorkManagerAnalysisEnqueuer(workManager, constraints))

    suspend fun enqueue(jobId: UUID) {
        enqueuer.enqueueUniqueKeep(uniqueName(jobId), jobId)
    }

    suspend fun reconcile(repository: AnalysisJobRepository) {
        repository.findRecoverable().forEach { candidate ->
            // Re-verify immediately before enqueueing so a concurrent cancel() cannot be undone.
            val fresh = repository.find(candidate.jobId)
            if (fresh?.status == AnalysisJobStatus.ENQUEUED || fresh?.status == AnalysisJobStatus.RUNNING) {
                enqueue(candidate.jobId)
            }
        }
    }

    suspend fun cancel(repository: AnalysisJobRepository, jobId: UUID) {
        repository.cancel(jobId)
        enqueuer.cancelUnique(uniqueName(jobId))
    }

    companion object {
        internal const val WORK_TAG = "lmaa-analysis"
        internal val DEFAULT_CONSTRAINTS: Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        internal fun uniqueName(jobId: UUID): String = "lmaa-analysis-$jobId"
    }
}
