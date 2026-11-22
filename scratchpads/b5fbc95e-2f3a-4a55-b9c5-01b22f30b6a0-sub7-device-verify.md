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

- **Commit & Working Tree:** `f02f20f` (`lmaa-o3w` + `lmaa-8jz`, inkl. geänderter Chaquopy-Python-Bridge `lmaa_transcript.py`, 3-stufigem Metadaten-Fallback und Tap-to-Edit Room-Updates); kein Produkt-, Test- oder Dokucode durch diesen Subagenten verändert (`0 B` Code-Edits).
- **Zielgerät:** Samsung Galaxy Tab S12+ (`SM-X846B`, Android 17 / SDK 37, Serial `R5GL83ZKLKZ`, Status `device`).
- **Isolierte Instrumentierung (`connectedInstrumentedAndroidTest` gegen `de.lmaa.app.testbed`):** `BUILD SUCCESSFUL` (21s). XML-Report `TEST-SM-X846B - 17-_app-.xml`: 12 Suites, 33 Tests gesamt — 32 PASSED, 0 Failures, 0 Errors, 1 SKIPPED (`RapidApiLiveSmokeInstrumentedTest.configuredByok_fetchesTranscriptAndIncrementsLocalUsageExactlyOnce`, erwarteter Opt-in-Skip, 0 RapidAPI-Live-Quote verbraucht). Bestätigt grün: `BriefingHistoryRepositoryInstrumentedTest` (5/5 inkl. `updateVideoTitleAndChannel_reactivelyUpdateObserveBriefingAndHistory` und `upsertVideoPreservingMetadata_protectsManualEditsAgainstFallbackAndEmptyChannel`).
- **Testbed-Cleanup:** `adb uninstall` für `de.lmaa.app.testbed` und `de.lmaa.app.testbed.test` meldete `DELETE_FAILED_INTERNAL_ERROR` (durch AGP/UTP bereits nach Testende entfernt); `pm list packages de.lmaa` bestätigt ausschließlich `package:de.lmaa.app`.
- **Datenbewahrende Release-Installation:** Bereits gebaute signierte `android/app/build/outputs/apk/release/app-release.apk` (`28.930.213` Bytes / ~27,59 MiB) per `adb install -r` installiert (`Performing Streamed Install` -> `Success`, Exit 0). `dumpsys package de.lmaa.app` bestätigt `versionCode=3 minSdk=26 targetSdk=36`, `versionName=0.3.0`, `firstInstallTime=2026-10-12 17:32:17` unverändert (`ceDataInode=62535`, `deDataInode=62538`) und `lastUpdateTime=2026-11-22 04:44:31` aktualisiert (zuvor `2026-11-22 03:06:36`).
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine.

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **Code-Read-Only:** Keine Änderungen an Produktcode, Testcode oder Projektdoku; einzige bearbeitete Datei ist dieses Scratchpad.
- **Datenschutz auf dem Zielgerät:** Niemals `connectedDebugAndroidTest`, `adb uninstall de.lmaa.app` oder `adb shell pm clear de.lmaa.app` ausführen; nur datenbewahrendes `adb install -r` mit Release-APK.
- **Zero-Secret-Leakage:** Niemals `OpenAI API KEY.txt`, `youtube-transcripts Key.txt`, `android/signing.properties`, Keystores oder Credentials lesen oder ausgeben.
- **Fremdrepo-Grenzen:** `..\Lambda` und `..\CovidAmpel` nicht anfassen.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Geräteverifikation von Commit `f02f20f` (`lmaa-o3w` + `lmaa-8jz`) auf `SM-X846B` (`R5GL83ZKLKZ`) — alle Prüfschritte erfolgreich abgeschlossen.
- **Nächste konkrete Schritte:**
  1. Scratchpad mit `validate_scratchpad.py` prüfen (Exit 0).
  2. Kompakten Abschlussbericht per `send_message` an den Parent-Orchestrator (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0`) übermitteln.

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&` verwenden; Python-Aufrufe mit `$env:PYTHONUTF8="1"` und `-B`.
- **ADB-Lifecycle unter Windows/Antigravity:** `adb.exe` kann am Ende von `run_command` beendet werden; daher bei jedem ADB-/Gradle-Gerätebefehl im selben Befehl `& $adb start-server; Start-Sleep -Seconds 1` voranstellen.
