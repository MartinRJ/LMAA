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

- **Commit & Working Tree:** `676e990` (`lmaa-fwx`: „In YouTube öffnen“-Icon + platzneutrale asynchrone Titel-/Kanal-Vorschau im Home-Eingabefeld; keine Room-/Python-Änderung); kein Produkt-, Test- oder Dokucode durch diesen Subagenten verändert (`0 B` Code-Edits).
- **Zielgerät:** Samsung Galaxy Tab S12+ (`SM-X846B`, Android 17 / SDK 37, Serial `R5GL83ZKLKZ`, Status `device`).
- **Datenbewahrender Release-Deploy (`de.lmaa.app`):** Bereits gebaute signierte `android/app/build/outputs/apk/release/app-release.apk` (`28.930.213` Bytes / ~27,59 MiB, Mtime `2026-11-22 05:19:18`) per `adb install -r` installiert (`Performing Streamed Install` -> `Success`, Exit 0).
- **Installations- & Bestandsdaten-Verifikation (read-only):** `pm list packages de.lmaa` zeigt ausschließlich `package:de.lmaa.app`. `dumpsys package de.lmaa.app` bestätigt `versionCode=3 minSdk=26 targetSdk=36`, `versionName=0.3.0`, `firstInstallTime=2026-10-12 17:32:17` unverändert, `ceDataInode=62535` & `deDataInode=62538` unverändert (BYOK & Room-Historie erhalten) und `lastUpdateTime=2026-11-22 05:21:42` aktualisiert (zuvor `2026-11-22 04:44:31`).
- **Test- & Quotenstatus:** Letzter isolierter Gerätetestlauf (`de.lmaa.app.testbed`, Commit `f02f20f`, 12 Suites / 32 PASSED / 1 Opt-in-SKIPPED) unverändert gültig (keine Room-/Python-Änderung in `676e990`); 0 `connectedDebugAndroidTest`, 0 RapidAPI-Aufrufe.
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine.

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **Code-Read-Only:** Keine Änderungen an Produktcode, Testcode oder Projektdoku; einzige bearbeitete Datei ist dieses Scratchpad.
- **Datenschutz auf dem Zielgerät:** Niemals `connectedDebugAndroidTest`, `adb uninstall de.lmaa.app` oder `adb shell pm clear de.lmaa.app` ausführen; nur datenbewahrendes `adb install -r` mit Release-APK.
- **Zero-Secret-Leakage:** Niemals `OpenAI API KEY.txt`, `youtube-transcripts Key.txt`, `android/signing.properties`, Keystores oder Credentials lesen oder ausgeben.
- **Fremdrepo-Grenzen:** `..\Lambda` und `..\CovidAmpel` nicht anfassen.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Datenbewahrendes Release-Deploy von Commit `676e990` (`lmaa-fwx`) auf `SM-X846B` (`R5GL83ZKLKZ`) — abgeschlossen.
- **Nächste konkrete Schritte:**
  1. Scratchpad mit `validate_scratchpad.py` prüfen (Exit 0).
  2. Kompakten Abschlussbericht per `send_message` an den Parent-Orchestrator (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0`) übermitteln.

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&` verwenden; `Select-Object`-Tabellenformatierung nicht mit nachfolgendem `Select-String` in derselben Pipeline mischen (`ForEach-Object { $_.Line }` nutzen). Python-Aufrufe mit `$env:PYTHONUTF8="1"` und `-B`.
- **ADB-Lifecycle unter Windows/Antigravity:** `adb.exe` kann am Ende von `run_command` beendet werden; daher bei jedem ADB-/Gradle-Gerätebefehl im selben Befehl `& $adb start-server; Start-Sleep -Seconds 1` voranstellen.
