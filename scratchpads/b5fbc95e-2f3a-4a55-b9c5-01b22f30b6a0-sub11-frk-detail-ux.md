# Konversations-Scratchpad (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub11-frk-detail-ux`)

> **PFLICHT-NOTFALLROUTINE NACH KONTEXTKOMPRIMIERUNG (`<CONTEXT_SUMMARY>`) — KEIN VOLL-RELOAD!**
> Vor **jeder** inhaltlichen Weiterarbeit nach einer Komprimierung zwingend exakt diese 4 Schritte ausführen (Orchestrator vollständig; Subagenten/Worker nutzen eigenes Kurz-Scratchpad + Briefing + Schritt 3):
> 1. **Scratchpad lesen:** Dieses Scratchpad vollständig einlesen.
> 2. **Projekt-Digest & Driftcheck statt Voll-Reload:** `PFLICHTLEKTUERE.md` ungekürzt einlesen (bei `> 46.080 Bytes` gestaffelt per `ByteOffset`) und Quellen-Drift gegen `PFLICHTLEKTUERE-QUELLEN.json` via `pflichtlektuere_quellen.py check` prüfen — niemals blind sämtliche Originaldokumente neu einlesen!
> 3. **Rückwärts-Transkript ohne Thinking-/Tool-Ballast:** `"$HOME/.gemini/config/plugins/orchestrator-meta/skills/orchestrator-meta/scripts/recover_transcript_after_compaction.py" "<Artifact Directory Path>"` ausführen (bei `> 9,2 KB` erzeugte `<Artifact Directory Path>/scratch/compaction_recovery.txt` in 1 `read_file`-Aufruf komplett lesen; alte Bilder nur bei wirklichem Bedarf neu laden).
> 4. **Realitätsabgleich & Update:** `git status` / `git diff`, aktive Worker und Timer prüfen, dieses Scratchpad bei Bedarf aktualisieren — erst danach antworten oder weiterarbeiten.

*(Zustandsbasierter, strikt historienloser und secretfreier Ist-Snapshot für Subagent `sub11-frk-detail-ux` zu Ticket `lmaa-frk`.)*

## 1. Pflichtlektüre & tatsächlicher Lesestand

| Datei | Leseridentität | Kernbefund / Gültigkeitsstand |
|---|---|---|
| `android/app/src/main/java/de/lmaa/app/MainActivity.kt` | selbst vollständig gelesen | `BriefingDetailScreen` und `BriefingSummary` vollständig geprüft und kompakt umgebaut |
| `android/app/src/main/res/values/strings.xml` | selbst vollständig gelesen | Alle Detail-Action-Strings (`open_youtube_video`, `copy_markdown`, `share_briefing`, `regenerate_active_style`, `briefing_delete_button`) weiterverwendet |
| `android/app/build.gradle.kts` | selbst vollständig gelesen | Keine `material-icons-*`-Dependency vorhanden; stattdessen 4 lokale Vector-Drawables ohne neue Dependency |
| `AGENTS.md` | Auszug gelesen | Regel 16 (sichtbarer Link/Button zur kanonischen Video-URL), keine Room-Änderung, nur datenbewahrendes `adb install -r` |

## 2. Aktueller Repo-, Deploy- & Prozess-Stand

- **Branch & Working Tree:** `main`, lokaler Commit `7af0f8c` (`Compact briefing detail header actions for portrait vertical space (lmaa-frk)`), kein Push; ungetrackt nur dieses Scratchpad.
- **Beads-Defect-Tracker (`LMAA`-Board):** Ticket `lmaa-frk` umgesetzt, verifiziert und lokal committet; Ticket-Abschluss erfolgt durch den Parent-Orchestrator.
- **Test- & Verifikationsstand:** `testInstrumentedUnitTest` (Exit 0), `-Plmaa.testBuildType=debug testDebugUnitTest` (Exit 0), `compileInstrumentedAndroidTestKotlin` (Exit 0), `lintDebug` (Exit 0, 0 Errors, 0 neue Warnings), `assembleRelease` (Exit 0), `adb -s R5GL83ZKLKZ install -r app-release.apk` (`Success`), `git diff --check` (Exit 0), Secret-Scan (`0 hits`).
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine aktiven Hintergrundprozesse; Task abgeschlossen.

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **Zero-Secret-Leakage:** Keine Secrets, API-Keys, Keystores oder Credentials gelesen/geloggt; Secret-Scan auf Diff mit 0 Treffern.
- **Keine neuen Dependencies & kein Room-Schema-Wechsel:** 4 schlanke Material-Vector-Drawables (`ic_action_open_video.xml`, `ic_action_copy.xml`, `ic_action_share.xml`, `ic_action_delete.xml`) unter `res/drawable/` ohne `build.gradle.kts`-Änderung.
- **A11y & Regel 16:** Alle Icon-Buttons mit Material-3-48dp-Touch-Target, `contentDescription` aus `strings.xml` und `TooltipBox`/`PlainTooltip`; YouTube-Button prominent als `FilledIconButton` mit Video-Play-Icon; „Mit aktivem Stil neu erstellen“ behält volle Textbeschriftung; „Briefing löschen“ rechtsbündig in der `Stil:`-Zeile in Error-Farbe mit bestehendem Bestätigungsdialog.
- **Datenbewahrender Deploy:** Ausschließlich `adb -s R5GL83ZKLKZ install -r app-release.apk`, kein `connectedDebugAndroidTest`, kein `uninstall`, kein `pm clear`.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** `lmaa-frk` (Porträtmodus Briefing-Detail: vertikalen Platz im Detail-Header deutlich vergrößern) — vollständig erledigt.
- **Nächste konkrete Schritte:**
  1. Abschlussbericht via `send_message` an Parent `b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0` übermitteln.
- **Temporäre Sackgassen & Verbote für den laufenden Task *(nach Task-Abschluss sofort wieder löschen!)*:**
  - Keine offenen Sackgassen.

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&`, stets `;` mit `$LASTEXITCODE`-Prüfung; Python-Aufrufe mit `$env:PYTHONUTF8="1"` und `-B`.
- **ADB-Daemon:** Immer `& $adb start-server; Start-Sleep -Seconds 1` im selben PowerShell-Befehl vor `adb install -r` ausführen.
- **Dateiformat:** Neue Drawables und dieses Scratchpad strikt `UTF-8` ohne BOM und `LF`-only.
