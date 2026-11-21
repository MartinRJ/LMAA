# Konversations-Scratchpad (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub3-spec-author`)

> **PFLICHT-NOTFALLROUTINE NACH KONTEXTKOMPRIMIERUNG (`<CONTEXT_SUMMARY>`) — KEIN VOLL-RELOAD!**
> Vor **jeder** inhaltlichen Weiterarbeit nach einer Komprimierung zwingend exakt diese 4 Schritte ausführen (Orchestrator vollständig; Subagenten/Worker nutzen eigenes Kurz-Scratchpad + Briefing + Schritt 3):
> 1. **Scratchpad lesen:** Dieses Scratchpad vollständig einlesen.
> 2. **Projekt-Digest & Driftcheck statt Voll-Reload:** `PFLICHTLEKTUERE.md` ungekürzt einlesen (bei `> 46.080 Bytes` gestaffelt per `ByteOffset`) und Quellen-Drift gegen `PFLICHTLEKTUERE-QUELLEN.json` via `pflichtlektuere_quellen.py check` prüfen — niemals blind sämtliche Originaldokumente neu einlesen!
> 3. **Rückwärts-Transkript ohne Thinking-/Tool-Ballast:** `"$HOME/.gemini/config/plugins/orchestrator-meta/skills/orchestrator-meta/scripts/recover_transcript_after_compaction.py" "<Artifact Directory Path>"` ausführen (bei `> 9,2 KB` erzeugte `<Artifact Directory Path>/scratch/compaction_recovery.txt` in 1 `read_file`-Aufruf komplett lesen; alte Bilder nur bei wirklichem Bedarf neu laden).
> 4. **Realitätsabgleich & Update:** `git status` / `git diff`, aktive Worker und Timer prüfen, dieses Scratchpad bei Bedarf aktualisieren — erst danach antworten oder weiterarbeiten.

*(Zustandsbasierter, strikt historienloser und secretfreier Ist-Snapshot für Spezifikations-Autor-Subagent `lmaa-atw`.)*

## 1. Pflichtlektüre & tatsächlicher Lesestand

| Datei | Leseridentität | Kernbefund / Gültigkeitsstand |
|---|---|---|
| `PFLICHTLEKTUERE.md` | selbst vollständig gelesen | Zielinvarianten, BYOK/Zero-Secret, Test-Isolation `de.lmaa.app.testbed`, Schema v4 und Release `0.3.0` geprüft |
| `docs/anforderungs-vv.md` | selbst vollständig gelesen | Anforderungen `FOC-001`, `INT-001/002`, `STY-003`, `UX-002`, `HIS-001`, `CHAT-001`, `FAL-001`, `COST-001`, `RES-001`, `TST-001` abgeglichen |
| `scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub2-atw-investigator.md` | selbst vollständig gelesen | Diagnose-Ergebnisse und widerlegte Hypothesen zu `lmaa-atw` übernommen |
| `scratchpads/_template_scratchpad.md` | selbst vollständig gelesen | 5-Sektionen-Format und Notfallblock exakt übernommen |
| Relevanter Android-Produkt- und Testcode (`AndroidManifest.xml`, `MainActivity.kt`, `BriefingAnalysisWorker.kt`, `BriefingChat.kt`, `RapidApiTranscriptProvider.kt`, `history/LmaaDatabase.kt`, `history/AnalysisJobRepository.kt`, `history/BriefingHistoryRepository.kt`, `history/BriefingStyleRepository.kt`, `history/ProviderUsageRepository.kt`, `res/values/strings.xml`, `build.gradle.kts`, bestehende JVM-/AndroidTests) | selbst vollständig gelesen | Alle 7 Review-Pakete der Phase-3-Validierung gegen echten Code und exakte Dependency-Versionen (Compose BOM `2025.08.00`, Room `2.8.4`, WorkManager `2.11.2`, `minSdk 26`, `targetSdk 36`) abgeglichen |

## 2. Aktueller Repo-, Deploy- & Prozess-Stand

- **Branch & Working Tree:** `docs/specs/lmaa-atw-parallel-share-briefings.md` auf **Revision 2** aktualisiert (alle 7 Befund-Pakete inkl. beider Blocker eingearbeitet); `0 B` Änderungen an Produkt- oder Testcode (`android/`, `backend/`) und allen übrigen Projektdokumenten.
- **Beads-Defect-Tracker (`LMAA`-Board):** Ticket `lmaa-atw` (P1-Bug, parallele Share-Briefings) — Phase-3-Spezifikation (Revision 2) vollständig und abnahmebereit.
- **Test- & Verifikationsstand:** Abschließende Format-/BOM-/CRLF-Prüfung, `validate_scratchpad.py` und `git status -s` laufen unmittelbar vor Übergabe.
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine eigenen Subagenten oder Hintergrundprozesse.

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **1-Task-Scoping:** Ausschließlich `docs/specs/lmaa-atw-parallel-share-briefings.md` und dieses Scratchpad geschrieben; kein Produkt-/Testcode geändert.
- **Zero-Secret-Leakage:** Keine API-Key-Dateien, Keystores, `.env` oder Credentials gelesen oder geloggt.
- **Fremdrepo-Grenzen:** `..\CovidAmpel` `0` Zugriffe; `..\Lambda` unberührt.
- **Revision-2-Kernentscheidungen:** Room-Schema bleibt v4; `consumeResults(jobIds)` als atomarer SQL-Batch; sequenzielle `snapshotFlow`-Consumer statt re-keyter `LaunchedEffect`s + `NonCancellable` um kritische Übergaben; vollständiges State-Hoisting in `LmaaApp`; `PendingDuplicateQueue` per `listSaver`/`rememberSaveable`; `trySetForegroundBestEffort` (`CancellationException` vor `IllegalStateException`); `AnalysisWorkEnqueuer`-Seam + unerfüllte Test-Constraints + monotone Clock in Room-Tests.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Abschlussprüfung Revision 2 (UTF-8 ohne BOM, LF-only, `validate_scratchpad.py`, `git status -s`) und Übergabe an Parent `b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0`.
- **Nächste konkrete Schritte:**
  1. UTF-8-/BOM-/CRLF-Prüfung auf Spezifikation und Scratchpad ausführen.
  2. `validate_scratchpad.py` mit Exitcode `0` verifizieren.
  3. `git status -s` prüfen und Abschlussbericht per `send_message` an Parent senden.
- **Temporäre Sackgassen & Verbote für den laufenden Task:**
  - Kein `work-testing` in `build.gradle.kts` einführen; kein `@RequiresApi(31)` für `ForegroundServiceStartNotAllowedException` nötig, da `IllegalStateException` Oberklasse ist (aber `CancellationException` muss davor abgefangen werden!).

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&`; Python-Aufrufe stets mit `$env:PYTHONUTF8="1"; python -B ...`.
- **Dateiformat:** Strikt `UTF-8` ohne BOM und `LF`-only (`\n`, `0` CRLF).
