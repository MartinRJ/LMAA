# Konversations-Scratchpad (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub7-device-verify`)

> **PFLICHT-NOTFALLROUTINE NACH KONTEXTKOMPRIMIERUNG (`<CONTEXT_SUMMARY>`) — KEIN VOLL-RELOAD!**
> Vor **jeder** inhaltlichen Weiterarbeit nach einer Komprimierung zwingend exakt diese 4 Schritte ausführen (Orchestrator vollständig; Subagenten/Worker nutzen eigenes Kurz-Scratchpad + Briefing + Schritt 3):
> 1. **Scratchpad lesen:** Dieses Scratchpad vollständig einlesen.
> 2. **Projekt-Digest & Driftcheck statt Voll-Reload:** `PFLICHTLEKTUERE.md` ungekürzt einlesen (bei `> 46.080 Bytes` gestaffelt per `ByteOffset`) und Quellen-Drift gegen `PFLICHTLEKTUERE-QUELLEN.json` via `pflichtlektuere_quellen.py check` prüfen — niemals blind sämtliche Originaldokumente neu einlesen!
> 3. **Rückwärts-Transkript ohne Thinking-/Tool-Ballast:** `"$HOME/.gemini/config/plugins/orchestrator-meta/skills/orchestrator-meta/scripts/recover_transcript_after_compaction.py" "<Artifact Directory Path>"` ausführen (bei `> 9,2 KB` erzeugte `<Artifact Directory Path>/scratch/compaction_recovery.txt` in 1 `read_file`-Aufruf komplett lesen; alte Bilder nur bei wirklichem Bedarf neu laden).
> 4. **Realitätsabgleich & Update:** `git status` / `git diff`, aktive Worker und Timer prüfen, dieses Scratchpad bei Bedarf aktualisieren — erst danach antworten oder weiterarbeiten.

*(Zustandsbasierter, strikt historienloser und secretfreier Ist-Snapshot für den Subagenten `sub7-device-verify`.)*

## 1. Pflichtlektüre & tatsächlicher Lesestand

| Datei | Leseridentität | Kernbefund / Gültigkeitsstand |
|---|---|---|
| `scratchpads/_template_scratchpad.md` | selbst vollständig gelesen | Strukturvorlage für dieses Kurz-Scratchpad (benannter Lesesatz) |
| `AGENTS.md` | Auszug gelesen | System-Rule-Kontext: Test-Isolation (`de.lmaa.app.testbed`), kein `connectedDebugAndroidTest`, Secret-Schutz |

## 2. Aktueller Repo-, Deploy- & Prozess-Stand

- **Commit & Working Tree:** `84a5215` (inkl. `ffedf3f`, Fix für `lmaa-atw`); kein Produkt-, Test- oder Dokucode durch diesen Subagenten verändert (`0 B` Code-Edits).
- **Zielgerät:** Samsung Galaxy Tab S12+ (`SM-X846B`, Android 17 / SDK 37, Serial `R5GL83ZKLKZ`).
- **Isolierte Instrumentierung (`connectedInstrumentedAndroidTest` gegen `de.lmaa.app.testbed`):** `BUILD SUCCESSFUL` (25s). XML-Report `TEST-SM-X846B - 17-_app-.xml`: 12 Suites, 31 Tests gesamt — 30 PASSED, 0 Failures, 0 Errors, 1 SKIPPED (`RapidApiLiveSmokeInstrumentedTest.configuredByok_fetchesTranscriptAndIncrementsLocalUsageExactlyOnce`, erwarteter Opt-in-Skip). Bestätigt grün: `AnalysisJobRepositoryInstrumentedTest` (7/7), `AnalysisWorkSchedulerInstrumentedTest` (4/4), `IncomingYoutubeIntentRegistrationInstrumentedTest` (2/2 inkl. `mainActivityUsesSingleTaskLaunchMode`).
- **Testbed-Cleanup:** `adb uninstall` für `de.lmaa.app.testbed` und `de.lmaa.app.testbed.test` meldete `DELETE_FAILED_INTERNAL_ERROR` (durch AGP/UTP bereits nach Testende deinstalliert); `pm list packages de.lmaa` bestätigt ausschließlich `package:de.lmaa.app`.
- **Release-Build & datenbewahrende Installation:** `assembleRelease` `BUILD SUCCESSFUL` (52s), `android/app/build/outputs/apk/release/app-release.apk` = `28.909.013` Bytes (~27,57 MiB). `adb install -r` erfolgreich (`Performing Streamed Install` -> `Success`, Exit 0).
- **Installations- & Manifest-Verifikation (read-only):** `pm list packages de.lmaa` zeigt nur `package:de.lmaa.app`; `dumpsys package de.lmaa.app` zeigt `versionCode=3 minSdk=26 targetSdk=36`, `versionName=0.3.0`, `firstInstallTime=2026-10-12 17:32:17` (Bestandsdaten erhalten), `lastUpdateTime=2026-11-22 00:51:33`. `cmd package resolve-activity -a android.intent.action.MAIN -c android.intent.category.LAUNCHER de.lmaa.app` bestätigt live auf dem Gerät `name=de.lmaa.app.MainActivity` mit `launchMode=LAUNCH_SINGLE_TASK`; `aapt2 dump xmltree` der installierten Release-APK bestätigt zusätzlich `android:launchMode(0x0101001d)=2` (`singleTask`).
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine.

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **Code-Read-Only:** Keine Änderungen an Produktcode, Testcode oder Projektdoku; einzige erzeugte Datei ist dieses Scratchpad.
- **Datenschutz auf dem Zielgerät:** Niemals `connectedDebugAndroidTest`, `adb uninstall de.lmaa.app` oder `adb shell pm clear de.lmaa.app` ausführen; nur datenbewahrendes `adb install -r` mit Release-APK.
- **Zero-Secret-Leakage:** Niemals `OpenAI API KEY.txt`, `youtube-transcripts Key.txt`, `android/signing.properties`, Keystores oder Credentials lesen oder ausgeben.
- **Fremdrepo-Grenzen:** `..\Lambda` und `..\CovidAmpel` nicht anfassen.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Geräteverifikation von Commit `84a5215` (inkl. `ffedf3f` / `lmaa-atw`) auf `SM-X846B` (`R5GL83ZKLKZ`) — alle 4 Verifikationsschritte erfolgreich abgeschlossen.
- **Nächste konkrete Schritte:**
  1. Scratchpad mit `validate_scratchpad.py` prüfen (Exit 0).
  2. Vollständigen Abschlussbericht per `send_message` an den Parent-Orchestrator (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0`) übermitteln.

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&` verwenden; Python-Aufrufe mit `$env:PYTHONUTF8="1"` und `-B`.
- **ADB-Lifecycle unter Windows/Antigravity:** `adb.exe` kann am Ende von `run_command` beendet werden; daher bei jedem ADB-/Gradle-Gerätebefehl im selben Befehl `& $adb start-server; Start-Sleep -Seconds 1` voranstellen.
- **Android 17 (`dumpsys package`):** `dumpsys package de.lmaa.app` gibt `launchMode=` nicht direkt in der Standardausgabe aus; Verifikation erfolgte zusätzlich über `aapt2 dump xmltree` auf der installierten Release-APK (`launchMode=2`) sowie `cmd package resolve-activity`.
