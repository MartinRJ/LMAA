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

- **Commit & Working Tree:** Repo-HEAD `be11fb0` (APK-Code-Stand `676e990`); kein Produkt-, Test- oder Dokucode durch diesen Subagenten verändert (`0 B` Code-Edits).
- **Aktuelles Zielgerät (Tab S7+ 5G):** Samsung Galaxy Tab S7+ 5G (`SM-T976B`, Android 13 / SDK 33, One UI `50101` / 5.1.1, Serial `R52R506XHVT`, Status `device`).
- **Datenbewahrender Release-Deploy auf Tab S7+ 5G (`de.lmaa.app`):** Signierte `android/app/build/outputs/apk/release/app-release.apk` (`28.930.213` Bytes / ~27,59 MiB, Mtime `2026-11-22 05:19:18`) per `adb -s R52R506XHVT install -r` installiert (`Performing Streamed Install` -> `Success`, Exit 0).
- **Vorher-/Nachher-Verifikation auf Tab S7+ 5G (read-only):** `pm list packages de.lmaa` zeigt ausschließlich `package:de.lmaa.app`. `dumpsys package de.lmaa.app`: `versionCode=3 minSdk=26 targetSdk=36`, `versionName=0.3.0`, `dataDir=/data/user/0/de.lmaa.app`, `firstInstallTime=2026-08-30 08:29:48` unverändert, `ceDataInode=2778103` unverändert (Bestandsdaten inkl. BYOK & Room-Historie erhalten), `lastUpdateTime` aktualisiert von `2026-11-08 19:26:34` -> `2026-11-22 07:56:32`. `cmd package resolve-activity` bestätigt `name=de.lmaa.app.MainActivity`, `launchMode=2` (`LAUNCH_SINGLE_TASK` / `singleTask`).
- **Zweitgerät (Tab S12+ `R5GL83ZKLKZ`):** Zuvor auf denselben APK-Stand (`676e990`, `lastUpdateTime=2026-11-22 05:21:42`) datenbewahrend aktualisiert.
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine.

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **Code-Read-Only:** Keine Änderungen an Produktcode, Testcode oder Projektdoku; einzige bearbeitete Datei ist dieses Scratchpad.
- **Datenschutz auf dem Zielgerät:** Niemals `connectedDebugAndroidTest`, `adb uninstall de.lmaa.app` oder `adb shell pm clear de.lmaa.app` ausführen; nur datenbewahrendes `adb install -r` mit Release-APK.
- **Zero-Secret-Leakage:** Niemals `OpenAI API KEY.txt`, `youtube-transcripts Key.txt`, `android/signing.properties`, Keystores oder Credentials lesen oder ausgeben.
- **Fremdrepo-Grenzen:** `..\Lambda` und `..\CovidAmpel` nicht anfassen.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Datenbewahrendes Release-Deploy (`app-release.apk`, Code-Stand `676e990` / Repo-HEAD `be11fb0`) auf Samsung Galaxy Tab S7+ 5G (`R52R506XHVT`) — abgeschlossen.
- **Nächste konkrete Schritte:**
  1. Scratchpad mit `validate_scratchpad.py` prüfen (Exit 0).
  2. Kompakten Abschlussbericht per `send_message` an den Parent-Orchestrator (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0`) übermitteln.

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&` verwenden; `Select-Object`-Tabellenformatierung nicht mit nachfolgendem `Select-String` in derselben Pipeline mischen (`ForEach-Object { $_.Line }` nutzen). Python-Aufrufe mit `$env:PYTHONUTF8="1"` und `-B`.
- **ADB-Lifecycle unter Windows/Antigravity:** `adb.exe` kann am Ende von `run_command` beendet werden; daher bei jedem ADB-/Gradle-Gerätebefehl im selben Befehl `& $adb start-server; Start-Sleep -Seconds 1` voranstellen.
- **Android 13 vs. Android 17 (`cmd package resolve-activity`):** Android 13 gibt `launchMode=2` numerisch aus (`2` == `LAUNCH_SINGLE_TASK` / `singleTask`), Android 17 symbolisch als `launchMode=LAUNCH_SINGLE_TASK`; `dumpsys package` auf Android 13 zeigt `ceDataInode=...` (ohne separates `deDataInode`-Feld).
