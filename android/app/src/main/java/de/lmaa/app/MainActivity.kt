package de.lmaa.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.lmaa.app.secrets.ProviderSecretStore
import de.lmaa.app.share.IncomingShare
import de.lmaa.app.share.PendingShareQueueState
import de.lmaa.app.history.AnalysisJob
import de.lmaa.app.history.AnalysisJobRepository
import de.lmaa.app.history.AnalysisJobStatus
import de.lmaa.app.history.BriefingHistoryItem
import de.lmaa.app.history.BriefingHistoryRepository
import de.lmaa.app.history.BriefingStyle
import de.lmaa.app.history.BriefingStyleRepository
import de.lmaa.app.history.LmaaDatabase
import de.lmaa.app.history.ProviderUsageRepository
import de.lmaa.app.history.StoredBriefing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val STATE_PENDING_SHARE_TEXTS = "pendingShareTexts"
private const val STATE_PENDING_SHARE_SEQUENCES = "pendingShareSequences"
private const val STATE_PENDING_SHARE_NEXT_SEQUENCE = "pendingShareNextSequence"
private const val STATE_PENDING_SHARE_LATEST_ENQUEUED = "pendingShareLatestEnqueued"

class MainActivity : ComponentActivity() {
    private val pendingShares = mutableStateOf(PendingShareQueueState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            acceptShareIntent(intent)
        } else {
            pendingShares.value = PendingShareQueueState.restore(
                texts = savedInstanceState.getStringArrayList(STATE_PENDING_SHARE_TEXTS),
                sequences = savedInstanceState.getLongArray(STATE_PENDING_SHARE_SEQUENCES),
                nextSequence = savedInstanceState.getLong(STATE_PENDING_SHARE_NEXT_SEQUENCE, 0L),
                latestEnqueuedSequence = savedInstanceState.getLong(
                    STATE_PENDING_SHARE_LATEST_ENQUEUED,
                    0L,
                ),
            )
        }
        setContent {
            LmaaTheme {
                val context = LocalContext.current.applicationContext
                var secretStoreState by remember {
                    mutableStateOf<SecretStoreUiState>(SecretStoreUiState.Loading)
                }
                LaunchedEffect(context) {
                    secretStoreState = try {
                        SecretStoreUiState.Ready(
                            withContext(Dispatchers.IO) {
                                ProviderSecretStore.getInstance(context)
                            },
                        )
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        SecretStoreUiState.Error
                    }
                }
                val database = remember(context) { LmaaDatabase.getInstance(context) }
                val styleRepository = remember(database) {
                    BriefingStyleRepository(database.briefingStyleDao())
                }
                val usageRepository = remember(database) {
                    ProviderUsageRepository(database.providerUsageDao())
                }
                val rapidApiSettingsRepository = remember(context) {
                    RapidApiSettingsRepository.getInstance(context)
                }
                LaunchedEffect(styleRepository, usageRepository) {
                    styleRepository.ensureDefault()
                    usageRepository.ensureDevelopmentBaseline()
                }
                LmaaApp(
                    historyRepository = remember(database) {
                        BriefingHistoryRepository(database.briefingDao())
                    },
                    analysisJobRepository = remember(database) {
                        AnalysisJobRepository(database.analysisJobDao())
                    },
                    workScheduler = remember(context) { AnalysisWorkScheduler(context) },
                    styleRepository = styleRepository,
                    usageRepository = usageRepository,
                    rapidApiSettingsRepository = rapidApiSettingsRepository,
                    secretStoreState = secretStoreState,
                    pendingShares = pendingShares,
                    onShareConsumed = { sequence ->
                        pendingShares.value = pendingShares.value.consume(sequence)
                    },
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        val queue = pendingShares.value
        if (!queue.isEmpty || queue.nextSequence > 0L) {
            outState.putStringArrayList(STATE_PENDING_SHARE_TEXTS, queue.savedTexts())
            outState.putLongArray(STATE_PENDING_SHARE_SEQUENCES, queue.savedSequences())
            outState.putLong(STATE_PENDING_SHARE_NEXT_SEQUENCE, queue.nextSequence)
            outState.putLong(STATE_PENDING_SHARE_LATEST_ENQUEUED, queue.latestEnqueuedSequence)
        }
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!acceptShareIntent(intent)) {
            setIntent(intent)
        }
    }

    private fun acceptShareIntent(intent: Intent?): Boolean {
        val sharedText = extractIncomingYoutubeText(
            action = intent?.action,
            mimeType = intent?.type,
            sharedText = intent?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
            launchFlags = intent?.flags ?: 0,
        ) ?: return false
        pendingShares.value = pendingShares.value.enqueue(sharedText)
        // Consume-once (INT-002): remove payload from retained launch intent.
        intent?.removeExtra(Intent.EXTRA_TEXT)
        setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN))
        return true
    }
}

internal fun extractIncomingYoutubeText(
    action: String?,
    mimeType: String?,
    sharedText: String?,
    launchFlags: Int = 0,
): String? {
    val candidate = sharedText.takeIf {
        action == Intent.ACTION_SEND && mimeType == "text/plain" &&
            launchFlags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
    }
    return candidate?.trim()?.takeIf(String::isNotEmpty)
}

internal fun hasActiveAnalysisForInput(
    input: String,
    activeJobs: List<AnalysisJob>,
): Boolean {
    val parsedInput = YoutubeUrlParser.parse(input) as? YoutubeUrlParseResult.Success
        ?: return false
    return activeJobs.any { job ->
        (job.status == AnalysisJobStatus.ENQUEUED || job.status == AnalysisJobStatus.RUNNING) &&
            (
                job.canonicalUrl == parsedInput.canonicalUrl ||
                    (YoutubeUrlParser.parse(job.canonicalUrl) as? YoutubeUrlParseResult.Success)
                        ?.videoId == parsedInput.videoId
            )
    }
}

private val PendingDuplicateQueueSaver = listSaver<PendingDuplicateQueueState, String>(
    save = { it.encode() },
    restore = { PendingDuplicateQueueState.restore(it) },
)

private enum class SubmissionSource {
    SHARE,
    MANUAL,
    FOCUSED,
    DUPLICATE_CONFIRM,
    REGENERATION,
}

private data class AutoOpenSnapshot(
    val unconsumedTerminal: List<AnalysisJob>,
    val context: AutoOpenContext,
)

@Composable
private fun LmaaApp(
    historyRepository: BriefingHistoryRepository,
    analysisJobRepository: AnalysisJobRepository,
    workScheduler: AnalysisWorkScheduler,
    styleRepository: BriefingStyleRepository,
    usageRepository: ProviderUsageRepository,
    rapidApiSettingsRepository: RapidApiSettingsRepository,
    secretStoreState: SecretStoreUiState,
    pendingShares: State<PendingShareQueueState>,
    onShareConsumed: (Long) -> Unit,
) {
    val appScope = rememberCoroutineScope()
    var destination by rememberSaveable { mutableStateOf(AppDestination.HOME) }
    var detailId by rememberSaveable { mutableStateOf<Long?>(null) }
    var regenerationUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var handledNavigationSequence by rememberSaveable { mutableLongStateOf(0L) }
    var detail by remember { mutableStateOf<StoredBriefing?>(null) }
    var deletingDetailId by remember { mutableStateOf<Long?>(null) }

    var input by rememberSaveable { mutableStateOf("") }
    var localErrorCode by rememberSaveable { mutableStateOf<String?>(null) }
    var activeManualSubmits by remember { mutableIntStateOf(0) }
    val manualSubmitInProgress = activeManualSubmits > 0

    val enqueueMutex = remember { Mutex() }
    val autoOpenMutex = remember { Mutex() }
    val previewLoader = remember { VideoPreviewLoader() }

    var focused by rememberSaveable { mutableStateOf(false) }
    var focusText by rememberSaveable { mutableStateOf("") }
    var focusUrl by rememberSaveable { mutableStateOf("") }
    var focusCanonicalUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDuplicates by rememberSaveable(stateSaver = PendingDuplicateQueueSaver) {
        mutableStateOf(PendingDuplicateQueueState())
    }

    val history by historyRepository.history.collectAsState(initial = emptyList())
    val activeStyle by styleRepository.active.collectAsState(initial = null)
    val activeJobs by analysisJobRepository.active.collectAsState(initial = emptyList())
    val unconsumedTerminal by analysisJobRepository.unconsumedTerminal.collectAsState(initial = emptyList())
    val failedJobs = remember(unconsumedTerminal) {
        unconsumedTerminal.filter { it.status == AnalysisJobStatus.FAILED }
    }

    suspend fun submitAnalysis(
        rawInput: String,
        checkForDuplicate: Boolean = true,
        question: String = "",
        source: SubmissionSource,
        onDurableHandoff: () -> Unit = {},
        onJobCreated: () -> Unit = {},
    ) {
        if (source == SubmissionSource.MANUAL) activeManualSubmits += 1
        try {
            enqueueMutex.withLock {
                // Lokale Fehler nur bei bewusster Nutzer-Aktion löschen, NICHT bei Hintergrund-Share.
                if (source != SubmissionSource.SHARE) {
                    localErrorCode = null
                }

                val parsed = YoutubeUrlParser.parse(rawInput)
                if (parsed !is YoutubeUrlParseResult.Success) {
                    if (source == SubmissionSource.SHARE) input = rawInput
                    localErrorCode = (parsed as YoutubeUrlParseResult.Error).toErrorCode()
                    onDurableHandoff()
                    return@withLock
                }

                if (source == SubmissionSource.SHARE && localErrorCode?.startsWith("URL_") == true) {
                    localErrorCode = null
                }

                // Bei Share URL nur ins Eingabefeld übernehmen, wenn kein Fokus-Dialog für ein anderes Video offen ist.
                if (source == SubmissionSource.SHARE && (!focused || focusCanonicalUrl == parsed.canonicalUrl)) {
                    input = parsed.canonicalUrl
                } else if (source == SubmissionSource.MANUAL || source == SubmissionSource.REGENERATION) {
                    input = parsed.canonicalUrl
                }

                // FOC-001 Racing-Guard VOR Duplikatprüfung!
                if (
                    AnalysisFocusPolicy.shouldSkipRacingNormalStart(
                        focused = focused,
                        question = question,
                        candidateCanonicalUrl = parsed.canonicalUrl,
                        focusCanonicalUrl = focusCanonicalUrl,
                    )
                ) {
                    onDurableHandoff()
                    return@withLock
                }

                val store = (secretStoreState as? SecretStoreUiState.Ready)?.store
                val hasOpenAiKey = try {
                    store?.status?.first()?.hasOpenAiKey == true
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    false
                }
                if (store == null || !hasOpenAiKey) {
                    localErrorCode = if (secretStoreState is SecretStoreUiState.Error) {
                        "SECRET_STORE_ERROR"
                    } else {
                        "OPENAI_KEY_MISSING"
                    }
                    onDurableHandoff()
                    return@withLock
                }

                val selectedStyle = try {
                    styleRepository.selected()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    localErrorCode = "STYLE_LOAD_ERROR"
                    onDurableHandoff()
                    return@withLock
                }

                if (checkForDuplicate) {
                    val existing = try {
                        historyRepository.findLatest(parsed.canonicalUrl)
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        localErrorCode = "LOCAL_HISTORY_ERROR"
                        onDurableHandoff()
                        return@withLock
                    }
                    if (existing != null) {
                        pendingDuplicates = pendingDuplicates.enqueue(
                            canonicalUrl = parsed.canonicalUrl,
                            briefingId = existing.briefingId,
                        )
                        onDurableHandoff()
                        return@withLock
                    }
                }

                val styleSnapshot = selectedStyle.snapshot().let { snapshot ->
                    if (question.isBlank()) {
                        snapshot
                    } else {
                        snapshot.copy(
                            instructions = snapshot.instructions +
                                "\n\nGezielte Frage (hat redaktionell Vorrang):\n" + question,
                        )
                    }
                }

                // Kritische Übergabe: create() + onDurableHandoff() + workScheduler.enqueue() atomar ununterbrechbar.
                withContext(NonCancellable) {
                    val job = try {
                        analysisJobRepository.create(
                            canonicalUrl = parsed.canonicalUrl,
                            style = styleSnapshot,
                            styleId = selectedStyle.id,
                        )
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        localErrorCode = "LOCAL_JOB_ERROR"
                        onDurableHandoff()
                        return@withContext
                    }
                    onJobCreated()
                    onDurableHandoff()
                    try {
                        workScheduler.enqueue(job.jobId)
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        analysisJobRepository.markFailed(job.jobId, "LOCAL_SCHEDULER_ERROR")
                    }
                }
            }
        } finally {
            if (source == SubmissionSource.MANUAL) activeManualSubmits -= 1
        }
    }

    fun pauseJobsForFocus(targets: List<AnalysisJob>) {
        if (targets.isEmpty()) return
        appScope.launch {
            targets.forEach { job ->
                analysisJobRepository.keepInBackground(job.jobId)
                if (analysisJobRepository.pauseBeforeGeneration(job.jobId)) {
                    workScheduler.cancel(analysisJobRepository, job.jobId)
                }
            }
        }
    }

    fun openFocusedForJob(job: AnalysisJob) {
        focusUrl = job.canonicalUrl
        focusCanonicalUrl = job.canonicalUrl
        focused = true
        val targets = AnalysisFocusPolicy.jobsToPauseForFocus(
            activeJobs = activeJobs,
            targetJobId = job.jobId,
            focusCanonicalUrl = job.canonicalUrl,
        )
        pauseJobsForFocus(targets)
    }

    fun openFocusedFromInput() {
        val parsed = YoutubeUrlParser.parse(input)
        if (parsed !is YoutubeUrlParseResult.Success) {
            localErrorCode = (parsed as YoutubeUrlParseResult.Error).toErrorCode()
            return
        }
        localErrorCode = null
        focusUrl = parsed.canonicalUrl
        focusCanonicalUrl = parsed.canonicalUrl
        focused = true
        val targets = AnalysisFocusPolicy.jobsToPauseForFocus(
            activeJobs = activeJobs,
            targetJobId = null,
            focusCanonicalUrl = parsed.canonicalUrl,
        )
        pauseJobsForFocus(targets)
    }

    LaunchedEffect(detailId, historyRepository) {
        val id = detailId
        if (id == null) {
            detail = null
        } else {
            try {
                historyRepository.observeBriefing(id).collect { loaded ->
                    if (loaded == null) {
                        detail = null
                        if (detailId == id) {
                            detailId = null
                            if (deletingDetailId != id) {
                                localErrorCode = "BRIEFING_NOT_FOUND"
                            }
                        }
                    } else {
                        detail = loaded
                    }
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                detail = null
                if (detailId == id) {
                    detailId = null
                    localErrorCode = "BRIEFING_NOT_FOUND"
                }
            }
        }
    }

    LaunchedEffect(pendingShares) {
        snapshotFlow { pendingShares.value.latestEnqueuedSequence }
            .distinctUntilChanged()
            .collect { latestSequence ->
                if (latestSequence > handledNavigationSequence) {
                    handledNavigationSequence = latestSequence
                    detailId = null
                    destination = AppDestination.HOME
                }
            }
    }

    LaunchedEffect(analysisJobRepository, workScheduler) {
        try {
            workScheduler.reconcile(analysisJobRepository)
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            localErrorCode = "LOCAL_SCHEDULER_ERROR"
        }
    }

    // 1. Nicht-selbstabbrechender FIFO-Share-Consumer (NICHT auf head?.sequence gekeyt!)
    LaunchedEffect(secretStoreState, analysisJobRepository, workScheduler, pendingShares) {
        if (secretStoreState is SecretStoreUiState.Loading) return@LaunchedEffect
        snapshotFlow { pendingShares.value.head }
            .distinctUntilChanged()
            .collect { share: IncomingShare? ->
                if (share == null) return@collect
                if (secretStoreState is SecretStoreUiState.Error) {
                    localErrorCode = "SECRET_STORE_ERROR"
                    onShareConsumed(share.sequence)
                    return@collect
                }
                submitAnalysis(
                    rawInput = share.text,
                    checkForDuplicate = true,
                    question = "",
                    source = SubmissionSource.SHARE,
                    onDurableHandoff = { onShareConsumed(share.sequence) },
                )
            }
    }

    // 2. Nicht-selbstabbrechender Regeneration-Consumer (NICHT auf regenerationUrl gekeyt!)
    LaunchedEffect(secretStoreState, analysisJobRepository, workScheduler) {
        if (secretStoreState is SecretStoreUiState.Loading) return@LaunchedEffect
        snapshotFlow { regenerationUrl }
            .distinctUntilChanged()
            .collect { url ->
                if (url == null) return@collect
                if (secretStoreState is SecretStoreUiState.Error) {
                    localErrorCode = "SECRET_STORE_ERROR"
                    regenerationUrl = null
                    return@collect
                }
                submitAnalysis(
                    rawInput = url,
                    checkForDuplicate = false,
                    question = "",
                    source = SubmissionSource.REGENERATION,
                    onDurableHandoff = { regenerationUrl = null },
                )
            }
    }

    // 3. Sequenzieller, NICHT selbstabbrechender Auto-Open-Collector (kein Re-Key auf Room-Emissionen!)
    LaunchedEffect(analysisJobRepository, historyRepository, pendingShares) {
        snapshotFlow {
            AutoOpenSnapshot(
                unconsumedTerminal = unconsumedTerminal,
                context = AutoOpenContext(
                    isOnHome = destination == AppDestination.HOME,
                    hasOpenDetail = detailId != null,
                    hasModalDialog = focused || !pendingDuplicates.isEmpty,
                    hasPendingShares = !pendingShares.value.isEmpty,
                ),
            )
        }
            .distinctUntilChanged()
            .collect { snapshot ->
                autoOpenMutex.withLock {
                    val decision = AnalysisAutoOpenPolicy.decide(
                        unconsumedTerminal = snapshot.unconsumedTerminal,
                        context = snapshot.context,
                    )
                    when (decision) {
                        AutoOpenDecision.None -> Unit
                        is AutoOpenDecision.OpenBriefing -> {
                            // 1. ZUERST Briefing lesen (CancellationException propagieren!), erst danach konsumieren.
                            val stored = try {
                                historyRepository.find(decision.briefingId)
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (_: Exception) {
                                null
                            }
                            withContext(NonCancellable) {
                                if (analysisJobRepository.consumeResult(decision.jobId)) {
                                    val canAutoOpenNow = destination == AppDestination.HOME &&
                                        detailId == null &&
                                        !focused &&
                                        pendingDuplicates.isEmpty &&
                                        pendingShares.value.isEmpty
                                    if (canAutoOpenNow) {
                                        if (stored == null) {
                                            localErrorCode = "BRIEFING_NOT_FOUND"
                                        } else {
                                            detail = stored
                                            detailId = stored.briefingId
                                        }
                                    }
                                }
                            }
                        }
                        is AutoOpenDecision.KeepInHistory -> {
                            // Ein atomares Batch-UPDATE ohne Zwischen-Emission mit size == 1!
                            withContext(NonCancellable) {
                                analysisJobRepository.consumeResults(decision.jobIds)
                            }
                        }
                    }
                }
            }
    }

    HandleSystemBack(enabled = detailId != null || destination != AppDestination.HOME) {
        if (detailId != null) detailId = null else destination = AppDestination.HOME
    }

    val currentDetail = detail
    when {
        detailId != null && currentDetail != null && currentDetail.briefingId == detailId -> BriefingDetailScreen(
            briefing = currentDetail,
            onBack = { detailId = null },
            onRegenerate = {
                regenerationUrl = currentDetail.canonicalUrl
                detailId = null
                destination = AppDestination.HOME
            },
            onDelete = {
                val targetId = currentDetail.briefingId
                appScope.launch {
                    deletingDetailId = targetId
                    try {
                        if (historyRepository.delete(targetId)) {
                            detail = null
                            if (detailId == targetId) {
                                detailId = null
                            }
                        }
                    } finally {
                        if (deletingDetailId == targetId) {
                            deletingDetailId = null
                        }
                    }
                }
            },
            onUpdateTitle = { videoId, title ->
                appScope.launch {
                    try {
                        historyRepository.updateVideoTitle(videoId, title)
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        Unit
                    }
                }
            },
            onUpdateChannel = { videoId, channelTitle ->
                appScope.launch {
                    try {
                        historyRepository.updateVideoChannel(videoId, channelTitle)
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        Unit
                    }
                }
            },
        )
        detailId != null -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        destination == AppDestination.SETTINGS -> SettingsScreen(
            secretStoreState = secretStoreState,
            usageRepository = usageRepository,
            rapidApiSettingsRepository = rapidApiSettingsRepository,
            onBack = { destination = AppDestination.HOME },
        )
        destination == AppDestination.STYLES -> BriefingStylesScreen(
            repository = styleRepository,
            onBack = { destination = AppDestination.HOME },
        )
        else -> LmaaHomeScreen(
            input = input,
            localErrorCode = localErrorCode,
            manualSubmitInProgress = manualSubmitInProgress,
            activeStyle = activeStyle,
            activeJobs = activeJobs,
            failedJobs = failedJobs,
            history = history,
            previewLoader = previewLoader,
            onInputChanged = {
                input = it
                localErrorCode = null
            },
            onAnalyze = {
                val raw = input
                appScope.launch {
                    submitAnalysis(
                        rawInput = raw,
                        checkForDuplicate = true,
                        source = SubmissionSource.MANUAL,
                    )
                }
            },
            onFocusedFromInput = ::openFocusedFromInput,
            onFocusedForJob = ::openFocusedForJob,
            onCancelJob = { jobId ->
                appScope.launch {
                    workScheduler.cancel(analysisJobRepository, jobId)
                }
            },
            onDismissFailedJob = { jobId ->
                appScope.launch {
                    analysisJobRepository.consumeResult(jobId)
                }
            },
            onDismissLocalError = { localErrorCode = null },
            onOpenSettings = {
                localErrorCode = null
                destination = AppDestination.SETTINGS
            },
            onOpenStyles = { destination = AppDestination.STYLES },
            onDeleteHistory = { briefingId ->
                appScope.launch {
                    localErrorCode = try {
                        historyRepository.delete(briefingId)
                        null
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        "LOCAL_DELETE_ERROR"
                    }
                }
            },
            onOpenHistory = { briefingId ->
                appScope.launch {
                    val stored = try {
                        historyRepository.find(briefingId)
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        null
                    }
                    if (stored == null) {
                        localErrorCode = "BRIEFING_NOT_FOUND"
                    } else {
                        detail = stored
                        detailId = stored.briefingId
                    }
                }
            },
        )
    }

    if (focused && destination == AppDestination.HOME && detailId == null) {
        val dismissFocus = {
            focused = false
            focusCanonicalUrl = null
            focusUrl = ""
        }
        AlertDialog(
            onDismissRequest = dismissFocus,
            title = { Text(stringResource(R.string.focused_question_button)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val targetDisplayUrl = (focusCanonicalUrl ?: focusUrl).trim()
                    if (targetDisplayUrl.isNotEmpty()) {
                        Text(
                            text = targetDisplayUrl,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    Text(
                        text = "Die gezielte Erstellung startet erst nach dem Absenden. Ein bereits begonnenes Briefing wird zusätzlich in der Historie gespeichert.",
                    )
                    OutlinedTextField(
                        value = focusText,
                        onValueChange = { focusText = it.take(4000) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 8,
                        label = { Text("Was soll das Briefing behandeln?") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = focusText.isNotBlank(),
                    onClick = {
                        val targetUrl = focusUrl
                        val question = focusText
                        focused = false
                        focusCanonicalUrl = null
                        focusUrl = ""
                        appScope.launch {
                            submitAnalysis(
                                rawInput = targetUrl,
                                checkForDuplicate = false,
                                question = question,
                                source = SubmissionSource.FOCUSED,
                                onJobCreated = {
                                    if (focusText == question) {
                                        focusText = ""
                                    }
                                },
                            )
                        }
                    },
                ) {
                    Text(stringResource(R.string.create_briefing_one_step))
                }
            },
            dismissButton = {
                TextButton(onClick = dismissFocus) {
                    Text(stringResource(R.string.dismiss))
                }
            },
        )
    }

    val activeDuplicate = if (destination == AppDestination.HOME && detailId == null && !focused) {
        pendingDuplicates.head
    } else {
        null
    }
    var duplicateBriefing by remember(activeDuplicate?.briefingId) {
        mutableStateOf<StoredBriefing?>(null)
    }
    LaunchedEffect(activeDuplicate, pendingDuplicates.items.size) {
        val head = activeDuplicate ?: return@LaunchedEffect
        val loaded = try {
            historyRepository.find(head.briefingId)
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            null
        }
        if (loaded == null) {
            if (pendingDuplicates.head == head) {
                pendingDuplicates = pendingDuplicates.pop()
            }
        } else {
            duplicateBriefing = loaded
        }
    }
    val loadedDuplicate = duplicateBriefing
    if (
        activeDuplicate != null &&
        loadedDuplicate != null &&
        loadedDuplicate.briefingId == activeDuplicate.briefingId
    ) {
        AlertDialog(
            onDismissRequest = { pendingDuplicates = pendingDuplicates.pop() },
            title = { Text(stringResource(R.string.duplicate_briefing_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    TextButton(
                        onClick = {
                            val existing = loadedDuplicate
                            pendingDuplicates = pendingDuplicates.pop()
                            detail = existing
                            detailId = existing.briefingId
                        },
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.duplicate_briefing_link,
                                loadedDuplicate.title,
                                formatHistoryTime(loadedDuplicate.createdAtEpochMillis),
                            ),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val url = activeDuplicate.canonicalUrl
                        pendingDuplicates = pendingDuplicates.pop()
                        appScope.launch {
                            submitAnalysis(
                                rawInput = url,
                                checkForDuplicate = false,
                                source = SubmissionSource.DUPLICATE_CONFIRM,
                            )
                        }
                    },
                ) {
                    Text(stringResource(R.string.create_again))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDuplicates = pendingDuplicates.pop() }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

private fun YoutubeUrlParseResult.Error.toErrorCode(): String = when (this) {
    YoutubeUrlParseResult.Error.EMPTY -> "URL_EMPTY"
    YoutubeUrlParseResult.Error.INVALID -> "URL_INVALID"
    YoutubeUrlParseResult.Error.AMBIGUOUS -> "URL_AMBIGUOUS"
}

private enum class AppDestination { HOME, SETTINGS, STYLES }

@Composable
private fun HandleSystemBack(enabled: Boolean, onBack: () -> Unit) {
    val activity = LocalActivity.current as? ComponentActivity
    val callback = remember {
        object : OnBackPressedCallback(enabled) {
            override fun handleOnBackPressed() = onBack()
        }
    }
    callback.isEnabled = enabled
    DisposableEffect(activity, callback) {
        activity?.onBackPressedDispatcher?.addCallback(callback)
        onDispose { callback.remove() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LmaaHomeScreen(
    input: String,
    localErrorCode: String?,
    manualSubmitInProgress: Boolean,
    activeStyle: BriefingStyle?,
    activeJobs: List<AnalysisJob>,
    failedJobs: List<AnalysisJob>,
    history: List<BriefingHistoryItem>,
    previewLoader: VideoPreviewLoader,
    onInputChanged: (String) -> Unit,
    onAnalyze: () -> Unit,
    onFocusedFromInput: () -> Unit,
    onFocusedForJob: (AnalysisJob) -> Unit,
    onCancelJob: (UUID) -> Unit,
    onDismissFailedJob: (UUID) -> Unit,
    onDismissLocalError: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStyles: () -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onOpenHistory: (Long) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    TextButton(onClick = onOpenStyles) {
                        Text(stringResource(R.string.styles_title))
                    }
                    TextButton(onClick = onOpenSettings) {
                        Text(stringResource(R.string.settings_title))
                    }
                },
            )
        },
    ) { contentPadding ->
        HomeContent(
            input = input,
            localErrorCode = localErrorCode,
            manualSubmitInProgress = manualSubmitInProgress,
            activeStyle = activeStyle,
            activeJobs = activeJobs,
            failedJobs = failedJobs,
            history = history,
            previewLoader = previewLoader,
            onInputChanged = onInputChanged,
            onAnalyze = onAnalyze,
            onFocusedFromInput = onFocusedFromInput,
            onFocusedForJob = onFocusedForJob,
            onCancelJob = onCancelJob,
            onDismissFailedJob = onDismissFailedJob,
            onDismissLocalError = onDismissLocalError,
            onDeleteHistory = onDeleteHistory,
            onOpenHistory = onOpenHistory,
            contentPadding = contentPadding,
        )
    }
}

@Composable
private fun HomeContent(
    input: String,
    localErrorCode: String?,
    manualSubmitInProgress: Boolean,
    activeStyle: BriefingStyle?,
    activeJobs: List<AnalysisJob>,
    failedJobs: List<AnalysisJob>,
    history: List<BriefingHistoryItem>,
    previewLoader: VideoPreviewLoader,
    onInputChanged: (String) -> Unit,
    onAnalyze: () -> Unit,
    onFocusedFromInput: () -> Unit,
    onFocusedForJob: (AnalysisJob) -> Unit,
    onCancelJob: (UUID) -> Unit,
    onDismissFailedJob: (UUID) -> Unit,
    onDismissLocalError: () -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onOpenHistory: (Long) -> Unit,
    contentPadding: PaddingValues,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        val fontScale = LocalDensity.current.fontScale
        if (AdaptiveLayoutPolicy.useTwoPane(maxWidth.value, fontScale)) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HomePrimaryContent(
                        input = input,
                        localErrorCode = localErrorCode,
                        manualSubmitInProgress = manualSubmitInProgress,
                        activeStyle = activeStyle,
                        activeJobs = activeJobs,
                        failedJobs = failedJobs,
                        history = history,
                        previewLoader = previewLoader,
                        onInputChanged = onInputChanged,
                        onAnalyze = onAnalyze,
                        onFocusedFromInput = onFocusedFromInput,
                        onFocusedForJob = onFocusedForJob,
                        onCancelJob = onCancelJob,
                        onDismissFailedJob = onDismissFailedJob,
                        onDismissLocalError = onDismissLocalError,
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HistoryContent(history, onOpenHistory, onDeleteHistory)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                HomePrimaryContent(
                    input = input,
                    localErrorCode = localErrorCode,
                    manualSubmitInProgress = manualSubmitInProgress,
                    activeStyle = activeStyle,
                    activeJobs = activeJobs,
                    failedJobs = failedJobs,
                    history = history,
                    previewLoader = previewLoader,
                    onInputChanged = onInputChanged,
                    onAnalyze = onAnalyze,
                    onFocusedFromInput = onFocusedFromInput,
                    onFocusedForJob = onFocusedForJob,
                    onCancelJob = onCancelJob,
                    onDismissFailedJob = onDismissFailedJob,
                    onDismissLocalError = onDismissLocalError,
                )
                Spacer(Modifier.height(8.dp))
                HistoryContent(history, onOpenHistory, onDeleteHistory)
            }
        }
    }
}

@Composable
private fun HomePrimaryContent(
    input: String,
    localErrorCode: String?,
    manualSubmitInProgress: Boolean,
    activeStyle: BriefingStyle?,
    activeJobs: List<AnalysisJob>,
    failedJobs: List<AnalysisJob>,
    history: List<BriefingHistoryItem>,
    previewLoader: VideoPreviewLoader,
    onInputChanged: (String) -> Unit,
    onAnalyze: () -> Unit,
    onFocusedFromInput: () -> Unit,
    onFocusedForJob: (AnalysisJob) -> Unit,
    onCancelJob: (UUID) -> Unit,
    onDismissFailedJob: (UUID) -> Unit,
    onDismissLocalError: () -> Unit,
) {
    val context = LocalContext.current
    val defaultInputLabel = stringResource(R.string.url_label)
    val openVideoLabel = stringResource(R.string.open_youtube_video)
    val parsedInput = remember(input) { parseYoutubeOpenTarget(input) }
    val parsedVideoId = parsedInput?.videoId
    val instantPreview = remember(parsedVideoId, history, previewLoader) {
        parsedVideoId?.let { previewLoader.lookupInstant(it, history) }
    }
    var loadedPreview by remember(parsedVideoId) { mutableStateOf<VideoPreviewMetadata?>(null) }
    LaunchedEffect(parsedVideoId, instantPreview == null, previewLoader) {
        val videoId = parsedVideoId
        if (videoId == null || instantPreview != null) {
            loadedPreview = null
            return@LaunchedEffect
        }
        loadedPreview = previewLoader.load(videoId = videoId, history = history)
    }
    val activePreview = instantPreview ?: loadedPreview

    Text(
        text = stringResource(R.string.app_title),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = stringResource(R.string.intro),
        style = MaterialTheme.typography.bodyLarge,
    )
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.active_style_title),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = activeStyle?.name ?: stringResource(R.string.style_loading),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            activeStyle?.let {
                Text(
                    text = stringResource(R.string.style_language, it.outputLanguage),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
    OutlinedTextField(
        value = input,
        onValueChange = onInputChanged,
        modifier = Modifier.fillMaxWidth(),
        label = {
            Text(
                text = formatYoutubeInputLabel(
                    defaultLabel = defaultInputLabel,
                    preview = activePreview,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        placeholder = { Text(stringResource(R.string.url_placeholder)) },
        trailingIcon = parsedInput?.let { validInput ->
            {
                ActionTooltip(label = openVideoLabel) {
                    IconButton(
                        onClick = { openCanonicalVideo(context, validInput.canonicalUrl) },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_action_open_video),
                            contentDescription = openVideoLabel,
                        )
                    }
                }
            }
        },
        singleLine = false,
        enabled = !manualSubmitInProgress,
        isError = localErrorCode?.startsWith("URL_") == true,
    )
    val runningForInput = remember(input, activeJobs) {
        hasActiveAnalysisForInput(input, activeJobs)
    }
    if (runningForInput) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = stringResource(R.string.analysis_already_running_for_input),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = onAnalyze,
            enabled = !manualSubmitInProgress,
        ) {
            Text(stringResource(R.string.create_briefing_one_step))
        }
        OutlinedButton(
            onClick = onFocusedFromInput,
            enabled = input.isNotBlank() && !manualSubmitInProgress,
        ) {
            Text(stringResource(R.string.focused_question_button))
        }
    }

    localErrorCode?.let { code ->
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = analysisErrorMessage(code),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(
                    onClick = onDismissLocalError,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) {
                    Text(stringResource(R.string.dismiss))
                }
            }
        }
    }

    if (activeJobs.isNotEmpty()) {
        Text(
            text = stringResource(R.string.active_analyses_title, activeJobs.size),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        activeJobs.forEach { job ->
            ActiveJobCard(
                job = job,
                onFocused = { onFocusedForJob(job) },
                onCancel = { onCancelJob(job.jobId) },
            )
        }
    }

    failedJobs.forEach { job ->
        FailedJobCard(
            job = job,
            onDismiss = { onDismissFailedJob(job.jobId) },
        )
    }
}

@Composable
private fun ActiveJobCard(
    job: AnalysisJob,
    onFocused: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = job.canonicalUrl,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = job.style.name,
                style = MaterialTheme.typography.labelMedium,
            )
            if (job.isBackground) {
                Text(
                    text = stringResource(R.string.analysis_running_background),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            AnalysisProgress(job.stage ?: AnalysisStage.TRANSCRIPT)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!job.isBackground) {
                    OutlinedButton(onClick = onFocused) {
                        Text(stringResource(R.string.focused_question_button))
                    }
                }
                OutlinedButton(onClick = onCancel) {
                    Text(stringResource(R.string.cancel_analysis))
                }
            }
        }
    }
}

@Composable
private fun FailedJobCard(
    job: AnalysisJob,
    onDismiss: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = job.canonicalUrl,
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = job.style.name,
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                text = analysisErrorMessage(job.errorCode ?: "BRIEFING_PIPELINE_ERROR"),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            ) {
                Text(stringResource(R.string.dismiss))
            }
        }
    }
}

@Composable
private fun HistoryContent(
    history: List<BriefingHistoryItem>,
    onOpenHistory: (Long) -> Unit,
    onDeleteHistory: (Long) -> Unit,
) {
    Text(
            text = stringResource(R.string.history_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        if (history.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Text(
                    text = stringResource(R.string.history_empty),
                    modifier = Modifier.padding(20.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            var query by rememberSaveable { mutableStateOf("") }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Titel oder Kanal suchen") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            history.filter { matchesHistoryQuery(it, query) }.forEach { item ->
                HistoryItem(
                    item = item,
                    onOpen = onOpenHistory,
                    onDelete = onDeleteHistory,
                )
            }
        }
}

@Composable
private fun AnalysisProgress(stage: AnalysisStage) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.5.dp,
        )
        Text(
            text = stringResource(
                when (stage) {
                    AnalysisStage.TRANSCRIPT -> R.string.analysis_transcript
                    AnalysisStage.METADATA -> R.string.analysis_metadata
                    AnalysisStage.BRIEFING -> R.string.analysis_briefing
                    AnalysisStage.PERSISTING -> R.string.analysis_persisting
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun HistoryItem(
    item: BriefingHistoryItem,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val revealWidthPx = with(LocalDensity.current) { 112.dp.toPx() }
    var horizontalOffset by remember(item.briefingId) { mutableFloatStateOf(0f) }
    Box(modifier = Modifier.fillMaxWidth()) {
        if (horizontalOffset < 0f) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { onDelete(item.briefingId) },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.delete))
                }
            }
        }
        OutlinedButton(
            onClick = {
                if (horizontalOffset < 0f) horizontalOffset = 0f else onOpen(item.briefingId)
            },
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(horizontalOffset.roundToInt(), 0) }
                .pointerInput(item.briefingId, revealWidthPx) {
                    detectHorizontalDragGestures(
                        onDragCancel = { horizontalOffset = 0f },
                        onDragEnd = {
                            horizontalOffset = if (horizontalOffset <= -revealWidthPx / 3f) {
                                -revealWidthPx
                            } else {
                                0f
                            }
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        horizontalOffset = (horizontalOffset + dragAmount)
                            .coerceIn(-revealWidthPx, 0f)
                    }
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = formatHistoryItemMetadata(
                        channelTitle = item.channelTitle,
                        styleName = item.styleName,
                        formattedTime = formatHistoryTime(item.createdAtEpochMillis),
                        videoId = item.videoId,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private enum class MetadataEditTarget {
    TITLE,
    CHANNEL,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BriefingDetailScreen(
    briefing: StoredBriefing,
    onBack: () -> Unit,
    onRegenerate: () -> Unit,
    onDelete: () -> Unit,
    onUpdateTitle: (videoId: String, title: String) -> Unit,
    onUpdateChannel: (videoId: String, channelTitle: String) -> Unit,
) {
    val context = LocalContext.current
    var confirmDelete by rememberSaveable(briefing.briefingId) { mutableStateOf(false) }
    var editingField by rememberSaveable(briefing.briefingId) {
        mutableStateOf<MetadataEditTarget?>(null)
    }
    var editDraft by rememberSaveable(briefing.briefingId) { mutableStateOf("") }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.briefing_detail_title)) },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                },
            )
        },
    ) { contentPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            val useTwoPane = AdaptiveLayoutPolicy.useTwoPane(
                maxWidth.value,
                LocalDensity.current.fontScale,
            )
            if (useTwoPane) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 380.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        BriefingSummary(
                            context = context,
                            briefing = briefing,
                            onRegenerate = onRegenerate,
                            onRequestDelete = { confirmDelete = true },
                            onEditTitle = {
                                editDraft = briefing.title
                                editingField = MetadataEditTarget.TITLE
                            },
                            onEditChannel = {
                                editDraft = briefing.channelTitle
                                editingField = MetadataEditTarget.CHANNEL
                            },
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        SafeMarkdown(briefing.markdown)
                        BriefingChat(briefing)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BriefingSummary(
                        context = context,
                        briefing = briefing,
                        onRegenerate = onRegenerate,
                        onRequestDelete = { confirmDelete = true },
                        onEditTitle = {
                            editDraft = briefing.title
                            editingField = MetadataEditTarget.TITLE
                        },
                        onEditChannel = {
                            editDraft = briefing.channelTitle
                            editingField = MetadataEditTarget.CHANNEL
                        },
                    )
                    SafeMarkdown(briefing.markdown)
                    BriefingChat(briefing)
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.briefing_delete_title)) },
            text = {
                Text(stringResource(R.string.briefing_delete_confirmation, briefing.title))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
    val activeEditField = editingField
    if (activeEditField != null) {
        val dismissEdit = {
            editingField = null
            editDraft = ""
        }
        val isTitleEdit = activeEditField == MetadataEditTarget.TITLE
        val canConfirm = !isTitleEdit || canSaveEditedVideoTitle(editDraft)
        val submitEdit = {
            if (canConfirm) {
                val draftToSave = editDraft
                editingField = null
                editDraft = ""
                if (isTitleEdit) {
                    onUpdateTitle(briefing.videoId, draftToSave)
                } else {
                    onUpdateChannel(briefing.videoId, draftToSave)
                }
            }
        }
        AlertDialog(
            onDismissRequest = dismissEdit,
            title = {
                Text(
                    stringResource(
                        if (isTitleEdit) {
                            R.string.edit_video_title
                        } else {
                            R.string.edit_video_channel
                        },
                    ),
                )
            },
            text = {
                OutlinedTextField(
                    value = editDraft,
                    onValueChange = { next ->
                        val maxInputLength = if (isTitleEdit) {
                            VideoMetadata.MAX_TITLE_LENGTH * 2
                        } else {
                            VideoMetadata.MAX_CHANNEL_TITLE_LENGTH * 2
                        }
                        editDraft = next.take(maxInputLength)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            stringResource(
                                if (isTitleEdit) {
                                    R.string.video_title_label
                                } else {
                                    R.string.video_channel_label
                                },
                            ),
                        )
                    },
                    singleLine = !isTitleEdit,
                    maxLines = if (isTitleEdit) 4 else 1,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitEdit() }),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = canConfirm,
                    onClick = submitEdit,
                ) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = dismissEdit) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionTooltip(
    label: String,
    content: @Composable () -> Unit,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        content = content,
    )
}

@Composable
private fun BriefingSummary(
    context: Context,
    briefing: StoredBriefing,
    onRegenerate: () -> Unit,
    onRequestDelete: () -> Unit,
    onEditTitle: () -> Unit,
    onEditChannel: () -> Unit,
) {
    val openVideoLabel = stringResource(R.string.open_youtube_video)
    val copyMarkdownLabel = stringResource(R.string.copy_markdown)
    val shareBriefingLabel = stringResource(R.string.share_briefing)
    val deleteBriefingLabel = stringResource(R.string.briefing_delete_button)
    val editTitleLabel = stringResource(R.string.edit_video_title)
    val editChannelLabel = stringResource(R.string.edit_video_channel)
    val hasChannel = briefing.channelTitle.isNotBlank()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = briefing.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = editTitleLabel,
                        onClick = onEditTitle,
                    ),
            )
            Text(
                text = if (hasChannel) {
                    briefing.channelTitle
                } else {
                    stringResource(R.string.channel_placeholder_add)
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (hasChannel) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = editChannelLabel,
                        onClick = onEditChannel,
                    ),
            )
            Text(
                text = appendShortVideoQuery(
                    metadata = stringResource(
                        R.string.briefing_detail_model,
                        briefing.model,
                        briefing.transcriptLanguage,
                    ),
                    videoId = briefing.videoId,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.briefing_detail_style,
                        briefing.styleName,
                        briefing.styleOutputLanguage,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                ActionTooltip(label = deleteBriefingLabel) {
                    IconButton(
                        onClick = onRequestDelete,
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_action_delete),
                            contentDescription = deleteBriefingLabel,
                        )
                    }
                }
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            ActionTooltip(label = openVideoLabel) {
                FilledIconButton(
                    onClick = { openCanonicalVideo(context, briefing.canonicalUrl) },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_action_open_video),
                        contentDescription = openVideoLabel,
                    )
                }
            }
            ActionTooltip(label = copyMarkdownLabel) {
                OutlinedIconButton(
                    onClick = { copyBriefing(context, briefing) },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_action_copy),
                        contentDescription = copyMarkdownLabel,
                    )
                }
            }
            ActionTooltip(label = shareBriefingLabel) {
                OutlinedIconButton(
                    onClick = { shareBriefing(context, briefing) },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_action_share),
                        contentDescription = shareBriefingLabel,
                    )
                }
            }
            OutlinedButton(
                onClick = onRegenerate,
            ) {
                Text(stringResource(R.string.regenerate_active_style))
            }
        }
    }
}

private fun openCanonicalVideo(context: Context, canonicalUrl: String) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(canonicalUrl)))
}

private fun copyBriefing(context: Context, briefing: StoredBriefing) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(
        ClipData.newPlainText("LMAA-Briefing", buildBriefingExport(briefing)),
    )
}

private fun shareBriefing(context: Context, briefing: StoredBriefing) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, buildBriefingExport(briefing))
    }
    context.startActivity(
        Intent.createChooser(intent, context.getString(R.string.share_briefing)),
    )
}

internal fun formatShortVideoQuery(videoId: String): String {
    val normalized = videoId.trim()
    return if (normalized.isEmpty()) "" else "?v=$normalized"
}

internal fun appendShortVideoQuery(metadata: String, videoId: String): String {
    val shortVideoQuery = formatShortVideoQuery(videoId)
    return if (shortVideoQuery.isEmpty()) metadata else "$metadata · $shortVideoQuery"
}

internal fun formatHistoryItemMetadata(
    channelTitle: String,
    styleName: String,
    formattedTime: String,
    videoId: String,
): String {
    val parts = buildList {
        channelTitle.trim().takeIf(String::isNotEmpty)?.let(::add)
        styleName.trim().takeIf(String::isNotEmpty)?.let { add("Stil: $it") }
        formattedTime.trim().takeIf(String::isNotEmpty)?.let(::add)
        formatShortVideoQuery(videoId).takeIf(String::isNotEmpty)?.let(::add)
    }
    return parts.joinToString(" · ")
}

internal fun canSaveEditedVideoTitle(draft: String): Boolean =
    VideoMetadata.sanitizeTitle(draft) != null

internal fun matchesHistoryQuery(item: BriefingHistoryItem, query: String): Boolean {
    val term = query.trim()
    if (term.isEmpty()) return true
    return item.title.contains(term, ignoreCase = true) ||
        item.channelTitle.contains(term, ignoreCase = true) ||
        formatShortVideoQuery(item.videoId).contains(term, ignoreCase = true)
}

internal fun buildBriefingExport(briefing: StoredBriefing): String = buildString {
    appendLine("Titel: ${briefing.title.asSingleLine()}")
    val channel = briefing.channelTitle.asSingleLine()
    if (channel.isNotEmpty()) {
        appendLine("Kanal: $channel")
    }
    appendLine("URL: ${briefing.canonicalUrl}")
    appendLine()
    appendLine("---")
    appendLine()
    append(briefing.markdown.trim())
}

private fun String.asSingleLine(): String =
    lineSequence().joinToString(" ") { it.trim() }.trim()

private fun formatHistoryTime(epochMillis: Long): String =
    HISTORY_TIME_FORMATTER.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

@Composable
private fun analysisErrorMessage(code: String): String = when (code) {
    "URL_EMPTY" -> stringResource(R.string.url_error_empty)
    "URL_INVALID" -> stringResource(R.string.url_error_invalid)
    "URL_AMBIGUOUS" -> stringResource(R.string.url_error_ambiguous)
    "OPENAI_KEY_MISSING" -> stringResource(R.string.openai_key_missing)
    "SECRET_STORE_ERROR" -> stringResource(R.string.secret_store_error)
    "LOCAL_SAVE_ERROR" -> stringResource(R.string.local_save_error)
    "LOCAL_JOB_ERROR", "LOCAL_SCHEDULER_ERROR" -> stringResource(R.string.local_job_error)
    "STYLE_LOAD_ERROR" -> stringResource(R.string.style_load_error)
    "LOCAL_DELETE_ERROR" -> stringResource(R.string.briefing_delete_error)
    "LOCAL_HISTORY_ERROR", "BRIEFING_NOT_FOUND" -> stringResource(R.string.local_history_error)
    "TRANSCRIPTS_DISABLED", "NO_TRANSCRIPT_FOUND" ->
        stringResource(R.string.no_transcript_available)
    else -> stringResource(R.string.analysis_error, code)
}

internal sealed interface SecretStoreUiState {
    data object Loading : SecretStoreUiState
    data class Ready(val store: ProviderSecretStore) : SecretStoreUiState
    data object Error : SecretStoreUiState
}

private val HISTORY_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
