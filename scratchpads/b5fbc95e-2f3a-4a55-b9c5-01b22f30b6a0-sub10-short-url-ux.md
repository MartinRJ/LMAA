# Konversations-Scratchpad (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub10-short-url-ux`)

> **PFLICHT-NOTFALLROUTINE NACH KONTEXTKOMPRIMIERUNG (`<CONTEXT_SUMMARY>`) — KEIN VOLL-RELOAD!**
> Vor **jeder** inhaltlichen Weiterarbeit nach einer Komprimierung zwingend exakt diese 4 Schritte ausführen (Orchestrator vollständig; Subagenten/Worker nutzen eigenes Kurz-Scratchpad + Briefing + Schritt 3):
> 1. **Scratchpad lesen:** Dieses Scratchpad vollständig einlesen.
> 2. **Projekt-Digest & Driftcheck statt Voll-Reload:** `PFLICHTLEKTUERE.md` ungekürzt einlesen (bei `> 46.080 Bytes` gestaffelt per `ByteOffset`) und Quellen-Drift gegen `PFLICHTLEKTUERE-QUELLEN.json` via `pflichtlektuere_quellen.py check` prüfen — niemals blind sämtliche Originaldokumente neu einlesen!
> 3. **Rückwärts-Transkript ohne Thinking-/Tool-Ballast:** `"$HOME/.gemini/config/plugins/orchestrator-meta/skills/orchestrator-meta/scripts/recover_transcript_after_compaction.py" "<Artifact Directory Path>"` ausführen (bei `> 9,2 KB` erzeugte `<Artifact Directory Path>/scratch/compaction_recovery.txt` in 1 `read_file`-Aufruf komplett lesen; alte Bilder nur bei wirklichem Bedarf neu laden).
> 4. **Realitätsabgleich & Update:** `git status` / `git diff`, aktive Worker und Timer prüfen, dieses Scratchpad bei Bedarf aktualisieren — erst danach antworten oder weiterarbeiten.

*(Zustandsbasierter, strikt historienloser und secretfreier Ist-Snapshot für 1-Task-TDD-Subagent `sub10` zu LMAA-Ticket `lmaa-m2f`.)*

## 1. Pflichtlektüre & tatsächlicher Lesestand

| Datei | Leseridentität | Kernbefund / Gültigkeitsstand |
|---|---|---|
| `android/app/src/main/java/de/lmaa/app/MainActivity.kt` | selbst vollständig gelesen | `HistoryContent`, `HistoryItem` und `BriefingSummary` nutzen `appendShortVideoQuery`; `?v=<videoId>` liegt inline in der `Modell:`/`Transkript:`-Zeile ohne Zusatzzeile |
| `android/app/src/main/java/de/lmaa/app/history/LmaaDatabase.kt` | selbst vollständig gelesen | `v.videoId` aus bestehendem `JOIN videos v` projiziert (keine Room-Schemaänderung) |
| `android/app/src/main/java/de/lmaa/app/history/BriefingHistoryRepository.kt` | selbst vollständig gelesen | `BriefingHistoryItem` und `StoredBriefing` enthalten `videoId` |
| `android/app/src/test/java/de/lmaa/app/ShortVideoQueryTest.kt` | selbst vollständig gelesen | 7 JVM-Unit-Tests für `formatShortVideoQuery`, `appendShortVideoQuery` und `matchesHistoryQuery` |
| `scratchpads/_template_scratchpad.md` | selbst vollständig gelesen | 5-Sektionen-Struktur und Notfallblock exakt übernommen |

## 2. Aktueller Repo-, Deploy- & Prozess-Stand

- **Branch & Working Tree:** `main`, lokaler Commit `7bd072e8eb154923c4b98dd9d5220710fc595fae` (`Inline ?v=<videoId> into briefing detail metadata line (lmaa-m2f)` auf Basis `d421d91`), kein Push; Working Tree für `android/` sauber (nur uncommittete Scratchpads untracked).
- **Beads-Defect-Tracker (`LMAA`-Board):** Ticket `lmaa-m2f` inkl. Tablet-Feedback-Nachbesserung abgeschlossen.
- **Test- & Verifikationsstand:**
  - RED belegt: `.\gradlew.bat testInstrumentedUnitTest` -> Exit 1 (`Unresolved reference 'appendShortVideoQuery'`).
  - GREEN & Verifikation bestanden: `testInstrumentedUnitTest` (101 Tests, 0 Fehler), `"-Plmaa.testBuildType=debug" testDebugUnitTest` (101 Tests, 0 Fehler), `lintDebug` (Exit 0, 0 Errors/Fatals), `assembleRelease` (Exit 0).
  - Tablet-Deploy: Datenbewahrendes `adb -s R5GL83ZKLKZ install -r android\app\build\outputs\apk\release\app-release.apk` -> `Success`.
  - Hygiene: `git diff --check` Exit 0, Secret-Scan auf gestagedem Diff 0 Treffer.
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine aktiven Hintergrundprozesse oder Timer.

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **Zero-Secret-Leakage:** Keine Secrets, Keys, Keystores oder Credentials gelesen, geloggt oder ins Scratchpad geschrieben.
- **KISS & Keine Schema-Änderung:** `appendShortVideoQuery(metadata, videoId)` teilt die Formatierung zwischen `HistoryItem` und `BriefingSummary` (`Modell: ... · Transkript: ... · ?v=<videoId>`); Room-Version `4` und `schemas/` unverändert.
- **Datenbewahrende Tablet-Installation:** Ausschließlich `adb install -r` mit `app-release.apk` auf `R5GL83ZKLKZ`.
- **Fremdrepo-Grenzen:** `..\Lambda` und `..\CovidAmpel` nicht verändert.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Abschluss der Nachbesserung zu Ticket `lmaa-m2f` (inline `?v=<videoId>` in der `Modell:`/`Transkript:`-Zeile im Briefing-Detail-Header).
- **Nächste konkrete Schritte:**
  1. Scratchpad per `validate_scratchpad.py` prüfen (Exit 0).
  2. Ergebnisbericht per `send_message` an Parent `b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0` senden.
- **Temporäre Sackgassen & Verbote für den laufenden Task *(nach Task-Abschluss sofort wieder löschen!)*:**
  - Keine offenen Sackgassen.

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&`; bei ADB immer `& $adb start-server; Start-Sleep -Seconds 1` im selben Befehl ausführen.
- **Kotlin-Testnamen unter Windows:** Keine `?`-Zeichen in Backtick-Testnamen verwenden (sonst Kotlin-Compilerwarnung auf Windows).
- **Dateiformat:** Neue/geänderte Scratchpads strikt `UTF-8` ohne BOM und `LF`-only (`\n`).
