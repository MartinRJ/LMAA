# Konversations-Scratchpad (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub9-ncx-kiss-fix`)

> **PFLICHT-NOTFALLROUTINE NACH KONTEXTKOMPRIMIERUNG (`<CONTEXT_SUMMARY>`) — KEIN VOLL-RELOAD!**
> Vor **jeder** inhaltlichen Weiterarbeit nach einer Komprimierung zwingend exakt diese 4 Schritte ausführen (Orchestrator vollständig; Subagenten/Worker nutzen eigenes Kurz-Scratchpad + Briefing + Schritt 3):
> 1. **Scratchpad lesen:** Dieses Scratchpad vollständig einlesen.
> 2. **Projekt-Digest & Driftcheck statt Voll-Reload:** `PFLICHTLEKTUERE.md` ungekürzt einlesen (bei `> 46.080 Bytes` gestaffelt per `ByteOffset`) und Quellen-Drift gegen `PFLICHTLEKTUERE-QUELLEN.json` via `pflichtlektuere_quellen.py check` prüfen — niemals blind sämtliche Originaldokumente neu einlesen!
> 3. **Rückwärts-Transkript ohne Thinking-/Tool-Ballast:** `"$HOME/.gemini/config/plugins/orchestrator-meta/skills/orchestrator-meta/scripts/recover_transcript_after_compaction.py" "<Artifact Directory Path>"` ausführen (bei `> 9,2 KB` erzeugte `<Artifact Directory Path>/scratch/compaction_recovery.txt` in 1 `read_file`-Aufruf komplett lesen; alte Bilder nur bei wirklichem Bedarf neu laden).
> 4. **Realitätsabgleich & Update:** `git status` / `git diff`, aktive Worker und Timer prüfen, dieses Scratchpad bei Bedarf aktualisieren — erst danach antworten oder weiterarbeiten.

*(Zustandsbasierter, strikt historienloser und secretfreier Ist-Snapshot für den 1-Task-TDD-Subagenten `sub9-ncx-kiss-fix`.)*

## 1. Pflichtlektüre & tatsächlicher Lesestand

| Datei | Leseridentität | Kernbefund / Gültigkeitsstand |
|---|---|---|
| `android/app/src/main/java/de/lmaa/app/MainActivity.kt` | selbst vollständig gelesen | `HomePrimaryContent`, `ActiveJobCard`, `LmaaApp` geprüft; `hasActiveAnalysisForInput` und KISS-Banner zwischen Eingabefeld und Aktionsbuttons ergänzt |
| `android/app/src/main/res/values/strings.xml` | selbst vollständig gelesen | String-Ressource `analysis_already_running_for_input` ergänzt |
| `android/app/src/main/java/de/lmaa/app/BriefingAnalysisWorker.kt` | selbst vollständig gelesen | `shouldUpdateForegroundStage` + `ForegroundStageDeduplicator` für initiales `TRANSCRIPT`, `onStageChanged` und `PERSISTING` integriert |
| `android/app/src/test/java/de/lmaa/app/BriefingAnalysisWorkerTest.kt` | selbst vollständig gelesen | Unit-Tests für Stage-Deduplizierung und `CancellationException`-Verhalten ergänzt |
| `android/app/src/main/java/de/lmaa/app/YoutubeUrlParser.kt` | selbst vollständig gelesen | Kanonisierung und `videoId`-Extraktion (`watch`/`youtu.be`/`shorts`/`live`) für `hasActiveAnalysisForInput` genutzt |
| `android/app/src/main/java/de/lmaa/app/history/AnalysisJobRepository.kt` | selbst vollständig gelesen | `AnalysisJob` / `AnalysisJobStatus` (`ENQUEUED`, `RUNNING`) geprüft |

## 2. Aktueller Repo-, Deploy- & Prozess-Stand

- **Branch & Working Tree:** `main`, lokaler Commit `695f8b3f70e523b48a1135685e8380db4736f0b9` (`Show running-analysis hint for input URL and deduplicate foreground update (lmaa-ncx)`), nur `android/` committet, kein `git push`. Einzig ungetrackte Datei: dieses Scratchpad.
- **Test- & Verifikationsstand:**
  - TDD RED: `.\gradlew.bat testInstrumentedUnitTest` -> Exit 1 (Unresolved references `hasActiveAnalysisForInput`, `shouldUpdateForegroundStage`, `ForegroundStageDeduplicator`).
  - TDD GREEN: `.\gradlew.bat testInstrumentedUnitTest` -> Exit 0 (`94` Tests, `0` Fehler, `0` übersprungen).
  - Debug-Tests: `.\gradlew.bat "-Plmaa.testBuildType=debug" testDebugUnitTest` -> Exit 0 (`94` Tests, `0` Fehler, `0` übersprungen).
  - Lint: `.\gradlew.bat lintDebug` -> Exit 0 (`0` Errors, `25` Warnings).
  - Release-Build: `.\gradlew.bat assembleRelease` -> Exit 0 (inkl. `verifyReleaseSigning` und `lintVitalRelease`).
  - Tablet-Install: datenbewahrendes `adb install -r` von `app-release.apk` auf `R5GL83ZKLKZ` (`SM_X846B` / `gts12p`) -> `Success`.
  - Secret-Scan & `git diff --check`: `0` Treffer / `0` Fehler.
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine offenen Hintergrundprozesse.

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **KISS-UX (`lmaa-ncx`):** URL bleibt im Eingabefeld unverändert; keine Button-Deaktivierung, kein Karten-Highlighting; schlichtes `Surface`-Hinweisbanner (`primaryContainer`/`onPrimaryContainer`) mit `CircularProgressIndicator` nur solange ein passender aktiver Job (`ENQUEUED`/`RUNNING`) läuft.
- **Foreground-Deduplizierung (`C2-02`):** `ForegroundStageDeduplicator` verhindert doppelte aufeinanderfolgende `trySetForegroundBestEffort`-Aufrufe (insb. initiales `TRANSCRIPT` + erster `onStageChanged(TRANSCRIPT)`-Callback) und aktualisiert `lastStage` erst nach abgeschlossenem Update.
- **Datenschutz & Sicherheit:** Keine Secret-Dateien oder Keystores gelesen; kein `connectedDebugAndroidTest`, `adb uninstall` oder `pm clear` ausgeführt; Room-Schema unverändert Version 4; `..\Lambda` und `..\CovidAmpel` nicht berührt.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Abgeschlossen (`lmaa-ncx` KISS-Hinweis + `C2-02` Foreground-Deduplizierung, verifiziert, installiert und lokal committet).
- **Nächste konkrete Schritte:**
  1. Scratchpad mit `validate_scratchpad.py` prüfen (Exit 0).
  2. Abschlussbericht per `send_message` an den Parent-Orchestrator senden.
- **Temporäre Sackgassen & Verbote für den laufenden Task:** Keine (Task abgeschlossen).

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&` verwenden; stattdessen `;` mit expliziter `$LASTEXITCODE`-Prüfung.
- **ADB:** Vor ADB-Kommandos stets `& $adb start-server; Start-Sleep -Seconds 1` im selben Befehl ausführen.
- **Dateiformat:** Scratchpads strikt `UTF-8` ohne BOM und `LF`-only schreiben; Python mit `$env:PYTHONUTF8="1"` und `-B` ausführen.
