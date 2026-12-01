# Konversations-Scratchpad (`<KONVERSATIONS-ID>`)

> **PFLICHT-NOTFALLROUTINE NACH KONTEXTKOMPRIMIERUNG (`<CONTEXT_SUMMARY>`) — KEIN VOLL-RELOAD!**
> Vor **jeder** inhaltlichen Weiterarbeit nach einer Komprimierung zwingend exakt diese 4 Schritte ausführen (Orchestrator vollständig; Subagenten/Worker nutzen eigenes Kurz-Scratchpad + Briefing + Schritt 3):
> 1. **Scratchpad lesen:** Dieses Scratchpad vollständig einlesen.
> 2. **Projekt-Digest & Driftcheck statt Voll-Reload:** `PFLICHTLEKTUERE.md` ungekürzt einlesen (bei `> 46.080 Bytes` gestaffelt per `ByteOffset`) und Quellen-Drift gegen `PFLICHTLEKTUERE-QUELLEN.json` via `pflichtlektuere_quellen.py check` prüfen — niemals blind sämtliche Originaldokumente neu einlesen!
> 3. **Rückwärts-Transkript ohne Thinking-/Tool-Ballast:** `"$HOME/.gemini/config/plugins/orchestrator-meta/skills/orchestrator-meta/scripts/recover_transcript_after_compaction.py" "<Artifact Directory Path>"` ausführen (bei `> 9,2 KB` erzeugte `<Artifact Directory Path>/scratch/compaction_recovery.txt` in 1 `read_file`-Aufruf komplett lesen; alte Bilder nur bei wirklichem Bedarf neu laden).
> 4. **Realitätsabgleich & Update:** `git status` / `git diff`, aktive Worker und Timer prüfen, dieses Scratchpad bei Bedarf aktualisieren — erst danach antworten oder weiterarbeiten.

*(Zustandsbasierter, strikt historienloser und secretfreier Ist-Snapshot für LMAA. Pflege-Takt: spätestens alle 2–3 Runden sowie zwingend vor jeder Übergabe, Unterbrechung, Komprimierung und jedem Abschluss.)*

## 1. Pflichtlektüre & tatsächlicher Lesestand

| Datei | Leseridentität | Kernbefund / Gültigkeitsstand |
|---|---|---|
| `PFLICHTLEKTUERE.md` | selbst vollständig gelesen | Aktiver Projekt-Digest geladen; Quellen-Manifest via `pflichtlektuere_quellen.py check` geprüft |
| `AGENTS.md` | Auszug gelesen | Relevante Architektur- und Arbeitsregeln für aktiven Task eingesehen |
| `docs/anforderungs-vv.md` | nur durch Subagent berichtet | Relevante V&V-Einträge durch Prüf-Worker verifiziert |

## 2. Aktueller Repo-, Deploy- & Prozess-Stand

- **Branch & Working Tree:** `<Branch-Name>`, sauber / offene Pfade benennen.
- **Beads-Defect-Tracker (`LMAA`-Board):** `http://127.0.0.1:3008` (Projekt-ID `a17475a5-a1c5-4db5-9276-ecee610204cf`, Präfix `lmaa`, Workspace `E:\Eigene Dateien\Eigene Projekte\LMAA\defect_tracker_setup\staged_workspace`); aktiver Ticketstand benennen.
- **Test- & Verifikationsstand:** Letzter verifizierter Prüflauf (JVM-Tests / isolierte `de.lmaa.app.testbed`-Instrumentierung / Lint / Build) und Ergebnis.
- **Aktive Hintergrundprozesse / Worker / Timer:** Derzeit laufende Worker und zwingender `105s`-KV-Cache-Keepalive-/Watchdog-Timer (`schedule` mit `DurationSeconds: 105`, `TimerCondition: "any"` bzw. `"never"`, da KV-Cache-TTL ca. `3–5 Min.`).

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **Zero-Secret-Leakage:** Keine Secrets, API-Keys, Keystore-Daten, privaten Nutztexte oder rohen Loginhalte in dieses Scratchpad eintragen; niemals `OpenAI API KEY.txt`, `youtube-transcripts Key.txt`, Keystores oder `.env` lesen/loggen.
- **Reiner Orchestrator-Modus (`0 B` eigene Produkt-/Testcode-Edits):** Änderungen erfolgen ausschließlich über klar geschnittene 1-Task-Worker ohne Datei-Overlap.
- **Zwingender `105s`-Timer bei Subagenten-Nutzung (KV-Cache-TTL ca. 3–5 Min.) & Modellkonstanz:** Bei **jedem** Einsatz von Subagenten / Workern zwingend sofort einen `105s`-Timer (`schedule`, `DurationSeconds: 105`) setzen und bei länger laufenden Workern bis Abschluss erneuern; unnötige Modellwechsel in derselben Konversation vermeiden (KV-Cache-Miss).
- **Quellen-Vorrang & Test-Isolation:** Bei Widersprüchen zwischen `PFLICHTLEKTUERE.md` und einer Originalquelle gilt immer das Originaldokument. `connectedDebugAndroidTest` niemals gegen die tägliche Installation `de.lmaa.app` ausführen (immer isolierte Testvariante `de.lmaa.app.testbed` oder datenbewahrendes `adb install -r` + gezielte Instrumentation).
- **Fremdrepo-Grenzen:** `..\BeadsTracker` und `..\Lambda` strikt nur-lesend; `..\CovidAmpel` absolutes Tabu (`0` Zugriffe).

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Präzise 1-Satz-Zielbeschreibung der laufenden Einheit (inkl. Beads-Ticket-ID).
- **Nächste konkrete Schritte:**
  1. Nächsten Prüfschritt oder Worker-Auftrag ausführen.
  2. Ergebnis abnehmen, Beads-Ticket und Ist-Stand hier aktualisieren.
- **Temporäre Sackgassen & Verbote für den laufenden Task *(nach Task-Abschluss sofort wieder löschen!)*:**
  - Keine verworfenen Ansätze erneut probieren; konkrete Ausschlüsse für den aktuellen Task hier festhalten.

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&` verwenden (immer `;` oder getrennte Befehle). Vor Python-Aufrufen stets `$env:PYTHONUTF8="1"` und `-B` setzen (`0` `__pycache__`).
- **Dateiformat:** Alle geschriebenen Text-, Markdown- und JSON-Dateien strikt `UTF-8` ohne BOM und `LF`-only (`\n`, `0` CRLF) halten.
- **Beads-CLI (`LMAA`):** Über `E:\Eigene Dateien\Eigene Projekte\BeadsTracker\scripts\tracker_cli.py <befehl> --project lmaa` aufrufen (explizites `-w "E:\Eigene Dateien\Eigene Projekte\LMAA\defect_tracker_setup\staged_workspace"` funktioniert weiterhin); **niemals** `beads-web.exe --help` oder `--version` ausführen.
- **Gradle / Chaquopy:** Chaquopy 17 ist mit Gradles Configuration Cache inkompatibel (projektweit deaktiviert).
