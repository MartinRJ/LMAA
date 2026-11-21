# Konversations-Scratchpad (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub2-atw-investigator`)

> **PFLICHT-NOTFALLROUTINE NACH KONTEXTKOMPRIMIERUNG (`<CONTEXT_SUMMARY>`) — KEIN VOLL-RELOAD!**
> Vor **jeder** inhaltlichen Weiterarbeit nach einer Komprimierung zwingend exakt diese 4 Schritte ausführen (Orchestrator vollständig; Subagenten/Worker nutzen eigenes Kurz-Scratchpad + Briefing + Schritt 3):
> 1. **Scratchpad lesen:** Dieses Scratchpad vollständig einlesen.
> 2. **Projekt-Digest & Driftcheck statt Voll-Reload:** `PFLICHTLEKTUERE.md` ungekürzt einlesen (bei `> 46.080 Bytes` gestaffelt per `ByteOffset`) und Quellen-Drift gegen `PFLICHTLEKTUERE-QUELLEN.json` via `pflichtlektuere_quellen.py check` prüfen — niemals blind sämtliche Originaldokumente neu einlesen!
> 3. **Rückwärts-Transkript ohne Thinking-/Tool-Ballast:** `"$HOME/.gemini/config/plugins/orchestrator-meta/skills/orchestrator-meta/scripts/recover_transcript_after_compaction.py" "<Artifact Directory Path>"` ausführen (bei `> 9,2 KB` erzeugte `<Artifact Directory Path>/scratch/compaction_recovery.txt` in 1 `read_file`-Aufruf komplett lesen; alte Bilder nur bei wirklichem Bedarf neu laden).
> 4. **Realitätsabgleich & Update:** `git status` / `git diff`, aktive Worker und Timer prüfen, dieses Scratchpad bei Bedarf aktualisieren — erst danach antworten oder weiterarbeiten.

*(Zustandsbasierter, strikt historienloser und secretfreier Ist-Snapshot für Diagnose-Subagent `lmaa-atw`.)*

## 1. Pflichtlektüre & tatsächlicher Lesestand

| Datei | Leseridentität | Kernbefund / Gültigkeitsstand |
|---|---|---|
| `scratchpads/_template_scratchpad.md` | selbst vollständig gelesen | 5-Sektionen-Struktur und Notfallblock übernommen |
| `android/app/src/main/AndroidManifest.xml` | selbst vollständig gelesen | `MainActivity` ohne `launchMode` (Default `standard`); nur 1 Prozess |
| `android/app/src/main/java/de/lmaa/app/MainActivity.kt` | selbst vollständig gelesen | `startAnalysis` Z. 358-360 cancelt laufenden `currentJob`; `observeCurrent()` global geteilt |
| `android/app/src/main/java/de/lmaa/app/BriefingAnalysisWorker.kt` | selbst vollständig gelesen | Unique work pro `jobId`, aber `ExistingWorkPolicy.REPLACE` TOCTOU & Notification-`PendingIntent` ohne Flags |
| `android/app/src/main/java/de/lmaa/app/history/LmaaDatabase.kt` | selbst vollständig gelesen | `observeCurrent()` hat `LIMIT 1`; `briefings`-FKs sind `RESTRICT`; `@Upsert` auf `videos` (kein Delete/Cascade) |
| `android/app/src/main/java/de/lmaa/app/history/AnalysisJobRepository.kt` | selbst vollständig gelesen | `consumeResult` verwirft Update-Count; kein Multi-Job-Flow |
| `android/app/src/main/java/de/lmaa/app/history/BriefingHistoryRepository.kt` | selbst vollständig gelesen | Jedes Detail-Briefing stammt direkt aus Room (`briefings`); kein automatisches Löschen |
| `android/app/src/main/java/de/lmaa/app/BriefingPipeline.kt`, `BriefingService.kt`, `LocalTranscriptProvider.kt`, `OpenAiResponsesClient.kt`, `BriefingChat.kt`, `history/HistoryArchive.kt`, `secrets/ProviderSecretStore.kt`, `python/lmaa_transcript.py` | selbst vollständig gelesen | Keine parallele Schreib-/Lösch-Korruption in Room/Python/HTTP nachweisbar |
| `android/app/src/androidTest/java/de/lmaa/app/IncomingYoutubeIntentRegistrationInstrumentedTest.kt`, `history/AnalysisJobRepositoryInstrumentedTest.kt`, `history/BriefingHistoryRepositoryInstrumentedTest.kt` | selbst vollständig gelesen | Bestehende Tests sind mit `singleTask` und Multi-Job-Fix kompatibel |

## 2. Aktueller Repo-, Deploy- & Prozess-Stand

- **Branch & Working Tree:** `HEAD` auf `495934b`; kein Produkt- oder Testcode verändert (strikt Read-Only-Diagnose, nur dieses Kurz-Scratchpad angelegt).
- **Beads-Defect-Tracker (`LMAA`-Board):** Bug `lmaa-atw` (P1, Parallele Share-Briefings -> 2 Fenster, nur 1 Eintrag in History) vollständig analysiert.
- **Test- & Verifikationsstand:** Reine Code-Inspektion (Read-Only); Scratchpad-Validierung via `validate_scratchpad.py` steht an.
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine eigenen Subagenten oder Hintergrundprozesse.

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **Code-Read-Only & 1-Task-Scoping:** Ausschließlich Diagnose für `lmaa-atw`; keinerlei Produkt-, Test- oder Doku-Edits.
- **Zero-Secret-Leakage:** Keine API-Keys, Keystores, `.env` oder Credentials gelesen oder geloggt.
- **Fremdrepo-Grenzen:** `..\Lambda` und `..\CovidAmpel` nicht berührt.
- **Room-Schema-Befund:** Kein Schema-Change und keine Room-Migration für den Fix erforderlich (`analysis_jobs` in Schema v4 enthält bereits alle benötigten Spalten).

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Abschluss der Root-Cause-Analyse für Bug `lmaa-atw` inkl. Fix-Vorschlag und TDD-Testplan.
- **Nächste konkrete Schritte:**
  1. Dieses Scratchpad mit `validate_scratchpad.py` prüfen (Exitcode `0`, UTF-8 ohne BOM, LF-only).
  2. Finales `git status -s` als Read-Only-Nachweis ausführen.
  3. Vollständigen Diagnosebericht per `send_message` an Parent `b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0` übermitteln.
- **Temporäre Sackgassen & Verbote für den laufenden Task:**
  - Widerlegte Hypothesen (nicht weiterverfolgen): Room `ON DELETE CASCADE` (Briefing-FKs sind `RESTRICT`), `OnConflictStrategy.REPLACE` auf `videos` (`@Upsert` macht INSERT/UPDATE ohne Delete), Multi-Process-DB-Konflikt (nur 1 Prozess im Manifest), In-Memory-Briefing-Anzeige (jedes `BriefingDetailScreen`-Briefing kommt zwingend aus `briefings`).

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&` verwenden; bei Python-Aufrufen stets `$env:PYTHONUTF8="1"; python -B ...`.
- **Dateiformat:** Strikt `UTF-8` ohne BOM und `LF`-only (`\n`).
