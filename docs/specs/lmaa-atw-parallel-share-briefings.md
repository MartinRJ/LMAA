# Formale Spezifikation: Parallele Share-Briefings (`lmaa-atw`)

- **Ticket-ID:** `lmaa-atw` (P1-Bug, Beads-Board `LMAA`)
- **Revision:** 2 (Phase 3 – Einarbeitung aller 7 Review-Befund-Pakete inkl. beider einstimmiger Blocker)
- **Status:** Abnahmebereit für Phase 2 / Implementierung (Funktionslevel-TDD-Vertrag)
- **Ziel-Plattform:** Android (Kotlin, Jetpack Compose / Material 3, Room 2.8.4 Schema v4, WorkManager 2.11.2, `minSdk 26`, `compile/targetSdk 36`; Zielgeräte: Samsung Galaxy Tab S7+ 5G / Android 13 und Galaxy Tab S12+ / Android 17)
- **Verbindliche Basis:** `AGENTS.md`, `PFLICHTLEKTUERE.md`, `docs/anforderungs-vv.md`

> **Revision-2-Changelog (Phase 3 Spec-Fixrunde):**
> 1. **[BLOCKER]** Auto-Open-Self-Cancellation behoben: atomares Batch-SQL `consumeResults(jobIds, consumedAt)` in `AnalysisJobDao`/`AnalysisJobRepository` ergänzt; nicht-selbstabbrechender sequenzieller `snapshotFlow`-Collector mit `autoOpenMutex`, `historyRepository.find()` **vor** `consumeResult()` und `withContext(NonCancellable)`.
> 2. **[BLOCKER]** Share- & `regenerationUrl`-Consumer-Self-Cancellation vor `workScheduler.enqueue()` behoben: `LaunchedEffect(secretStoreState, ...)` + sequenzielles `snapshotFlow` (nicht auf `head?.sequence`/`regenerationUrl` gekeyt) + `enqueueMutex` + `withContext(NonCancellable)` um `create() + onDurableHandoff() + enqueue()`.
> 3. **[MAJOR]** Vollständiges State-Hoisting (`LmaaHomeScreen` -> `LmaaApp`), `localErrorCode`-UI/Lifecycle, `manualSubmitInProgress`-Zähler und Entfernung von `private data class IncomingShare` (`MainActivity.kt:195`) / `AnalysisUiState` explizit spezifiziert.
> 4. **[MAJOR]** Pure, `rememberSaveable`-gesicherte `PendingDuplicateQueue` (mit allen 4 Exit-Pfaden), striktes Dialog-Gating, `focusCanonicalUrl` als `rememberSaveable` + Reset auf Dismiss, `shouldSkipRacingNormalStart` **vor** `checkForDuplicate`, scrollbarer Fokus-Dialog mit Ziel-URL und `appScope` für `targets.forEach`.
> 5. **[MAJOR]** Android-13–17-Resilienz in `BriefingAnalysisWorker` via `trySetForegroundBestEffort(...)` (fängt `IllegalStateException` inkl. `ForegroundServiceStartNotAllowedException`, wirft `CancellationException` immer weiter).
> 6. **[MAJOR]** Zero-Flake-Testarchitektur: `AnalysisWorkEnqueuer`-Seam + `AnalysisWorkScheduler.Companion.uniqueName`, unerfüllte Test-`Constraints` im Instrumented-Test, monotone Clock-Injektion in `AnalysisJobRepositoryInstrumentedTest`, eindeutige Sequenzen in `PendingShareQueueState.restore`, sowie Pflicht-Unit-Tests (`AnalysisAutoOpenPolicyTest` Mixed-Case, `PendingDuplicateQueueTest`, `RapidApiTranscriptProviderTest` gegen Default-`sharedRequestMutex`, `AnalysisWorkSchedulerTest`).
> 7. **[MINOR]** `FLAG_ACTIVITY_NEW_TASK` auf Notification-Resume-Intent, exakte 4 `strings.xml`-Einträge, `import androidx.work.await`, `job.style.name` + `onErrorContainer`-Buttonfarbe auf Fehlerkarten.

---

## 1. Kontext, Problemstellung & Nicht-Ziele

### 1.1 Fehlerbild (`lmaa-atw`)

Teilt der Nutzer kurz hintereinander zwei verschiedene YouTube-Links per Android-Share (`ACTION_SEND`, `text/plain`) an LMAA, entstehen zwei sichtbare LMAA-Fenster/Instanzen. Nach Abschluss und Schließen beider Fenster fehlt eines der beiden Briefings in der lokalen Historie (`briefings`).

### 1.2 Nachgewiesene Root Causes (Code-Evidenz)

Alle drei Ursachen greifen kaskadierend ineinander und sind exakt im aktuellen Codebestand nachgewiesen:

| # | Root Cause | Nachweis im Code | Auswirkung |
|---|---|---|---|
| **RC-1** | `MainActivity` läuft im Default-Launch-Mode `standard` statt `singleTask` | `android/app/src/main/AndroidManifest.xml:22-34` (kein `android:launchMode`-Attribut) | Jeder `ACTION_SEND`-Share aus fremdem Task (YouTube, Browser, Split-Screen) erzeugt eine weitere `MainActivity`-Instanz im selben Prozess. Alle Instanzen teilen sich `LmaaDatabase.getInstance(context)` und `WorkManager.getInstance(context)`. |
| **RC-2** | Destruktives Auto-Cancel beim Start jeder neuen Analyse | `android/app/src/main/java/de/lmaa/app/MainActivity.kt:358-360` (`currentJob?.takeIf { !it.status.isTerminal && !it.isBackground && it.jobId.toString() != backgroundJobId }?.let { workScheduler.cancel(analysisJobRepository, it.jobId) }`) | Sobald Share B gestartet wird, während Job A `ENQUEUED`/`RUNNING` ist, storniert `startAnalysis` Job A aktiv in Room (`status = 'CANCELLED'`) und WorkManager (`cancelUniqueWork`). Selbst wenn Worker A die OpenAI-Antwort bereits erhalten hat, schlägt `BriefingDao.persistCompletedAnalysisForJob` (`LmaaDatabase.kt:228-243`) bei `check(markAnalysisJobSucceeded(...) == 1)` fehl und rollt die gesamte `@Transaction` zurück — Briefing A wird nie in `briefings` persistiert. |
| **RC-3** | Globale Single-Job-Beobachtung (`LIMIT 1`) statt Multi-Job-Beobachtung | `android/app/src/main/java/de/lmaa/app/history/LmaaDatabase.kt:485-495` (`AnalysisJobDao.observeCurrent()` mit `ORDER BY createdAtEpochMillis DESC LIMIT 1`), `AnalysisJobRepository.kt:34`, `MainActivity.kt:327, 424-443` | Nur der allerneueste Job ist für die UI sichtbar. Ein früher gestarteter paralleler Job (ob laufend, fertig oder fehlgeschlagen) wird vollständig verdeckt; bei mehreren Instanzen oder schnellen Zustandswechseln konkurrieren alle Beobachter um denselben einzelnen `currentJob`-Slot. |

### 1.3 Nachgewiesene sekundäre Concurrency-Risiken (Code-Evidenz)

| # | Risiko | Nachweis im Code | Konsequenz ohne Härtung |
|---|---|---|---|
| **SR-1** | Nicht-atomarer `consumeResult` ohne `IS NULL`-Guard + fehlender Batch-Konsum | `LmaaDatabase.kt:547-554` (`WHERE jobId = :jobId AND status IN ('SUCCEEDED', 'FAILED', 'CANCELLED')`), `AnalysisJobRepository.kt:84-86` (Rückgabewert `Int` wird verworfen) | Mehrfache/konkurrierende Konsumversuche können denselben `SUCCEEDED`-Job mehrfach öffnen; sequenzielles Konsumieren mehrerer Jobs per `forEach` erzeugt Zwischen-Emissionen mit `size == 1`. |
| **SR-2** | Einzel-Slot-`incomingShare` + vorzeitiges Konsumieren bei `enqueueInProgress == true` | `MainActivity.kt:86-96, 151-179, 331, 445-451` | Ein zweiter `onNewIntent` während `SecretStoreUiState.Loading` überschreibt den ersten Share. Feuert `LaunchedEffect` während `enqueueInProgress == true`, kehrt `startAnalysis` in Zeile 331 sofort per `return` zurück und Zeile 449 ruft trotzdem `onShareConsumed(share.sequence)` auf — Share-Verlust. `SavedInstanceState` sichert zudem nur 1 Share statt einer Queue. |
| **SR-3** | TOCTOU-Race in `AnalysisWorkScheduler.enqueue` (`ExistingWorkPolicy.REPLACE`) & `reconcile` + verschluckte `CancellationException` | `BriefingAnalysisWorker.kt:204-232`, `MainActivity.kt:406-410` | `enqueue` liest `getWorkInfosForUniqueWork` und ruft danach `ExistingWorkPolicy.REPLACE` auf; konkurrierendes `reconcile()` + `enqueue()` kann einen bereits laufenden Worker abbrechen und neu starten. Zusätzlich fängt `MainActivity.kt:408` `catch (_: Exception)` auch `CancellationException` ab und markiert valide Jobs bei Activity-Recreation fälschlich als `LOCAL_SCHEDULER_ERROR`. |
| **SR-4** | Notification-ID kann `0` sein, `PendingIntent` ohne Flags & Background-`setForeground`-Crash unter Android 13–17 | `BriefingAnalysisWorker.kt:56, 112, 117, 169-189` (`jobId.hashCode() and Int.MAX_VALUE`; `Intent(applicationContext, MainActivity::class.java)` ohne Flags) | Für `hashCode == 0` oder `Int.MIN_VALUE` ergibt `and Int.MAX_VALUE == 0` (`Service.startForeground(0, ...)` unzulässig; betrifft über `workNotification()` auch `BriefingChatWorker` in `BriefingChat.kt:67`). Fehlende Flags auf Notification-`PendingIntent` begünstigen unnötige Activity-Stacks. Verlässt `MainActivity` beim schnellen Wechsel zurück zu YouTube sofort den Vordergrund, kann `setForeground(...)` unter Android 13–17 (`targetSdk 36`) `ForegroundServiceStartNotAllowedException` (`IllegalStateException`) werfen und den Worker abbrechen. |
| **SR-5** | Parallele RapidAPI-Bursts bei aktivem Opt-in + `FOC-001`-Konflikt bei fremdem Share | `BriefingAnalysisWorker.kt:74-103`, `RapidApiTranscriptProvider.kt:26-92`, `MainActivity.kt:399-405` | Bei aktiviertem RapidAPI (`FALLBACK`/`PREFERRED`) können zwei parallele Worker zeitgleich RapidAPI anfragen und unnötig HTTP 429 auslösen. Zudem bricht `MainActivity.kt:399-405` (`if (focused && question.isBlank())`) einen fremden parallelen Share ab, wenn gerade der „Gezielte Frage“-Dialog für ein anderes Video offen ist. |

### 1.4 Widerlegte Hypothesen (Dokumentierte Abgrenzung)

Folgende Bereiche wurden am Code geprüft und sind **nicht** Ursache von `lmaa-atw`:
- **Room FK/Cascade:** `transcripts` und `briefings` verwenden `ForeignKey.RESTRICT` (`LmaaDatabase.kt:42, 65, 71`), `upsertVideo` nutzt `@Upsert` (`LmaaDatabase.kt:194`, kein `DELETE`). Zwei parallele Briefings für dieselbe `videoId` kollidieren nicht (eigenes `transcriptId`, eigenes `briefingId`, eigene UUID-`portableId`).
- **Multi-Prozess-DB-Konflikt:** Im Manifest existiert nur der Default-Prozess; `LmaaDatabase.getInstance(context)` ist Singleton im SQLite-WAL-Modus.
- **Chaquopy / Python / OkHttp / SecretStore:** `LocalTranscriptProvider.ensurePythonStarted()` ist per `synchronized(pythonStartupLock)` geschützt (`LocalTranscriptProvider.kt:62-69`), `lmaa_transcript.py:29-70` nutzt pro Aufruf eine frische `YouTubeTranscriptApi()`-Instanz ohne veränderlichen Modulzustand, `ProviderHttpClient.shared` und `ProviderSecretStore` (DataStore) sind thread-safe.

### 1.5 Unverrückbare Invarianten & Nicht-Ziele

- **INV-1 (Kein Room-Schema-Change):** Room-Schema bleibt exakt bei **Version 4** (`LmaaDatabase.kt:567`). Keine Änderung an `@Entity`-Tabellen/Spalten/Indizes, keine neue Migration, `android/app/schemas/.../4.json` bleibt unverändert. Alle benötigten Spalten in `analysis_jobs` (`jobId`, `canonicalUrl`, `status`, `stage`, `briefingId`, `errorCode`, `resultConsumedAtEpochMillis`, `createdAtEpochMillis`, `updatedAtEpochMillis`) existieren bereits.
- **INV-2 (Test-Isolation `TST-001`):** Instrumentierungstests laufen ausschließlich gegen den Build-Type `instrumented` (`de.lmaa.app.testbed`), niemals gegen die täglich genutzte Installation `de.lmaa.app`. Keine neue Test-Dependency (`work-testing` o. ä.) in `build.gradle.kts` erforderlich.
- **INV-3 (Regressionsfreiheit bestehender Anforderungen):**
  - `INT-001` / `INT-002`: Exaktes `ACTION_SEND`/`text/plain`-Ziel, Launch-Intent-Bereinigung (`removeExtra(EXTRA_TEXT)` + `ACTION_MAIN`), Ignorieren von `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY`, `SavedInstanceState`-Persistierung offener Shares.
  - `FOC-001`: Atomare SQL-Statusgrenze (`pauseBeforeGeneration` vor `BRIEFING`), spätes normales Ergebnis läuft im Hintergrund weiter und bleibt in der Historie, gezielte Frage hängt Anweisung an den Stil-Snapshot an.
  - `STY-003`: Aktiver Stil wird beim Enqueue weiterhin direkt aus Room über `styleRepository.selected()` gelesen (unabhängig von UI-Flow-Emissionen).
  - `UX-002` & `HIS-001`: Duplikatdialog (`historyRepository.findLatest(canonicalUrl)`) und gezieltes Löschen einzelner Briefings bleiben voll erhalten.
  - `CHAT-001`: `BriefingChat` und `BriefingChatWorker` bleiben unverändert funktionsfähig (profitieren zusätzlich von `WorkNotificationIds`).
  - `FAL-001` / `COST-001`: RapidAPI bleibt Opt-in; innerhalb jedes Jobs laufen Primär- und Zweitprovider streng sequenziell; `ProviderUsageDao.recordAttempt` bleibt atomarer SQL-Upsert; zusätzlich werden parallele RapidAPI-HTTP-Aufrufe zwischen Jobs über einen `Mutex` serialisiert.
- **Nicht-Ziele:**
  - Kein eigenes Backend, kein neues Datenbankschema, keine Änderung am `lmaa-history` v1 Transferformat (`MIG-001`), keine Änderung am OpenAI-Modell (`gpt-5.6-sol`) oder Prompt-Vertrag (`STY-002`).
  - Kein automatisches Unterdrücken zweier bewusster paralleler Starts für dieselbe `canonicalUrl`, solange noch kein fertiges Briefing in `briefings` existiert (die Duplikatprüfung bleibt an `historyRepository.findLatest(canonicalUrl)` gebunden, sodass `FOC-001` und bewusste Mehrfachläufe konsistent funktionieren).
  - Kein künstliches Global-Limit auf 1 parallelen OpenAI-Worker (WorkManager begrenzt die Parallelität über seinen Standard-Executor natürlich auf 2–4 Threads).

---

## 2. Funktionale & Architektonische Anforderungen

### REQ-ATW-01: Single-Task-Activity-Instanzmodell & `INT-002`-Erhalt

**Ziel:** Es existiert geräteweit höchstens eine `MainActivity`-Instanz. Jeder eingehende `ACTION_SEND`-Share landet deterministisch in genau dieser Instanz (`onCreate` bei Kaltstart, `onNewIntent` bei laufender/pausierter Instanz), ohne dass ein zweites Fenster entsteht.

**Begründung `singleTask` vs. `standard` / `singleTop`:**
- `standard` erzeugt bei jedem Share aus YouTube/Browser eine neue Instanz im fremden Aufrufer-Task (RC-1).
- `singleTop` genügt **nicht**, weil es eine bestehende `MainActivity` nur dann wiederverwendet, wenn sie bereits an der Spitze *desselben* Tasks steht. Beim Teilen aus YouTube (Task B) oder Chrome (Task C), während LMAA bereits im Launcher-Task (Task A) oder im Split-Screen läuft, erzeugt `singleTop` dennoch eine zweite `MainActivity`-Instanz.
- `singleTask` garantiert eine einzige Instanz im eigenen LMAA-Task (Default-`taskAffinity = packageName`). Auch im Samsung-Split-Screen (YouTube links, LMAA rechts) routet Android `ACTION_SEND` über `onNewIntent` in die bestehende LMAA-Instanz.

**Manifest-Änderung (`android/app/src/main/AndroidManifest.xml:22-34`):**
```xml
        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:launchMode="singleTask">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/plain" />
            </intent-filter>
        </activity>
```

**Intent-Annahme & `INT-002`-Bereinigung (`MainActivity.kt`):**
```kotlin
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
```
- **Regeln:**
  1. `extractIncomingYoutubeText(...)` (`MainActivity.kt:182-193`) bleibt unverändert: nur `ACTION_SEND` + `text/plain`, `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0`, getrimmt nicht leer.
  2. Ist `acceptShareIntent(intent)` erfolgreich (`true`), wird `Intent.EXTRA_TEXT` entfernt und der gespeicherte Activity-Intent auf `ACTION_MAIN` zurückgesetzt — Recents-/History-Relaunch liefert den alten Share nie erneut aus (`INT-002`).
  3. Nicht-Share-Intents (z. B. Notification-Tap mit `ACTION_MAIN` oder Launcher-Resume) liefern `false`, verändern die Share-Queue nicht und überschreiben keine ausstehenden Shares.

**Abnahmekriterien:**
- **AC-ATW-01:** `PackageManager` löst `MainActivity` mit `ActivityInfo.LAUNCH_SINGLE_TASK` auf; `ACTION_SEND`/`text/plain` löst positiv und `text/html`, `image/png`, `ACTION_VIEW` lösen weiterhin negativ auf (`INT-001`).
- **AC-ATW-02:** Ein `ACTION_SEND`-Intent mit `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` fügt keinen Eintrag zur Queue hinzu (`INT-002`).

---

### REQ-ATW-02: Verlustfreie FIFO-Share-Queue, `PendingDuplicateQueue`, `SavedInstanceState` & nicht-selbstabbrechender Consumer

**Ziel:** Schnell hintereinander eintreffende Shares (während `SecretStoreUiState.Loading`, während eines laufenden DB-Enqueues oder während eines offenen Duplikat-Dialogs) gehen niemals verloren, brechen sich beim Konsumieren niemals selbst ab und überleben Activity-Recreation verlustfrei.

#### 2.2.1 Reine FIFO-Queue (`android/app/src/main/java/de/lmaa/app/PendingShareQueue.kt`)

*(Hinweis: Das bisherige `private data class IncomingShare(val sequence: Long, val text: String)` in `MainActivity.kt:195` wird vollständig entfernt und durch diese `internal data class IncomingShare` ersetzt, sodass kein Namenskonflikt im Package `de.lmaa.app` entsteht.)*

```kotlin
package de.lmaa.app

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
            val effectiveNext = maxOf(
                nextSequence,
                restored.maxOfOrNull { it.sequence } ?: 0L,
                latestEnqueuedSequence,
            )
            return PendingShareQueueState(
                nextSequence = effectiveNext,
                items = restored,
                latestEnqueuedSequence = latestEnqueuedSequence.coerceAtMost(effectiveNext),
            )
        }
    }
}
```

#### 2.2.2 Reine, `rememberSaveable`-gesicherte `PendingDuplicateQueue` (`android/app/src/main/java/de/lmaa/app/PendingDuplicateQueue.kt`)

*(Ersetzt `private data class PendingDuplicateRequest` in `MainActivity.kt:197-200`, überlebt Rotation/Config-Change ohne `Parcelable`-Boilerplate und liefert einen puren JVM-Test-Seam für `AC-ATW-06`.)*

```kotlin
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
```

In `MainActivity.kt` wird `PendingDuplicateQueueState` per `listSaver` in `rememberSaveable` gesichert:
```kotlin
private val PendingDuplicateQueueSaver = listSaver<PendingDuplicateQueueState, String>(
    save = { it.encode() },
    restore = { PendingDuplicateQueueState.restore(it) },
)
```

#### 2.2.3 `SavedInstanceState`-Persistierung in `MainActivity.kt`

```kotlin
private const val STATE_PENDING_SHARE_TEXTS = "pendingShareTexts"
private const val STATE_PENDING_SHARE_SEQUENCES = "pendingShareSequences"
private const val STATE_PENDING_SHARE_NEXT_SEQUENCE = "pendingShareNextSequence"
private const val STATE_PENDING_SHARE_LATEST_ENQUEUED = "pendingShareLatestEnqueued"
```

- In `onCreate(savedInstanceState)`:
  - `savedInstanceState == null`: `acceptShareIntent(intent)`.
  - `savedInstanceState != null`: `pendingShares.value = PendingShareQueueState.restore(...)` aus obigen vier Keys (kein erneutes Lesen von `intent`, da `INT-002` den Launch-Intent bereits bereinigt hat).
- In `onSaveInstanceState(outState)`:
  - Speichert `STATE_PENDING_SHARE_TEXTS` (`putStringArrayList`), `STATE_PENDING_SHARE_SEQUENCES` (`putLongArray`), `STATE_PENDING_SHARE_NEXT_SEQUENCE` (`putLong`) und `STATE_PENDING_SHARE_LATEST_ENQUEUED` (`putLong`), solange `items.isNotEmpty()` oder `nextSequence > 0L`.

#### 2.2.4 Navigation bei neuem Share vs. Queue-Fortschritt

- `LmaaApp` merkt sich `var handledNavigationSequence by rememberSaveable { mutableStateOf(0L) }`.
- Über `LaunchedEffect(pendingShares.latestEnqueuedSequence)`:
  - Nur wenn `pendingShares.latestEnqueuedSequence > handledNavigationSequence`:
    - `handledNavigationSequence = pendingShares.latestEnqueuedSequence`
    - `detailId = null`
    - `destination = AppDestination.HOME`
- **Effekt:** Ein neu eintreffender Share holt den Nutzer von Detail/Settings/Styles gezielt auf Home. Das reine Weiterrücken der Queue nach Konsum eines früheren Elements reißt jedoch keine nachfolgende bewusste Navigation (z. B. Klick auf den Link im Duplikat-Dialog) wieder weg.

#### 2.2.5 Nicht-selbstabbrechender Share- & `regenerationUrl`-Consumer + `enqueueMutex` + `NonCancellable`

**Kritische Concurrency-Invariante (verhindert Self-Cancellation vor `workScheduler.enqueue()`):**
Weder der Share-Consumer noch der `regenerationUrl`-Consumer darf auf `pendingShares.head?.sequence` bzw. `regenerationUrl` als `LaunchedEffect`-Key laufen! Andernfalls würde das Entfernen des Eintrags (`onDurableHandoff()`) den Key sofort ändern, Compose würde den `LaunchedEffect` vor `workScheduler.enqueue(job.jobId)` abbrechen (`CancellationException`), und der frisch erzeugte Job bliebe als ungeschedulter `ENQUEUED`-Row in Room bis zum App-Neustart liegen.

**Verbindliches Ziel-Muster auf `LmaaApp`-Ebene:**
```kotlin
private enum class SubmissionSource {
    SHARE,
    MANUAL,
    FOCUSED,
    DUPLICATE_CONFIRM,
    REGENERATION,
}
```
```kotlin
    val latestPendingShares by rememberUpdatedState(pendingShares)

    // 1. Nicht-selbstabbrechender FIFO-Share-Consumer (NICHT auf head?.sequence gekeyt!)
    LaunchedEffect(secretStoreState, analysisJobRepository, workScheduler) {
        if (secretStoreState is SecretStoreUiState.Loading) return@LaunchedEffect
        snapshotFlow { latestPendingShares.head }
            .distinctUntilChanged()
            .collect { share ->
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
```

**Verbindlicher Ablauf von `suspend fun submitAnalysis(...)` (serialisiert über `enqueueMutex`):**
```kotlin
    suspend fun submitAnalysis(
        rawInput: String,
        checkForDuplicate: Boolean = true,
        question: String = "",
        source: SubmissionSource,
        onDurableHandoff: () -> Unit = {},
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
                    localErrorCode = when (parsed) {
                        YoutubeUrlParseResult.Error.EMPTY -> "URL_EMPTY"
                        YoutubeUrlParseResult.Error.INVALID -> "URL_INVALID"
                        YoutubeUrlParseResult.Error.AMBIGUOUS -> "URL_AMBIGUOUS"
                    }
                    onDurableHandoff()
                    return@withLock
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
                    } catch (_: Exception) {
                        localErrorCode = "LOCAL_JOB_ERROR"
                        onDurableHandoff()
                        return@withContext
                    }
                    onDurableHandoff()
                    try {
                        workScheduler.enqueue(job.jobId)
                    } catch (_: Exception) {
                        analysisJobRepository.markFailed(job.jobId, "LOCAL_SCHEDULER_ERROR")
                    }
                }
            }
        } finally {
            if (source == SubmissionSource.MANUAL) activeManualSubmits -= 1
        }
    }
```

- **Garantien dieser Implementierung:**
  1. `snapshotFlow { latestPendingShares.head }.collect { ... }` bricht sich bei `onShareConsumed(...)` niemals selbst ab; der nächste Share wird strikt nach Abschluss des aktuellen `submitAnalysis`-Laufs verarbeitet.
  2. `withContext(NonCancellable)` garantiert, dass nach `analysisJobRepository.create(...)` sowohl `onDurableHandoff()` als auch `workScheduler.enqueue(job.jobId)` vollständig durchlaufen — kein hängender `ENQUEUED`-Job und kein verlorener/doppelter Share bei Rotation.
  3. `activeManualSubmits > 0` (`manualSubmitInProgress`) sperrt nur den manuellen Button gegen Doppelklick; Hintergrund-Shares lassen Eingabefeld und Button nicht flackern.
  4. `SecretStoreUiState.Error` konsumiert sowohl Shares als auch `regenerationUrl` kontrolliert mit `localErrorCode = "SECRET_STORE_ERROR"` statt endlos zu blockieren.

**Abnahmekriterien:**
- **AC-ATW-03:** Zwei Shares, die vor `SecretStoreUiState.Ready` eintreffen, werden beide in FIFO-Reihenfolge verarbeitet; keiner wird überschrieben.
- **AC-ATW-04:** Activity-Recreation bei 2 offenen Shares in der Queue restauriert exakt beide Einträge inkl. Reihenfolge und eindeutigen Sequenznummern.
- **AC-ATW-05:** Ein eingehender Share während eines aktiven `enqueue`-Vorgangs geht nicht verloren und bricht `workScheduler.enqueue(...)` des laufenden Shares nicht ab; beide landen in Room und WorkManager.
- **AC-ATW-06:** Ein Duplikat-Share A öffnet den Duplikat-Dialog (`UX-002`), ohne einen laufenden Job B abzubrechen; ein nachfolgender Share C (neu) startet sofort parallel; ein nachfolgender Duplikat-Share D bleibt in `PendingDuplicateQueue` (auch über Rotation hinweg) und erscheint nach Entscheidung über A auf allen 4 Exit-Pfaden.

---

### REQ-ATW-03: Parallele Analyse-Jobs & Entfernung des destruktiven Auto-Cancel

**Ziel:** Das Starten einer neuen Analyse (per Share, Direkteingabe, Duplikat-„Neu erstellen“, Detail-„Mit aktivem Stil neu erstellen“ oder gezielter Frage) darf **niemals** andere laufende oder wartende Analyse-Jobs abbrechen.

**Konkrete Änderungen in `MainActivity.kt`:**
1. **Vollständige Entfernung** der Zeilen `358-363` in `MainActivity.kt`:
   ```kotlin
   // ENTFERNEN:
   // currentJob?.takeIf { !it.status.isTerminal && !it.isBackground && it.jobId.toString() != backgroundJobId }?.let {
   //     workScheduler.cancel(analysisJobRepository, it.jobId)
   // }
   // currentJob?.takeIf { it.status.isTerminal }?.let {
   //     analysisJobRepository.consumeResult(it.jobId)
   // }
   ```
2. **Kein Verlust bei `enqueue`:** Die Übergabe `create() + onDurableHandoff() + workScheduler.enqueue(job.jobId)` läuft im `withContext(NonCancellable)`-Block (siehe `REQ-ATW-02` 2.2.5); in allen übrigen Suspend-Blöcken wird `CancellationException` explizit vor `catch (_: Exception)` weitergeworfen (`catch (exception: CancellationException) { throw exception }`).
3. **Expliziter Nutzer-Abbruch pro `jobId`:**
   - Jede aktive Job-Karte in der UI ruft ausschließlich `appScope.launch { workScheduler.cancel(analysisJobRepository, job.jobId) }` für die konkret gewählte `jobId` auf. Alle anderen aktiven Jobs laufen unberührt weiter.
4. **Neuerstellung aus Detailansicht (`regenerationUrl`) & Duplikat-Dialog (`checkForDuplicate = false`):**
   - Nutzen denselben `submitAnalysis`-Pfad mit `checkForDuplicate = false` und brechen keine laufenden Jobs ab.

**Abnahmekriterien:**
- **AC-ATW-07:** Start von Job B während Job A in `ENQUEUED`/`RUNNING` ist lässt Status und WorkManager-Auftrag von Job A unverändert; beide Jobs können unabhängig voneinander `SUCCEEDED` erreichen und erzeugen zwei separate Einträge in `briefings`.
- **AC-ATW-08:** Nutzer-Abbruch auf Job A setzt ausschließlich Job A auf `CANCELLED` und cancelt ausschließlich `lmaa-analysis-<jobA>`; Job B läuft bis `SUCCEEDED` weiter.

---

### REQ-ATW-04: Multi-Job-sichere `FOC-001`-Interaktion (Gezielte Fragen)

**Ziel:** `FOC-001` funktioniert vollständig deterministisch sowohl für Einzel- als auch für Parallel-Jobs, ohne jemals fremde parallele Videos zu stornieren oder zu unterdrücken.

#### Analyse der bisherigen Schwachstellen
1. `backgroundJobId: String?` (`MainActivity.kt:322`) war ein fragiler Einzel-String im UI-State, obwohl Room bereits `resultConsumedAtEpochMillis != null` (`AnalysisJob.isBackground`) dauerhaft speichert.
2. `onFocused` (`MainActivity.kt:489-497`) operierte blind auf `currentJob` (konnte ein fremdes Video treffen!).
3. `MainActivity.kt:399-405` (`if (focused && question.isBlank())`) verwarf **jeden** während des offenen Fokus-Dialogs eintreffenden Share — selbst wenn der Share ein völlig anderes Video betraf — und prüfte erst **nach** `checkForDuplicate`.

#### Ziel-Design (`android/app/src/main/java/de/lmaa/app/AnalysisFocusPolicy.kt`, rein & JVM-testbar)

```kotlin
package de.lmaa.app

import de.lmaa.app.history.AnalysisJob
import de.lmaa.app.history.AnalysisJobStatus
import java.util.UUID

internal object AnalysisFocusPolicy {
    fun jobsToPauseForFocus(
        activeJobs: List<AnalysisJob>,
        targetJobId: UUID?,
        focusCanonicalUrl: String?,
    ): List<AnalysisJob> {
        val candidates = activeJobs.filter { job ->
            (job.status == AnalysisJobStatus.ENQUEUED || job.status == AnalysisJobStatus.RUNNING) &&
                !job.isBackground
        }
        if (targetJobId != null) {
            return candidates.filter { it.jobId == targetJobId }
        }
        if (focusCanonicalUrl.isNullOrBlank()) return emptyList()
        return candidates.filter { it.canonicalUrl == focusCanonicalUrl }
    }

    fun shouldSkipRacingNormalStart(
        focused: Boolean,
        question: String,
        candidateCanonicalUrl: String,
        focusCanonicalUrl: String?,
    ): Boolean = focused &&
        question.isBlank() &&
        !focusCanonicalUrl.isNullOrBlank() &&
        candidateCanonicalUrl == focusCanonicalUrl
}
```

#### Ablauf bei Auslösung von „Gezielte Frage“ (in `LmaaApp`)
- **Persistenter Dialog-State (`rememberSaveable`):**
  - `var focused by rememberSaveable { mutableStateOf(false) }`
  - `var focusText by rememberSaveable { mutableStateOf("") }`
  - `var focusUrl by rememberSaveable { mutableStateOf("") }`
  - `var focusCanonicalUrl by rememberSaveable { mutableStateOf<String?>(null) }`
- **Zwei Einstiegspunkte:**
  1. **Auf einer konkreten aktiven Job-Karte** (`openFocusedForJob(job: AnalysisJob)`):
     - `focusUrl = job.canonicalUrl`
     - `focusCanonicalUrl = job.canonicalUrl`
     - `focused = true`
     - Zielmenge: `AnalysisFocusPolicy.jobsToPauseForFocus(activeJobs, targetJobId = job.jobId, focusCanonicalUrl = job.canonicalUrl)` (exakt dieser eine Job!).
  2. **Über den „Gezielte Frage“-Button neben dem URL-Feld** (`openFocusedFromInput()`):
     - `focusUrl = input`
     - `focusCanonicalUrl = (YoutubeUrlParser.parse(input) as? YoutubeUrlParseResult.Success)?.canonicalUrl`
     - `focused = true`
     - Zielmenge: `AnalysisFocusPolicy.jobsToPauseForFocus(activeJobs, targetJobId = null, focusCanonicalUrl = focusCanonicalUrl)` (nur aktive, nicht-hintergrundmarkierte Jobs **derselben** `canonicalUrl`, niemals fremde Videos!).
- **Atomare SQL-Grenze je Ziel-Job auf `appScope`:**
  ```kotlin
  appScope.launch {
      targets.forEach { job ->
          analysisJobRepository.keepInBackground(job.jobId)
          if (analysisJobRepository.pauseBeforeGeneration(job.jobId)) {
              workScheduler.cancel(analysisJobRepository, job.jobId)
          }
      }
  }
  ```
  - **Früh (`TRANSCRIPT`/`METADATA`):** `pauseBeforeGeneration` liefert `true` -> atomar `CANCELLED` + `resultConsumedAtEpochMillis = now`, WorkManager-Job wird abgebrochen.
  - **Spät (`BRIEFING`/`PERSISTING`):** `pauseBeforeGeneration` liefert `false` -> Job bleibt `RUNNING`, aber `keepInBackground` hat `resultConsumedAtEpochMillis = now` gesetzt (`isBackground == true`). Wenn er abschließt, speichert `BriefingDao.persistCompletedAnalysisForJob` das normale Briefing regulär in `briefings` (Historie), **ohne** `resultConsumedAtEpochMillis` zurückzusetzen. Damit taucht er nie in `observeUnconsumedTerminal()` auf und öffnet sich niemals ungefragt über den Fokus-Flow!
- **Wegfall von `backgroundJobId`:** Das Einzel-Feld `var backgroundJobId by rememberSaveable { ... }` wird vollständig entfernt; die persistente Source of Truth ist `AnalysisJob.isBackground` (`resultConsumedAtEpochMillis != null`) in Room.
- **Dialog-Layout & Reset-Pfade (150-%-Schrift & Querformat + Tastatur):**
  - Inhalt des `AlertDialog` liegt in einer `Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp))` und zeigt oben sichtbar die Ziel-URL (`focusCanonicalUrl ?: focusUrl`) als Kontextzeile (`MaterialTheme.typography.labelMedium`).
  - **Dismiss (`onDismissRequest` und „Schließen“-Button):** setzt stets `focused = false; focusCanonicalUrl = null; focusUrl = ""` (verhindert hängenbleibende `focusCanonicalUrl`).
  - **Absenden (`confirmButton`):** `val targetUrl = focusUrl; val question = focusText; focused = false; focusCanonicalUrl = null; focusUrl = ""; focusText = ""` -> `appScope.launch { submitAnalysis(targetUrl, checkForDuplicate = false, question = question, source = SubmissionSource.FOCUSED) }`.
- **Racing-Normal-Start-Prüfung VOR `checkForDuplicate`:** Siehe `submitAnalysis` in 2.2.5. Trifft während des offenen Fokus-Dialogs ein konkurrierender Normal-Start für **dasselbe** Video (`shouldSkipRacingNormalStart == true`) ein, wird weder ein Duplikat-Dialog noch ein redundanter Normal-Job erzeugt. Trifft ein Share für ein **anderes** Video ein (`shouldSkipRacingNormalStart == false`), wird das andere Video normal parallel eingereiht.

**Abnahmekriterien:**
- **AC-ATW-09:** „Gezielte Frage“ auf Video A während Video B läuft, pausiert/markiert ausschließlich Video A (früh: `CANCELLED`; spät: `isBackground = true` -> landet in Historie ohne Auto-Open); Video B bleibt aktiv und unberührt.
- **AC-ATW-10:** Ein Share für Video B während offenem Fokus-Dialog für Video A wird normal als Job B eingereiht und nicht still verworfen; ein konkurrierender Normal-Share für Video A erzeugt weder Duplikat-Dialog noch zweiten Normal-Job.

---

### REQ-ATW-05: Room DAO & Repository — Multi-Job-Beobachtung & atomarer Einzel-/Batch-Konsum

**Ziel:** Vollständige Sichtbarkeit aller parallelen aktiven und unkonsumierten abgeschlossenen Jobs auf unverändertem Room-Schema v4 sowie atomare, idempotente Einzel- und Batch-Konsum-Semantik.

#### Exakte SQL-Queries in `AnalysisJobDao` (`android/app/src/main/java/de/lmaa/app/history/LmaaDatabase.kt`)

```kotlin
    @Query(
        """
        SELECT *
          FROM analysis_jobs
         WHERE status IN ('ENQUEUED', 'RUNNING')
         ORDER BY createdAtEpochMillis ASC, jobId ASC
        """,
    )
    fun observeActive(): Flow<List<AnalysisJobEntity>>

    @Query(
        """
        SELECT *
          FROM analysis_jobs
         WHERE status IN ('SUCCEEDED', 'FAILED')
           AND resultConsumedAtEpochMillis IS NULL
         ORDER BY updatedAtEpochMillis ASC, jobId ASC
        """,
    )
    fun observeUnconsumedTerminal(): Flow<List<AnalysisJobEntity>>

    @Query(
        """
        UPDATE analysis_jobs
           SET resultConsumedAtEpochMillis = :consumedAt,
               updatedAtEpochMillis = :consumedAt
         WHERE jobId = :jobId
           AND status IN ('SUCCEEDED', 'FAILED', 'CANCELLED')
           AND resultConsumedAtEpochMillis IS NULL
        """,
    )
    suspend fun consumeResult(jobId: String, consumedAt: Long): Int

    @Query(
        """
        UPDATE analysis_jobs
           SET resultConsumedAtEpochMillis = :consumedAt,
               updatedAtEpochMillis = :consumedAt
         WHERE jobId IN (:jobIds)
           AND status IN ('SUCCEEDED', 'FAILED', 'CANCELLED')
           AND resultConsumedAtEpochMillis IS NULL
        """,
    )
    suspend fun consumeResults(jobIds: List<String>, consumedAt: Long): Int
```

- **Umgang mit Alt-Methode `observeCurrent()`:** `observeCurrent()` in `AnalysisJobDao` und `val current: Flow<AnalysisJob?>` in `AnalysisJobRepository` dürfen für bestehende Test-Kompatibilität erhalten bleiben (reine Lese-Query ohne Schema-Änderung), dürfen aber im Produktionscode (`MainActivity.kt`) **nicht mehr** verwendet werden.

#### Repository-Erweiterungen in `AnalysisJobRepository.kt`

```kotlin
    val active: Flow<List<AnalysisJob>> =
        dao.observeActive().map { entities -> entities.map { it.toModel() } }

    val unconsumedTerminal: Flow<List<AnalysisJob>> =
        dao.observeUnconsumedTerminal().map { entities -> entities.map { it.toModel() } }

    suspend fun consumeResult(jobId: UUID): Boolean =
        dao.consumeResult(jobId.toString(), clock()) == 1

    suspend fun consumeResults(jobIds: List<UUID>): Int {
        if (jobIds.isEmpty()) return 0
        return dao.consumeResults(jobIds.map(UUID::toString), clock())
    }
```

- **Semantik nach Status:**
  - `ENQUEUED` / `RUNNING`: erscheinen vollständig (FIFO nach `createdAtEpochMillis ASC, jobId ASC`) in `active` (inkl. `isBackground`-Flag aus `resultConsumedAtEpochMillis != null`).
  - `SUCCEEDED` mit `resultConsumedAtEpochMillis IS NULL`: erscheinen in `unconsumedTerminal` und werden atomar über `consumeResult(jobId): Boolean` bzw. `consumeResults(jobIds): Int` exakt einmal verarbeitet.
  - `SUCCEEDED` nach `keepInBackground` (`resultConsumedAtEpochMillis != null`): erscheinen **nicht** in `unconsumedTerminal` (spätes `FOC-001`-Ergebnis bleibt still in der Historie).
  - `FAILED` mit `resultConsumedAtEpochMillis IS NULL`: erscheinen in `unconsumedTerminal` und bleiben sichtbar, bis der Nutzer die jeweilige Fehlerkarte schließt (`consumeResult(jobId)`). Sie blockieren weder andere laufende Jobs noch werden sie von neuen Jobs verdeckt.
  - `CANCELLED`: setzt bereits bei `cancel()` / `pauseBeforeGeneration()` `resultConsumedAtEpochMillis = :updatedAt` und taucht daher nie in `unconsumedTerminal` auf.

**Abnahmekriterien:**
- **AC-ATW-11:** Room-Schema-Version bleibt `4`; `LmaaDatabaseMigrationInstrumentedTest` (`1→4`, `3→4`) und `python android/scripts/check-migration.py` bestehen unverändert.
- **AC-ATW-12:** Zwei parallele aktive Jobs erscheinen beide in `active`; bei `SUCCEEDED` von Job A erscheint Job A in `unconsumedTerminal`, während Job B weiter in `active` bleibt.
- **AC-ATW-13:** Der erste Aufruf von `consumeResult(jobA)` liefert `true`, jeder weitere Aufruf liefert `false`; `consumeResults(listOf(jobA, jobB))` konsumiert beide atomar in einem Statement (Rückgabe `2`), zweiter Aufruf liefert `0`, leere Liste liefert sofort `0`.
- **AC-ATW-14:** Ein `keepInBackground`-Job, der anschließend via `saveForJob` mit `SUCCEEDED` abschließt, persistiert das Briefing in `briefings` und erscheint **nicht** in `unconsumedTerminal`.

---

### REQ-ATW-06: State-Hoisting, Multi-Job-UI & nicht-selbstabbrechende Auto-Open-Regeln

**Ziel:** Sauberes State-Hoisting in `LmaaApp`, transparente Bedienung mehrerer paralleler Jobs und Fehler in Hoch-/Querformat, Dark Mode und 150-%-Schriftgröße sowie eine race-freie Auto-Open-Ausführung, die weder sich selbst abbricht noch ein aktuell gelesenes Briefing oder einen offenen Dialog wegreißt.

#### 2.6.1 Explizites State-Hoisting (`LmaaHomeScreen` -> `LmaaApp`)

Folgende Zustände und Operationen leben zentral in `LmaaApp` (oberhalb des `when`-Screen-Routers), sodass sie über Screen-Wechsel (`HOME` / `DETAIL` / `SETTINGS` / `STYLES`) hinweg stabil bleiben:
- Navigation: `destination: AppDestination`, `detailId: Long?`, `detail: StoredBriefing?`, `regenerationUrl: String?`, `handledNavigationSequence: Long` (alle relevanten Keys `rememberSaveable`).
- Eingabe & lokale Fehler: `input: String` (`rememberSaveable`), `localErrorCode: String?` (`rememberSaveable`), `activeManualSubmits: Int` (`mutableIntStateOf(0)`, abgeleitet `val manualSubmitInProgress = activeManualSubmits > 0`).
- Concurrency-Sperren: `enqueueMutex = remember { Mutex() }`, `autoOpenMutex = remember { Mutex() }`.
- Fokus-Dialog (`FOC-001`): `focused: Boolean`, `focusText: String`, `focusUrl: String`, `focusCanonicalUrl: String?` (alle vier `rememberSaveable`).
- Duplikat-Dialog (`UX-002`): `pendingDuplicates: PendingDuplicateQueueState` (`rememberSaveable(stateSaver = PendingDuplicateQueueSaver)`).
- Room-Flows: `activeJobs` (`analysisJobRepository.active`), `unconsumedTerminal` (`analysisJobRepository.unconsumedTerminal`), abgeleitet `failedJobs = unconsumedTerminal.filter { it.status == AnalysisJobStatus.FAILED }`.
- Aktionen: `submitAnalysis(...)`, `openFocusedForJob(...)`, `openFocusedFromInput()`, `cancelJob(jobId)`, `dismissFailedJob(jobId)`, `dismissLocalError()`.

Entfernt aus `MainActivity.kt`:
- `private data class IncomingShare` (`MainActivity.kt:195`) -> ersetzt durch `PendingShareQueue.kt`.
- `private data class PendingDuplicateRequest` (`MainActivity.kt:197-200`) -> ersetzt durch `PendingDuplicateQueue.kt`.
- `private sealed interface AnalysisUiState` (`MainActivity.kt:1144-1148`) und `private fun analysisUiState(...)` (`MainActivity.kt:601-618`) -> vollständig ersetzt durch `activeJobs`, `failedJobs`, `localErrorCode` und `manualSubmitInProgress`.
- `var backgroundJobId` (`MainActivity.kt:322`) -> ersetzt durch Room-`AnalysisJob.isBackground`.
- Reaktives Überschreiben von `input` (`MainActivity.kt:441-443`) -> entfällt.

`LmaaHomeScreen` wird damit zu einer klaren, zustandslosen Präsentations-Composable, die ausschließlich `input`, `localErrorCode`, `manualSubmitInProgress`, `activeJobs`, `failedJobs`, `history`, `activeStyle` und Callbacks empfängt.

#### 2.6.2 Reine Auto-Open-Entscheidungslogik (`android/app/src/main/java/de/lmaa/app/AnalysisAutoOpenPolicy.kt`)

```kotlin
package de.lmaa.app

import de.lmaa.app.history.AnalysisJob
import de.lmaa.app.history.AnalysisJobStatus
import java.util.UUID

internal data class AutoOpenContext(
    val isOnHome: Boolean,
    val hasOpenDetail: Boolean,
    val hasModalDialog: Boolean,
    val hasPendingShares: Boolean,
)

internal sealed interface AutoOpenDecision {
    data object None : AutoOpenDecision
    data class OpenBriefing(val jobId: UUID, val briefingId: Long) : AutoOpenDecision
    data class KeepInHistory(val jobIds: List<UUID>) : AutoOpenDecision
}

internal object AnalysisAutoOpenPolicy {
    fun decide(
        unconsumedTerminal: List<AnalysisJob>,
        context: AutoOpenContext,
    ): AutoOpenDecision {
        val succeeded = unconsumedTerminal.filter { it.status == AnalysisJobStatus.SUCCEEDED }
        if (succeeded.isEmpty()) return AutoOpenDecision.None

        val canAutoOpenSingle = succeeded.size == 1 &&
            context.isOnHome &&
            !context.hasOpenDetail &&
            !context.hasModalDialog &&
            !context.hasPendingShares

        if (canAutoOpenSingle) {
            val job = succeeded.single()
            val briefingId = job.briefingId
            if (briefingId != null && !job.isBackground) {
                return AutoOpenDecision.OpenBriefing(jobId = job.jobId, briefingId = briefingId)
            }
        }
        return AutoOpenDecision.KeepInHistory(jobIds = succeeded.map { it.jobId })
    }
}
```

#### 2.6.3 Nicht-selbstabbrechende Beobachtung & Ausführung auf `LmaaApp`-Ebene (`MainActivity.kt`)

```kotlin
private data class AutoOpenSnapshot(
    val unconsumedTerminal: List<AnalysisJob>,
    val context: AutoOpenContext,
)
```
```kotlin
    val activeJobs by analysisJobRepository.active.collectAsState(initial = emptyList())
    val unconsumedTerminal by analysisJobRepository.unconsumedTerminal.collectAsState(initial = emptyList())
    val failedJobs = remember(unconsumedTerminal) {
        unconsumedTerminal.filter { it.status == AnalysisJobStatus.FAILED }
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

    // Sequenzieller, NICHT selbstabbrechender Auto-Open-Collector (kein Re-Key auf Room-Emissionen!)
    LaunchedEffect(analysisJobRepository, historyRepository) {
        snapshotFlow {
            AutoOpenSnapshot(
                unconsumedTerminal = unconsumedTerminal,
                context = AutoOpenContext(
                    isOnHome = destination == AppDestination.HOME,
                    hasOpenDetail = detailId != null,
                    hasModalDialog = focused || !pendingDuplicates.isEmpty,
                    hasPendingShares = !latestPendingShares.isEmpty,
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
                                    if (stored == null) {
                                        localErrorCode = "BRIEFING_NOT_FOUND"
                                    } else {
                                        detail = stored
                                        detailId = stored.briefingId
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
```

- **Garantierte UX- & Concurrency-Verträge:**
  1. **Keine Self-Cancellation bei `OpenBriefing`:** `historyRepository.find(...)` läuft **vor** `consumeResult(...)`, und der Collector ist niemals auf `unconsumedTerminal` gekeyt.
  2. **Keine Zwischen-Emission bei `KeepInHistory([job1, job2])`:** `consumeResults(decision.jobIds)` markiert alle Jobs in einem SQL-Statement; es entsteht niemals eine Zwischen-Emission `[job2]`, die fälschlich `OpenBriefing(job2)` auslösen könnte.
  3. **1-Video-Happy-Path (`UI-002`):** Frei auf Home -> `succeeded.size == 1` (auch wenn parallel ein `FAILED`-Job existiert!) -> Briefing öffnet direkt im `BriefingDetailScreen`.
  4. **Parallel-Fall A (erstes Briefing offen, zweites wird fertig):** `hasOpenDetail = true` -> `KeepInHistory([job2])` -> Briefing 2 bleibt still in Room-Historie; Briefing 1 wird **nicht** weggerissen.
  5. **Parallel-Fall B (beide fertig während App im Hintergrund):** `succeeded.size == 2` -> `KeepInHistory([job1, job2])` -> beide Briefings erscheinen direkt ganz oben in „Bisherige Briefings“.
  6. **Dialog-/Settings-Schutz:** Bei offenem Fokus-/Duplikat-Dialog (`hasModalDialog = true`) oder in `SETTINGS`/`STYLES` (`isOnHome = false`) werden fertige Jobs atomar still konsumiert.

#### 2.6.4 Modales Dialog-Gating (Fokus-Dialog & Duplikat-Dialog in `LmaaApp`)

1. **Fokus-Dialog (`FOC-001`):** Rendert nur, wenn `focused && destination == AppDestination.HOME && detailId == null`.
2. **Duplikat-Dialog (`UX-002`):** Rendert **strikt nur**, wenn `destination == AppDestination.HOME && detailId == null && !focused` (niemals über dem Fokus-Dialog oder `BriefingDetailScreen`!).
   - Lädt für `val head = pendingDuplicates.head` per `LaunchedEffect(head)` das zugehörige `StoredBriefing` über `historyRepository.find(head.briefingId)` (mit `catch (e: CancellationException) { throw e }`). Ist das Briefing inzwischen gelöscht (`loaded == null`), wird `pendingDuplicates = pendingDuplicates.pop()` automatisch ausgeführt.
   - **Alle 4 Exit-Pfade nutzen exakt `pendingDuplicates = pendingDuplicates.pop()` (`drop(1)`):**
     1. `onDismissRequest`: `pendingDuplicates = pendingDuplicates.pop()`
     2. `dismissButton` („Abbrechen“): `pendingDuplicates = pendingDuplicates.pop()`
     3. `confirmButton` („Neu erstellen“): `val url = head.canonicalUrl; pendingDuplicates = pendingDuplicates.pop(); appScope.launch { submitAnalysis(url, checkForDuplicate = false, source = SubmissionSource.DUPLICATE_CONFIRM) }`
     4. Link-Klick (bestehendes Briefing öffnen): `val existing = loaded; pendingDuplicates = pendingDuplicates.pop(); detail = existing; detailId = existing.briefingId`

#### 2.6.5 Multi-Job-Komponenten, `localErrorCode`-Lifecycle & `strings.xml`

1. **Eingabefeld & Start-Buttons bleiben parallel nutzbar:**
   - `OutlinedTextField`: `enabled = !manualSubmitInProgress`, `isError = localErrorCode?.startsWith("URL_") == true`.
   - `onInputChanged`: setzt `input = it` und **ausschließlich** `localErrorCode = null` (**niemals** `failedJobs` beim Tippen konsumieren!).
   - `Button(create_briefing_one_step)`: `enabled = !manualSubmitInProgress`.
   - `OutlinedButton(focused_question_button)`: `enabled = input.isNotBlank() && !manualSubmitInProgress`.
   - Beim Wechsel nach `AppDestination.SETTINGS` (`onOpenSettings`) wird `localErrorCode = null` zurückgesetzt.
2. **Lokale Fehleranzeige (`localErrorCode != null`):**
   - Kompakte Material-3-`Card` (`containerColor = MaterialTheme.colorScheme.errorContainer`) direkt unter der Button-Zeile:
     - `Text(text = analysisErrorMessage(code), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)`
     - `TextButton(onClick = onDismissLocalError, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer)) { Text(stringResource(R.string.dismiss)) }`
   - Deckt alle lokalen Fehlercodes ab: `URL_EMPTY`, `URL_INVALID`, `URL_AMBIGUOUS`, `OPENAI_KEY_MISSING`, `SECRET_STORE_ERROR`, `STYLE_LOAD_ERROR`, `LOCAL_HISTORY_ERROR`, `LOCAL_JOB_ERROR`, `LOCAL_SCHEDULER_ERROR`, `BRIEFING_NOT_FOUND`, `LOCAL_DELETE_ERROR`.
   - `analysisErrorMessage` ergänzt explizit: `"SECRET_STORE_ERROR" -> stringResource(R.string.secret_store_error)` und `"BRIEFING_NOT_FOUND" -> stringResource(R.string.local_history_error)` (oder spezifische bestehende Meldung).
3. **Aktive Analyse-Jobs (`activeJobs.isNotEmpty()`):**
   - Überschrift: `stringResource(R.string.active_analyses_title, activeJobs.size)`.
   - Pro `job` eine kompakte Material-3-`Card(Modifier.fillMaxWidth())` innerhalb der scrollbaren Primärspalte:
     - Zeile 1: Kanonische URL (`job.canonicalUrl`, weich umgebrochen) + Stilname (`job.style.name`, `MaterialTheme.typography.labelMedium`).
     - Optional bei `job.isBackground`: Hinweistext `stringResource(R.string.analysis_running_background)`.
     - Fortschrittszeile: `CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)` + Stage-Text (`job.stage ?: AnalysisStage.TRANSCRIPT`).
     - Aktionsleiste mit `FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp))`:
       - Wenn `!job.isBackground`: `OutlinedButton(onClick = { onFocusedForJob(job) }) { Text(stringResource(R.string.focused_question_button)) }`.
       - Immer: `OutlinedButton(onClick = { onCancelJob(job.jobId) }) { Text(stringResource(R.string.cancel_analysis)) }`.
4. **Unkonsumierte fehlgeschlagene Jobs (`failedJobs.isNotEmpty()`):**
   - Pro `job` eine `Card` mit `CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)`:
     - `job.canonicalUrl` + `job.style.name` (`MaterialTheme.typography.labelMedium`, `MaterialTheme.colorScheme.onErrorContainer`)
     - `analysisErrorMessage(job.errorCode ?: "BRIEFING_PIPELINE_ERROR")` (`MaterialTheme.typography.bodyMedium`, `MaterialTheme.colorScheme.onErrorContainer`)
     - `TextButton(onClick = { onDismissFailedJob(job.jobId) }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer)) { Text(stringResource(R.string.dismiss)) }` -> ruft `analysisJobRepository.consumeResult(job.jobId)` auf.
5. **Exakte 4 neue String-Ressourcen (`android/app/src/main/res/values/strings.xml`):**
   ```xml
   <string name="active_analyses_title">Laufende Analysen (%1$d)</string>
   <string name="analysis_running_background">Hintergrund · wird in der Historie gespeichert</string>
   <string name="focused_question_button">Gezielte Frage</string>
   <string name="dismiss">Schließen</string>
   ```
6. **Layout-Adaptivität & Theme:**
   - Nutzt unverändert `AdaptiveLayoutPolicy.useTwoPane(maxWidth.value, fontScale)` (`>= 900dp` effektive Breite -> Zwei-Spalten-Layout; Portrait oder 150-%-Schrift -> einspaltiges vertikales Scroll-Layout).
   - Verwendet ausschließlich Material-3-Theme-Rollen (`surfaceVariant`, `errorContainer`, `onErrorContainer`, `error`) -> hoher Kontrast in Light & Dark Mode.

**Abnahmekriterien:**
- **AC-ATW-15:** `AnalysisAutoOpenPolicy` erfüllt alle Verzweigungen (Leer, Failed-only, Single-Succeeded + Failed-Sibling auf Home -> `OpenBriefing`, Single-Home, Single-Detail, Single-Settings, Single-Dialog, Single-PendingShare, Single-Background, Single-NullBriefingId, Multi-Succeeded -> `KeepInHistory` ohne `FAILED`).
- **AC-ATW-16:** Bei 2 aktiven Jobs, 1 fehlgeschlagenen Job und lokalem Fehler sind alle Karten, Buttons, Dialoge und Texte auf Galaxy Tab S7+ im Hochformat, Querformat, Dark Mode und bei 150-%-Schriftgröße ohne Clipping les- und bedienbar.

---

### REQ-ATW-07: WorkManager-, Notification-, Background-Foreground- & Parallel-Worker-Härtung

**Ziel:** Race-freies Scheduling mit `ExistingWorkPolicy.KEEP` und dünnem Test-Seam, garantiert positive Notification-IDs (`!= 0`), sauberes `PendingIntent`-Task-Resume, Background-`setForeground`-Resilienz unter Android 13–17 sowie sichere parallele Worker-Ausführung inkl. sequenzieller RapidAPI-Anfragen.

#### 2.7.1 Deterministische, niemals `0` ergebende Notification-IDs (`android/app/src/main/java/de/lmaa/app/WorkNotificationIds.kt`)

```kotlin
package de.lmaa.app

import java.util.UUID

internal object WorkNotificationIds {
    fun notificationId(jobId: UUID): Int {
        val masked = jobId.hashCode() and Int.MAX_VALUE
        return if (masked == 0) 1 else masked
    }

    fun requestCode(jobId: UUID): Int = notificationId(jobId)
}
```
- Gilt automatisch für `BriefingAnalysisWorker` **und** `BriefingChatWorker` (`BriefingChat.kt:67`), da beide `Context.workNotification(jobId, status)` aufrufen.

#### 2.7.2 `PendingIntent`-Flags & Notification-Aufbau (`BriefingAnalysisWorker.kt:160-190`)

```kotlin
internal fun createResumeMainActivityIntent(context: Context): Intent =
    Intent(context.applicationContext, MainActivity::class.java).apply {
        action = Intent.ACTION_MAIN
        addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP,
        )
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
```

#### 2.7.3 Android 13–17 (`targetSdk 36`) Background-`setForeground`-Resilienz (`BriefingAnalysisWorker.kt`)

Im Zielworkflow wechselt der Nutzer direkt nach Share A zurück zu YouTube, um Video B zu teilen — `MainActivity` verlässt dabei sofort den Vordergrund. Startet ein `BriefingAnalysisWorker` oder wechselt seine Stage, während die App im Hintergrund liegt, kann Android 13–17 (`targetSdk 36`) bei `setForeground(...)` eine `ForegroundServiceStartNotAllowedException` werfen (Unterklasse von `IllegalStateException`).

**Verbindliche Hilfsmethode in `BriefingAnalysisWorker` (ersetzt alle direkten `setForeground(foregroundInfo(...))`-Aufrufe in Zeilen `56`, `112`, `117`):**
```kotlin
    private suspend fun trySetForegroundBestEffort(jobId: UUID, stage: AnalysisStage) {
        try {
            setForeground(foregroundInfo(jobId, stage))
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: IllegalStateException) {
            // Android 12+ (API 31-36): ForegroundServiceStartNotAllowedException inherits from
            // IllegalStateException. Continue background execution instead of aborting the job.
        }
    }
```
- **Wichtig:** `catch (exception: CancellationException) { throw exception }` steht **zwingend vor** `catch (_: IllegalStateException)`, da `CancellationException` von `IllegalStateException` erbt!
- Damit benötigt der Catch kein `@RequiresApi(31)` (volle Kompatibilität mit `minSdk 26` und `lintDebug` ohne `NewApi`-Warnung) und bewahrt den Worker vor einem unnötigen `BRIEFING_PIPELINE_ERROR`.

#### 2.7.4 Race-freies `AnalysisWorkScheduler` mit `AnalysisWorkEnqueuer`-Seam (`BriefingAnalysisWorker.kt`)

*(Hinweis: `import androidx.work.await` in `BriefingAnalysisWorker.kt` explizit aufnehmen — bereits im Projekt in `BriefingChat.kt:11, 119` über `work-runtime:2.11.2` genutzt.)*

```kotlin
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
```
- **Warum dies alle TOCTOU-Races schließt und Zero-Flake-Tests ermöglicht:**
  1. Kein manuelles `getWorkInfosForUniqueWork` -> `REPLACE`-Fenster mehr; `ExistingWorkPolicy.KEEP` ist in WorkManager atomar.
  2. `.await()` stellt sicher, dass Scheduling-Fehler synchron ankommen und `cancelUniqueWork` vollständig committet ist.
  3. `AnalysisWorkEnqueuer` macht `KEEP`, `reconcile()`-Re-Check gegen paralleles `cancel()` und zielgerichtetes `cancel()` 100 % deterministisch in `testDebugUnitTest` prüfbar — ohne `work-testing` in `build.gradle.kts` einzuführen oder `WorkManager` im Instrumentierungsprozess umzukonfigurieren.
  4. `constraints`-Injektion im Sekundärkonstruktor erlaubt es dem `AnalysisWorkSchedulerInstrumentedTest`, unerfüllte Constraints (`setRequiresDeviceIdle(true)` + `setRequiresCharging(true)`) zu injizieren, sodass der Live-`WorkManager` auf dem WLAN-Tablet `jobA`/`jobB` niemals vor den Assertions startet oder beendet!

#### 2.7.5 Parallele Worker-Sicherheit & RapidAPI-Serialisierung (`RapidApiTranscriptProvider.kt`)

| Komponente | Verhalten bei 2–4 parallelen `BriefingAnalysisWorker`-Läufen | Maßnahme |
|---|---|---|
| **Chaquopy / `youtube-transcript-api`** (`LocalTranscriptProvider.kt`, `lmaa_transcript.py`) | `ensurePythonStarted()` ist per `synchronized(pythonStartupLock)` geschützt; jeder Aufruf nutzt eigene `YouTubeTranscriptApi()`-Instanz; CPython gibt den GIL während Socket-I/O frei. | Keine Änderung erforderlich (thread-safe). |
| **YouTube oEmbed & OpenAI (`gpt-5.6-sol`)** (`ProviderHttpClient.kt`, `YoutubeOEmbedMetadataProvider.kt`, `OpenAiResponsesClient.kt`) | Gemeinsamer thread-safe `OkHttpClient`; jeder Call hat eigenes `Request`/`Response`-Paar; `ProviderSecretStore` (Proto DataStore) erlaubt konkurrierende Reads. | Keine Änderung erforderlich (parallel gewollt). |
| **Room Persistenz** (`BriefingDao.persistCompletedAnalysisForJob`, `ProviderUsageDao.recordAttempt`) | SQLite WAL + `@Transaction`; `@Upsert` auf `videos` ohne Delete; distinct `transcriptId`, `briefingId`, UUID-`portableId`; `recordAttempt` ist atomarer `ON CONFLICT DO UPDATE`-SQL-Upsert. | Keine Änderung erforderlich (thread-safe). |
| **RapidAPI HTTP-Aufrufe** (`RapidApiTranscriptProvider.kt`) | Standardmäßig `OFF`. Bei Opt-in (`FALLBACK`/`PREFERRED`) könnten zwei parallele Worker gleichzeitig RapidAPI treffen und Rate-Limit-HTTP-429 auslösen; zudem gilt `AGENTS.md` Regel 8 („Provider werden nie parallel aufgerufen“). | **Serialisierung über Prozess-`Mutex` (`sharedRequestMutex`):** standardmäßig geteilter `Mutex` im `companion object`, im Konstruktor injizierbar. |

**Konkrete Ergänzung in `RapidApiTranscriptProvider.kt`:**
```kotlin
internal class RapidApiTranscriptProvider(
    private val apiKey: String,
    private val profile: RapidApiProfile = RapidApiProfile.DEFAULT,
    private val client: OkHttpClient = ProviderHttpClient.shared,
    private val endpoint: HttpUrl? = null,
    private val onRequestFinished: suspend (success: Boolean, status: String) -> Unit = { _, _ -> },
    private val requestMutex: Mutex = sharedRequestMutex,
) : TranscriptProvider {
    override suspend fun fetch(
        videoId: String,
        preferredLanguages: List<String>,
    ): TranscriptFetchResult = requestMutex.withLock {
        withContext(Dispatchers.IO) {
            // bestehende Validierung, HTTP-Call und onRequestFinished unverändert
        }
    }

    private companion object {
        val sharedRequestMutex = Mutex()
        // bestehende Konstanten unverändert
    }
}
```
- **Effekt:** Primär-Transkripte (Chaquopy), oEmbed und OpenAI (`gpt-5.6-sol`) laufen vollständig parallel; RapidAPI-Requests (nur bei aktivem Opt-in) werden über zwei separate `RapidApiTranscriptProvider`-Instanzen hinweg serialisiert, ohne OpenAI-Läufe zu blockieren.

**Abnahmekriterien:**
- **AC-ATW-17:** `WorkNotificationIds.notificationId(uuid)` liefert für `UUID(0L, 0L)`, `UUID(0L, Int.MIN_VALUE.toLong())`, `UUID(Long.MIN_VALUE, 0L)` und beliebige UUIDs deterministisch Werte in `1..Int.MAX_VALUE`.
- **AC-ATW-18:** `createResumeMainActivityIntent(context)` setzt `Intent.ACTION_MAIN` sowie `FLAG_ACTIVITY_NEW_TASK`, `FLAG_ACTIVITY_SINGLE_TOP` und `FLAG_ACTIVITY_CLEAR_TOP`.
- **AC-ATW-19:** Doppelter/konkurrierender `AnalysisWorkScheduler.enqueue(jobId)`-Aufruf behält die bestehende `WorkInfo.id` bei (`ExistingWorkPolicy.KEEP`, kein Cancel/Replace); `reconcile()` re-verifiziert vor `enqueue`, ob der Job noch `ENQUEUED`/`RUNNING` ist.
- **AC-ATW-20:** Zwei parallele `RapidApiTranscriptProvider.fetch()`-Aufrufe auf **zwei getrennten Instanzen ohne explizites `requestMutex`-Argument** (Default `sharedRequestMutex`) überlappen im HTTP-Aufruf niemals (`maxConcurrentInFlight == 1`).
- **AC-ATW-21:** Wirft `setForeground(...)` im Hintergrund eine `IllegalStateException` (inkl. `ForegroundServiceStartNotAllowedException`), läuft `BriefingAnalysisWorker` weiter statt mit `BRIEFING_PIPELINE_ERROR` abzubrechen; `CancellationException` wird stets weitergeworfen.

---

## 3. Schnitt für reine Testbarkeit & Funktionslevel-TDD-Plan (`REQ-ATW-08`)

Die Implementierung (Phase 2) folgt strikt **Red → Green → Refactor** auf Funktionslevel: Für jede extrahierte Einheit und jede DAO-/Scheduler-Änderung wird **zuerst** der fehlschlagende Test geschrieben, verifiziert, und danach minimal grün implementiert.

### 3.1 Extrahierte pure Kotlin-Einheiten (JVM-testbar ohne Android-Framework)

| Neue / geänderte Datei | Verantwortlichkeit | Abhängigkeiten |
|---|---|---|
| `de.lmaa.app.PendingShareQueue.kt` *(neu)* | Verlustfreie FIFO-Queue (`IncomingShare`, `PendingShareQueueState.enqueue`, `.consume`, `.savedTexts`, `.savedSequences`, `.restore` mit eindeutigen Sequenzen) | Reine Kotlin-Stdlib |
| `de.lmaa.app.PendingDuplicateQueue.kt` *(neu)* | Verlustfreie, `rememberSaveable`-serialisierbare FIFO-Duplikat-Queue (`PendingDuplicateEntry`, `PendingDuplicateQueueState.enqueue`, `.pop`, `.encode`, `.restore`) | Reine Kotlin-Stdlib |
| `de.lmaa.app.AnalysisAutoOpenPolicy.kt` *(neu)* | Deterministische Auto-Open-/KeepInHistory-Entscheidung (`AutoOpenContext`, `AutoOpenDecision`, `AnalysisAutoOpenPolicy.decide`) | `AnalysisJob`, `AnalysisJobStatus`, `UUID` |
| `de.lmaa.app.AnalysisFocusPolicy.kt` *(neu)* | Ziel-Job-Auswahl für `FOC-001` (`jobsToPauseForFocus`) & Racing-Normal-Start-Guard (`shouldSkipRacingNormalStart`) | `AnalysisJob`, `AnalysisJobStatus`, `UUID` |
| `de.lmaa.app.WorkNotificationIds.kt` *(neu)* | Deterministische, niemals `0` ergebende Notification-IDs & Request-Codes | `UUID` |
| `de.lmaa.app.BriefingAnalysisWorker.kt` *(erweitert)* | `AnalysisWorkEnqueuer`-Seam + `AnalysisWorkScheduler` (`KEEP`, `reconcile`-Re-Check, `Companion.uniqueName`), `trySetForegroundBestEffort`, `createResumeMainActivityIntent` | `WorkManager`, `AnalysisJobRepository` |
| `de.lmaa.app.RapidApiTranscriptProvider.kt` *(erweitert)* | Default-Prozess-`Mutex` (`sharedRequestMutex`, injizierbar) zur Serialisierung paralleler RapidAPI-Aufrufe | `kotlinx.coroutines.sync.Mutex` |

### 3.2 JVM-Unit-Test-Matrix (`./gradlew testDebugUnitTest`)

| Testklasse | Testname | Ziel-Funktion | Red-Condition (vor Fix) | Exakte Assertions |
|---|---|---|---|---|
| `PendingShareQueueTest` *(neu)* | `enqueue preserves FIFO order and monotonic sequences` | `PendingShareQueueState.enqueue` | Datei/Klasse existiert nicht | `enqueue(urlA).enqueue(urlB)` -> `items == [IncomingShare(1, urlA), IncomingShare(2, urlB)]`, `head == IncomingShare(1, urlA)`, `latestEnqueuedSequence == 2L` |
| `PendingShareQueueTest` | `enqueue ignores blank strings without advancing sequence` | `PendingShareQueueState.enqueue` | Datei/Klasse existiert nicht | `enqueue("   ")` -> unveränderter State (`nextSequence == 0L`, `items.isEmpty()`) |
| `PendingShareQueueTest` | `consume removes only matching sequence and is idempotent` | `PendingShareQueueState.consume` | Datei/Klasse existiert nicht | Queue `[1:A, 2:B]` -> `consume(1)` ergibt `[2:B]`, `latestEnqueuedSequence` bleibt `2L`; erneutes `consume(1)` oder `consume(99)` ändert State nicht |
| `PendingShareQueueTest` | `restore roundtrips multiple shares and preserves nextSequence` | `PendingShareQueueState.restore` | Datei/Klasse existiert nicht | `restore(q.savedTexts(), q.savedSequences(), q.nextSequence, q.latestEnqueuedSequence) == q`; anschließendes `enqueue(urlC)` erhält `sequence == q.nextSequence + 1` |
| `PendingShareQueueTest` | `restore guarantees unique positive sequences for null, truncated, zero or duplicate arrays` | `PendingShareQueueState.restore` | Datei/Klasse existiert nicht | `restore(listOf("u1", " ", "u2", "u3"), longArrayOf(2L, 0L, 2L), 1L)` -> 3 getrimmte Einträge, alle `sequence > 0L`, `items.map { it.sequence }.distinct().size == 3`, `nextSequence >= items.maxOf { it.sequence }` |
| `PendingDuplicateQueueTest` *(neu)* | `enqueue preserves FIFO order and ignores blank URLs` | `PendingDuplicateQueueState.enqueue` | Datei/Klasse existiert nicht | `enqueue(urlA, 10L).enqueue(" ", 11L).enqueue(urlB, 12L)` -> `items == [(urlA, 10L), (urlB, 12L)]`, `head == (urlA, 10L)` |
| `PendingDuplicateQueueTest` | `pop advances FIFO head across all dialog exits and is safe when empty` | `PendingDuplicateQueueState.pop` | Datei/Klasse existiert nicht | Queue `[A, B]` -> 1. `pop()` ergibt `[B]`, 2. `pop()` ergibt `emptyList()`, 3. `pop()` bleibt `emptyList()` |
| `PendingDuplicateQueueTest` | `encode and restore roundtrip preserves queue and ignores malformed rows` | `PendingDuplicateQueueState.encode`, `.restore` | Datei/Klasse existiert nicht | `restore(q.encode()) == q`; `restore(listOf("bad", "abc\nurl", "5\n ", "7\n$urlA"))` ergibt `[PendingDuplicateEntry(urlA, 7L)]` |
| `AnalysisAutoOpenPolicyTest` *(neu)* | `empty or failed-only list returns None` | `AnalysisAutoOpenPolicy.decide` | Datei/Klasse existiert nicht | `decide(emptyList(), freeHome) == None`; `decide(listOf(failedJob), freeHome) == None` |
| `AnalysisAutoOpenPolicyTest` | `single succeeded job on free home opens briefing` | `AnalysisAutoOpenPolicy.decide` | Datei/Klasse existiert nicht | `decide(listOf(succeededA), freeHome) == OpenBriefing(jobA.jobId, 10L)` |
| `AnalysisAutoOpenPolicyTest` | `single succeeded job with failed sibling on free home still opens succeeded briefing` | `AnalysisAutoOpenPolicy.decide` | Datei/Klasse existiert nicht | `decide(listOf(succeededA, failedX), freeHome) == OpenBriefing(jobA.jobId, 10L)` |
| `AnalysisAutoOpenPolicyTest` | `single succeeded job keeps in history when detail or other screen or modal or pending shares active` | `AnalysisAutoOpenPolicy.decide` | Datei/Klasse existiert nicht | Je 1 Assertion für `hasOpenDetail = true`, `isOnHome = false`, `hasModalDialog = true`, `hasPendingShares = true` -> jeweils `KeepInHistory(listOf(jobA.jobId))` |
| `AnalysisAutoOpenPolicyTest` | `single background or null-briefing succeeded job keeps in history` | `AnalysisAutoOpenPolicy.decide` | Datei/Klasse existiert nicht | `isBackground = true` -> `KeepInHistory`; `briefingId = null` -> `KeepInHistory` |
| `AnalysisAutoOpenPolicyTest` | `multiple succeeded jobs keep all in history and ignore failed siblings` | `AnalysisAutoOpenPolicy.decide` | Datei/Klasse existiert nicht | `decide(listOf(succeededA, failedX, succeededB), freeHome) == KeepInHistory(listOf(jobA.jobId, jobB.jobId))` (enthält `failedX` NICHT!) |
| `AnalysisFocusPolicyTest` *(neu)* | `targetJobId selects only that specific non-background active job` | `AnalysisFocusPolicy.jobsToPauseForFocus` | Datei/Klasse existiert nicht | Mit `[jobA, jobB]` aktiv -> `targetJobId = jobA.jobId` liefert exakt `[jobA]`; ist `jobA.isBackground == true`, liefert `emptyList()` |
| `AnalysisFocusPolicyTest` | `focusCanonicalUrl selects only matching URL and leaves other videos untouched` | `AnalysisFocusPolicy.jobsToPauseForFocus` | Datei/Klasse existiert nicht | Mit `[jobA(url1), jobB(url2)]` aktiv -> `focusCanonicalUrl = url1` liefert exakt `[jobA]` |
| `AnalysisFocusPolicyTest` | `shouldSkipRacingNormalStart skips only same URL with blank question while focused` | `AnalysisFocusPolicy.shouldSkipRacingNormalStart` | Datei/Klasse existiert nicht | `focused=true, question="", url1 == url1` -> `true`; `url2 != url1` -> `false`; `question="Fokus"` -> `false`; `focused=false` -> `false` |
| `WorkNotificationIdsTest` *(neu)* | `notificationId is never zero or negative even for degenerate UUIDs` | `WorkNotificationIds.notificationId` | Datei/Klasse existiert nicht | Für `UUID(0L, 0L)`, `UUID(0L, Int.MIN_VALUE.toLong())`, `UUID(Long.MIN_VALUE, 0L)` und 100 zufällige UUIDs gilt `id in 1..Int.MAX_VALUE`; identische UUID liefert identische ID |
| `AnalysisWorkSchedulerTest` *(neu)* | `enqueue delegates with uniqueName and KEEP semantics` | `AnalysisWorkScheduler.enqueue` | Seam `AnalysisWorkEnqueuer` existiert nicht | Fake-Enqueuer zeichnet `enqueueUniqueKeep("lmaa-analysis-$jobId", jobId)` auf; doppelter Aufruf bleibt ohne Cancel/Replace |
| `AnalysisWorkSchedulerTest` | `reconcile rechecks status before enqueue and skips job cancelled mid-loop` | `AnalysisWorkScheduler.reconcile` | `reconcile` re-verifizierte nicht vor `enqueue` | Fake-DAO liefert `findRecoverable() = [jobA, jobB]`, `find(jobA)` liefert `CANCELLED`, `find(jobB)` liefert `ENQUEUED` -> Fake-Enqueuer erhält ausschließlich `jobB` |
| `AnalysisWorkSchedulerTest` | `cancel updates repository and cancels only target uniqueName` | `AnalysisWorkScheduler.cancel` | Regression auf `jobId`-Isolation | `cancel(repo, jobA)` setzt nur `jobA` auf `CANCELLED` und ruft `cancelUnique("lmaa-analysis-$jobA")` auf; `jobB` bleibt unberührt |
| `RapidApiTranscriptProviderTest` *(erweitert)* | `two separate default instances serialize concurrent fetches via sharedRequestMutex` | `RapidApiTranscriptProvider.fetch` (Default-Konstruktor ohne `requestMutex`) | Zwei separate `RapidApiTranscriptProvider`-Instanzen laufen parallel (`maxInFlight == 2`) | Zwei **getrennte** `RapidApiTranscriptProvider(apiKey, profile, client, endpoint)`-Instanzen (OHNE `requestMutex`-Argument!) starten parallel per `async` gegen verzögerten MockWebServer -> beide erfolgreich, `AtomicInteger`-Peak `maxInFlight == 1` |
| `IncomingYoutubeIntentTest` *(bestehend)* | alle 3 bestehenden Tests | `extractIncomingYoutubeText` | Regressions-Gate (`INT-002`) | Unverändert grün |

### 3.3 Isolierte Instrumentierungstests (`de.lmaa.app.testbed`, Android 13 S7+)

Ausführung ausschließlich über die isolierte Testvariante `instrumented` (`de.lmaa.app.testbed`), z. B. via `./gradlew connectedInstrumentedAndroidTest` (verifiziert über `check(context.packageName == "de.lmaa.app.testbed")`, niemals gegen `de.lmaa.app`!).

| Testklasse | Testname | Ziel-Komponente | Red-Condition (vor Fix) | Exakte Assertions |
|---|---|---|---|---|
| `AnalysisJobRepositoryInstrumentedTest` *(erweitert, mit monotoner Clock `{ ++now }`!)* | `parallelActiveJobs_areObservedInFifoOrder_andCompletedJobMovesToUnconsumedTerminal` | `AnalysisJobDao.observeActive`, `observeUnconsumedTerminal` | Methoden existieren nicht / `observeCurrent` hatte `LIMIT 1` | Mit monotoner Clock `var now = 1_000L; AnalysisJobRepository(dao) { ++now }`: `create(urlA)` + `create(urlB)` -> `active.first().map { it.jobId } == [jobA, jobB]`; `saveForJob(jobA, ...)` -> `active.first().map { it.jobId } == [jobB]`, `unconsumedTerminal.first().map { it.jobId } == [jobA]` |
| `AnalysisJobRepositoryInstrumentedTest` | `consumeResult_andConsumeResults_areAtomicAndIdempotent` | `AnalysisJobDao.consumeResult`, `consumeResults`, `AnalysisJobRepository` | `consumeResult` lieferte `Unit` ohne `IS NULL`; `consumeResults` existiert nicht | 1. `consumeResult(jobA)` -> `assertTrue`; 2. `consumeResult(jobA)` -> `assertFalse`; `consumeResults(emptyList()) == 0`; zwei `SUCCEEDED`-Jobs `[jobB, jobC]` -> 1. `consumeResults(listOf(jobB, jobC)) == 2`, 2. `consumeResults(listOf(jobB, jobC)) == 0`, `unconsumedTerminal.first().isEmpty()` |
| `AnalysisJobRepositoryInstrumentedTest` | `failedParallelJob_remainsVisibleWithoutAffectingActiveSibling` | `observeActive`, `observeUnconsumedTerminal`, `consumeResult` | `observeCurrent` verdeckte parallelen Job | `markFailed(jobA, "TRANSCRIPTS_DISABLED")` während `jobB` `RUNNING` -> `active == [jobB]`, `unconsumedTerminal == [jobA]`; `consumeResult(jobA) == true` -> `unconsumedTerminal == empty`, `active == [jobB]` |
| `AnalysisJobRepositoryInstrumentedTest` | `backgroundFocusedJob_completesIntoHistoryWithoutEnteringUnconsumedTerminal` | `keepInBackground`, `saveForJob`, `observeUnconsumedTerminal` | Verifikation `FOC-001` auf neuer Query | `markRunning(jobA, BRIEFING)` -> `keepInBackground(jobA)` -> `saveForJob(jobA, ...)` -> `history.find(briefingId) != null` UND `unconsumedTerminal.first().none { it.jobId == jobA }` |
| `AnalysisJobRepositoryInstrumentedTest` | `twoParallelJobsForSameVideo_commitTwoDistinctBriefings` | `BriefingDao.persistCompletedAnalysisForJob` | Regressions-Check paralleler `@Upsert`/`@Insert` | Zwei parallele `create(sameUrl)` + zwei `saveForJob` -> `history.history.first().size == 2`, zwei verschiedene `briefingId`s, beide `SUCCEEDED` |
| `IncomingYoutubeIntentRegistrationInstrumentedTest` *(erweitert)* | `mainActivityUsesSingleTaskLaunchMode` | `AndroidManifest.xml` (`MainActivity`) | `launchMode` ist `LAUNCH_MULTIPLE` (0) statt `LAUNCH_SINGLE_TASK` (2) | `packageManager.getActivityInfo(ComponentName(targetContext, MainActivity::class.java), 0).launchMode == ActivityInfo.LAUNCH_SINGLE_TASK` |
| `AnalysisWorkSchedulerInstrumentedTest` *(neu, mit unerfüllten `Constraints` + `finally`-Cleanup!)* | `enqueueUsesKeepPolicy_andDoesNotReplaceExistingWork` | `AnalysisWorkScheduler.enqueue` | `ExistingWorkPolicy.REPLACE` ersetzte bestehende Work-UUID | Scheduler mit `Constraints.Builder().setRequiresCharging(true).setRequiresDeviceIdle(true).build()`: zweimaliges `enqueue(jobA)` -> `workManager.getWorkInfosForUniqueWork(AnalysisWorkScheduler.uniqueName(jobA))` hat exakt 1 `ENQUEUED`-Eintrag mit identischer `WorkInfo.id`; Cleanup in `finally` |
| `AnalysisWorkSchedulerInstrumentedTest` | `reconcileEnqueuesMultipleJobs_andSkipsCancelledJob` | `AnalysisWorkScheduler.reconcile`, `cancel` | `reconcile` prüfte nicht erneut auf `CANCELLED` | Mit unerfüllten Test-Constraints: `jobA` + `jobB` `ENQUEUED`, `cancel(repo, jobA)` -> `reconcile(repo)` plant nur `jobB` als `ENQUEUED` ein; `jobA` bleibt `CANCELLED`; Cleanup in `finally` |
| `AnalysisWorkSchedulerInstrumentedTest` | `cancelTargetsOnlySpecificJobId` | `AnalysisWorkScheduler.cancel` | Regressions-Check pro `jobId` | Mit unerfüllten Test-Constraints: `enqueue(jobA)` + `enqueue(jobB)` -> `cancel(repo, jobA)` -> `jobA` `CANCELLED`, `jobB` weiter `ENQUEUED`; Cleanup in `finally` |
| `AnalysisWorkSchedulerInstrumentedTest` | `workNotificationUsesNonZeroId_andResumeFlags` | `workNotification`, `createResumeMainActivityIntent` | `UUID(0L, 0L)` ergab `notificationId == 0`; `Intent` ohne Flags | `context.workNotification(UUID(0L, 0L), "Test").notificationId != 0`; `createResumeMainActivityIntent(context)` hat `ACTION_MAIN` und gesetzte `FLAG_ACTIVITY_NEW_TASK`, `FLAG_ACTIVITY_SINGLE_TOP`, `FLAG_ACTIVITY_CLEAR_TOP` |

### 3.4 Manueller Zielgeräte-Smoke (Samsung Galaxy Tab S7+ / Android 13)

1. **Kern-Repro `lmaa-atw`:** Video A aus YouTube an LMAA teilen -> sofort zurück zu YouTube -> Video B teilen -> prüfen:
   - Es existiert exakt **1** LMAA-Fenster (kein zweites Fenster in Recents).
   - Beide Jobs erscheinen unter `Laufende Analysen (2)` mit eigenem Fortschritt und Abbrechen-Button.
   - Nach Abschluss beider Jobs und vollständigem Schließen/Kaltstart von LMAA sind **beide** Briefings in „Bisherige Briefings“ vorhanden und offline lesbar.
2. **Kein Detail-Wegreißen:** Während Video A fertig geöffnet im Detail gelesen wird, beendet Video B im Hintergrund -> Detail A bleibt stabil offen; nach „Zurück“ liegt Video B ganz oben in der Historie.
3. **Adaptives Layout & Accessibility:** Mit 2 aktiven Jobs + 1 fehlgeschlagenem Job (z. B. Short ohne Captions) + offenem Fokus-Dialog prüfen: Querformat (Two-Pane), Hochformat (Single-Pane), Dark Mode und 150-%-Systemschriftgröße.
4. **Regressions-Smokes:**
   - `FOC-001`: Gezielte Frage auf Video A während Video B läuft (früh & spät).
   - `INT-002`: LMAA aus Samsung-Recents neu öffnen -> kein erneuter Share-Start.
   - `STY-003`: Kaltstart-Share mit aktivem Custom-Stil -> beide parallelen Briefings nutzen Custom-Stil-Snapshot.
   - `UX-002`: Bereits analysiertes Video teilen, während ein anderes Video läuft -> Duplikat-Dialog erscheint (auch über Rotation hinweg erhalten), laufendes Video bricht nicht ab.
   - `CHAT-001`: Briefing-Chat öffnen und Frage senden, während parallel eine Analyse läuft.

---

## 4. Risiken, Trade-offs & Offene Entscheidungsfragen

### 4.1 Bewertete Risiken & Trade-offs

| Thema | Gewählter Trade-off | Risiko / Mitigation |
|---|---|---|
| **`singleTask` & Samsung Multi-Window** | Genau 1 `MainActivity`-Instanz verhindert Fenster-Duplikation und konkurrierende UI-Collectoren zuverlässig. | Nutzer kann nicht bewusst zwei getrennte LMAA-Fenster nebeneinander öffnen. Das entspricht dem expliziten Ziel von `lmaa-atw` (ein konsistentes Fenster mit paralleler Job-Liste) und reduziert Komplexität erheblich. |
| **Auto-Open bei `succeeded.size > 1`** | Wenn >= 2 Briefings gleichzeitig unkonsumiert fertig sind (z. B. App war im Hintergrund), werden beide in einem atomaren SQL-Batch still konsumiert und der Nutzer bleibt auf Home (beide stehen sofort ganz oben in der Historie). | Bewusster Verzicht auf willkürliches Öffnen eines der beiden Briefings. Im 1-Video-Normalfall (`size == 1`) bleibt das gewohnte sofortige Auto-Open (`UI-002`) unverändert erhalten. |
| **Background-`setForeground` Best-Effort (Android 13–17)** | Verhindert `ForegroundServiceStartNotAllowedException`-Abbrüche beim schnellen Wechsel zurück zu YouTube. | Falls Android im Hintergrund die Foreground-Promotion verweigert, fehlt zeitweise die Fortschritts-Notification; der Worker läuft im WorkManager-Standardkontext trotzdem zu Ende und persistiert atomar in Room. |
| **Parallele OpenAI-Last & Speicher** | 2–4 parallele `BriefingAnalysisWorker`-Läufe nutzen WorkManagers Standard-Threadpool (RAM-Verbrauch moderat; Transkripte typisch < 500 KB). | Bei sehr langen Videos (> 200k Zeichen) und vielen gleichzeitigen Shares steigen OpenAI-Rate-Limit-Risiko (`OPENAI_HTTP_429`) und parallele Map-Reduce-Requests. `OPENAI_HTTP_429` wird sauber als `FAILED`-Job-Karte pro Video gemeldet ohne andere Jobs zu zerstören. |
| **RapidAPI-Serialisierung (`Mutex`)** | Serialisiert ausschließlich RapidAPI-HTTP-Calls über alle Worker-Instanzen hinweg (`sharedRequestMutex`). | Minimal höhere Latenz (+1–2 s) beim zweiten Video **nur**, wenn RapidAPI explizit per Opt-in aktiv ist; verhindert dafür 429-Burst-Verluste im Basic-Tarif (`COST-001`) und hält die Sequenzialitäts-Invariante ein. Bei Default (`OFF`) 0 ms Overhead. |
| **Gleichzeitiges Teilen exakt derselben URL (noch kein fertiges Briefing)** | Beide Shares laufen durch und erzeugen 2 Jobs/Briefings, weil `findLatest` erst nach Abschluss greift. | Bewusst kein stilles Verwerfen, um `FOC-001` und bewusste Mehrfachläufe nicht zu blockieren. Falls gewünscht, ließe sich in einem separaten Folge-Ticket ein Hinweis „Für diese URL läuft bereits eine Analyse“ ergänzen. |

### 4.2 Offene Entscheidungsfragen

Keine offenen Blocker für Phase 2: Alle 7 Befund-Pakete der 5-köpfigen Validierungsrunde sind vollständig eingearbeitet; alle Architektur-, Schema-, Concurrency-, UI- und Zero-Flake-Testentscheidungen sind kompilierfähig spezifiziert und gegen `AGENTS.md`, `PFLICHTLEKTUERE.md`, `docs/anforderungs-vv.md` sowie den echten Codebestand in `android/` verifiziert.
