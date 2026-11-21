# Konversations-Scratchpad (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub6-review-fixes`)

> **PFLICHT-NOTFALLROUTINE NACH KONTEXTKOMPRIMIERUNG (`<CONTEXT_SUMMARY>`) — KEIN VOLL-RELOAD!**
> Vor **jeder** inhaltlichen Weiterarbeit nach einer Komprimierung zwingend exakt diese 4 Schritte ausführen (Orchestrator vollständig; Subagenten/Worker nutzen eigenes Kurz-Scratchpad + Briefing + Schritt 3):
> 1. **Scratchpad lesen:** Dieses Scratchpad vollständig einlesen.
> 2. **Projekt-Digest & Driftcheck statt Voll-Reload:** `PFLICHTLEKTUERE.md` ungekürzt einlesen (bei `> 46.080 Bytes` gestaffelt per `ByteOffset`) und Quellen-Drift gegen `PFLICHTLEKTUERE-QUELLEN.json` via `pflichtlektuere_quellen.py check` prüfen — niemals blind sämtliche Originaldokumente neu einlesen!
> 3. **Rückwärts-Transkript ohne Thinking-/Tool-Ballast:** `"$HOME/.gemini/config/plugins/orchestrator-meta/skills/orchestrator-meta/scripts/recover_transcript_after_compaction.py" "<Artifact Directory Path>"` ausführen (bei `> 9,2 KB` erzeugte `<Artifact Directory Path>/scratch/compaction_recovery.txt` in 1 `read_file`-Aufruf komplett lesen; alte Bilder nur bei wirklichem Bedarf neu laden).
> 4. **Realitätsabgleich & Update:** `git status` / `git diff`, aktive Worker und Timer prüfen, dieses Scratchpad bei Bedarf aktualisieren — erst danach antworten oder weiterarbeiten.

*(Zustandsbasierter, strikt historienloser und secretfreier Ist-Snapshot für Post-Review-TDD-Fix-Subagent `sub6-review-fixes` zu `lmaa-atw`.)*

## 1. Pflichtlektüre & tatsächlicher Lesestand

| Datei | Leseridentität | Kernbefund / Gültigkeitsstand |
|---|---|---|
| `scratchpads/_template_scratchpad.md` | selbst vollständig gelesen | 5-Sektionen-Vorlage + Notfallblock eingehalten |
| `android/app/src/main/java/de/lmaa/app/MainActivity.kt` | selbst vollständig gelesen | Alle UI-/State-/Auto-Open-/Focus-/Share-Queue-Fixes (`C2-01`, `C3-01`, `C1-01`, `C1-02`, `C3-02`, `C3-04`, `C3-05`) umgesetzt |
| `android/app/src/main/java/de/lmaa/app/BriefingAnalysisWorker.kt` | selbst vollständig gelesen | `runBestEffortForeground` extrahiert und getestet (`C5-01`) |
| `android/app/src/main/java/de/lmaa/app/RapidApiTranscriptProvider.kt` | selbst vollständig gelesen | `coroutineContext.ensureActive()` vor `execute()` + `NonCancellable`-Wrapper für `onRequestFinished` (`C4-01`) |
| `android/app/src/main/java/de/lmaa/app/history/AnalysisJobRepository.kt` & `LmaaDatabase.kt` | selbst vollständig gelesen | `consumeResults`-Chunking (900, `C4-02`) und `markFailed` `resultConsumedAtEpochMillis = NULL` (`C3-03`, Schema v4 unverändert) |
| Test-Dateien (`AnalysisFocusPolicyTest.kt`, `AnalysisWorkSchedulerTest.kt`, `RapidApiTranscriptProviderTest.kt`, `AnalysisWorkSchedulerInstrumentedTest.kt`, `AnalysisJobRepositoryInstrumentedTest.kt`) | selbst vollständig gelesen | Alle Test-Härtungen (`C5-02`, `C5-03`, `C5-04`) und neue TDD-Tests (`BriefingAnalysisWorkerTest.kt`, `AnalysisJobRepositoryTest.kt`) umgesetzt |

## 2. Aktueller Repo-, Deploy- & Prozess-Stand

- **Branch & Working Tree:** `main`, lokaler Commit `84a52151fcf5ad84e0bdbe967e735d0ebcf6a6b7` (`Harden parallel share queue, detail fallback and tests (lmaa-atw)`, 12 Dateien ausschließlich unter `android/`, kein `git push`). Vorbestehende ungestagte Governance-/Arbeitsdateien außerhalb `android/` blieben unberührt.
- **Beads-Defect-Tracker (`LMAA`-Board):** Ticket `lmaa-atw` — Phase-5 Post-Review-TDD-Nachbesserung abgeschlossen; Ticket-Update obliegt dem Orchestrator.
- **Test- & Verifikationsstand:**
  - TDD RED #1 (`.\gradlew.bat testInstrumentedUnitTest`): Exit `1` (`84 tests completed, 2 failed`: `RapidApiTranscriptProviderTest.cancelledCoroutineDuringExecuteStillCountsAttemptViaNonCancellable`, `AnalysisJobRepositoryTest.consumeResultsChunksLargeListsIntoBatchesOfAtMost900`).
  - TDD RED #2 (`.\gradlew.bat testInstrumentedUnitTest` nach Anlage `BriefingAnalysisWorkerTest.kt`): Exit `1` (`Unresolved reference 'runBestEffortForeground'`).
  - TDD GREEN (`.\gradlew.bat testInstrumentedUnitTest`): Exit `0` (`87 tests, 0 failures, 0 errors, 0 skipped`).
  - `.\gradlew.bat "-Plmaa.testBuildType=debug" testDebugUnitTest`: Exit `0` (`87 tests, 0 failures, 0 errors, 0 skipped`).
  - `.\gradlew.bat lintDebug`: Exit `0` (`0 Errors`, `25 Warnings`).
  - `.\gradlew.bat assembleDebug`: Exit `0`.
  - `.\gradlew.bat compileInstrumentedAndroidTestKotlin assembleInstrumentedAndroidTest`: Exit `0`.
  - `py -3.10 -B android\scripts\check-migration.py`: Exit `0` (Room Schema v4, `4.json` unverändert).
  - Secret-Scan (`git diff android/` + neue Dateien): `0` Treffer; `git diff --cached --check`: Exit `0`.
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine (Subagent `sub6-review-fixes` abgeschlossen).

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **Zero-Secret-Leakage:** Keine Secrets, Keys oder Credentials gelesen, geloggt oder committet.
- **Room-Schema-Invariante:** Version exakt `4`, `0` Migrationen, `0` Änderungen an `4.json`.
- **Test-Isolation:** `connectedDebugAndroidTest` nicht gegen `de.lmaa.app` ausgeführt; AndroidTest nur gegen `instrumented` (`de.lmaa.app.testbed`) kompiliert/gebaut.
- **1-Task-Scoping & lokaler Commit (kein Push):** Nur `android/` gestaged und committet; `AGENTS.md`, `PFLICHTLEKTUERE*`, `Scratchpads.md`, `.gitignore`, `..\Lambda` und `..\CovidAmpel` nicht verändert.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Post-Review-TDD-Fixes gegen Commit `ffedf3f` (`C2-01`, `C3-01`, `C5-01`, `C1-01`, `C1-02`, `C3-02`, `C3-03`, `C3-04`, `C3-05`, `C4-01`, `C4-02`, `C5-02`, `C5-03`, `C5-04`) — **erledigt**.
- **Nächste konkrete Schritte:**
  1. Scratchpad mit `validate_scratchpad.py` prüfen (Exit `0`).
  2. Vollständigen Abschlussbericht mit Commit-Hash `84a5215`, RED-/GREEN-Belegen, Testzahlen und Exitcodes per `send_message` an den Orchestrator senden.

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&`; Semikolon `;` nutzen, `$env:PYTHONUTF8="1"` und `-B` bei Python-Aufrufen setzen.
- **Dateiformat:** Scratchpad UTF-8 ohne BOM und LF-only (`\n`).
- **`onDurableHandoff` vs. `onJobCreated` in `MainActivity.kt`:** `onDurableHandoff` wird für Share-/Regeneration-Consumption auch auf Fehlerpfaden aufgerufen; `focusText = ""` nutzt daher `onJobCreated` direkt nach erfolgreichem `analysisJobRepository.create(...)`, sodass getippte Fragen bei fehlendem Key/DB-Fehler erhalten bleiben.
