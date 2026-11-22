# Konversations-Scratchpad (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub15-6yc-cleanup`)

> **PFLICHT-NOTFALLROUTINE NACH KONTEXTKOMPRIMIERUNG (`<CONTEXT_SUMMARY>`) — KEIN VOLL-RELOAD!**
> Vor **jeder** inhaltlichen Weiterarbeit nach einer Komprimierung zwingend exakt diese 4 Schritte ausführen (Orchestrator vollständig; Subagenten/Worker nutzen eigenes Kurz-Scratchpad + Briefing + Schritt 3):
> 1. **Scratchpad lesen:** Dieses Scratchpad vollständig einlesen.
> 2. **Projekt-Digest & Driftcheck statt Voll-Reload:** `PFLICHTLEKTUERE.md` ungekürzt einlesen (bei `> 46.080 Bytes` gestaffelt per `ByteOffset`) und Quellen-Drift gegen `PFLICHTLEKTUERE-QUELLEN.json` via `pflichtlektuere_quellen.py check` prüfen — niemals blind sämtliche Originaldokumente neu einlesen!
> 3. **Rückwärts-Transkript ohne Thinking-/Tool-Ballast:** `"$HOME/.gemini/config/plugins/orchestrator-meta/skills/orchestrator-meta/scripts/recover_transcript_after_compaction.py" "<Artifact Directory Path>"` ausführen (bei `> 9,2 KB` erzeugte `<Artifact Directory Path>/scratch/compaction_recovery.txt` in 1 `read_file`-Aufruf komplett lesen; alte Bilder nur bei wirklichem Bedarf neu laden).
> 4. **Realitätsabgleich & Update:** `git status` / `git diff`, aktive Worker und Timer prüfen, dieses Scratchpad bei Bedarf aktualisieren — erst danach antworten oder weiterarbeiten.

*(Zustandsbasierter, strikt historienloser und secretfreier Ist-Snapshot für LMAA-Subagent `sub15-6yc-cleanup`. Pflege-Takt: spätestens alle 2–3 Runden sowie zwingend vor jeder Übergabe, Unterbrechung, Komprimierung und jedem Abschluss.)*

## 1. Pflichtlektüre & tatsächlicher Lesestand

| Datei | Leseridentität | Kernbefund / Gültigkeitsstand |
|---|---|---|
| `PFLICHTLEKTUERE.md` | selbst vollständig gelesen | Abschnitt 4 (Beads-/Schwerpunkt-Bullet) auf Stand `c83cbfa` (`origin/main`) + `lmaa-fwx` & `lmaa-6yc` aktualisiert |
| `PFLICHTLEKTUERE-QUELLEN.json` | selbst vollständig gelesen | 4 Quellen (`AGENTS.md`, `README.md`, `docs/anforderungs-vv.md`, `docs/verlauf-und-chat.md`) unverändert; `pflichtlektuere_quellen.py check` -> `[CLEAN]` |
| `backend/README.md` | selbst vollständig gelesen | Abschnitt zu entfernten Deployment-Artefakten (`Dockerfile`, `.dockerignore`, `scripts/run_local.ps1`) und Verbleib von `server.py` wahrheitsgemäß aktualisiert |
| `android/README.md` | selbst vollständig gelesen | Release `0.3.0`, produktive ID `de.lmaa.app`, Room Schema 4 (`1→4` / `3→4`, `chat_messages`), `lmaa-history` v1 nachgezogen |
| `.github/workflows/ci.yml` | selbst vollständig gelesen | `reference-backend`-Job führt `ruff check .`, `ruff format --check .` und `pytest tests ../android/app/src/test/python` aus |
| `README.md` | Auszug gelesen | Zeilen 1–60 (Release `0.3.0` / `lmaa-history` v1 / Chat) auf Widerspruchsfreiheit zu `android/README.md` abgeglichen |

## 2. Aktueller Repo-, Deploy- & Prozess-Stand

- **Branch & Working Tree:** Keine Commits / kein Push ausgeführt. Geändert/entfernt ausschließlich im erlaubten Scope: `D backend/Dockerfile`, `D backend/.dockerignore`, `D backend/scripts/run_local.ps1`, `M backend/README.md`, `M android/README.md`, `M PFLICHTLEKTUERE.md`, neu `scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub15-6yc-cleanup.md`. `android/app/src/` wurde zu `0 B` angefasst.
- **Beads-Defect-Tracker (`LMAA`-Board):** `http://127.0.0.1:3008` (Projekt-ID `a17475a5-a1c5-4db5-9276-ecee610204cf`, Präfix `lmaa`); Umsetzung für **`lmaa-6yc`** abgeschlossen, Ticket-Statuspflege liegt beim Orchestrator.
- **Test- & Verifikationsstand:**
  - `backend\.venv\Scripts\python.exe -B -m pytest backend\tests android\app\src\test\python -q` -> **59 passed** (100 %, Exit 0).
  - `backend\.venv\Scripts\python.exe -B -m ruff check backend` -> **All checks passed!** (Exit 0).
  - `backend\.venv\Scripts\python.exe -B -m ruff format --check backend` -> **21 files already formatted** (Exit 0).
  - `pflichtlektuere_quellen.py check --root "E:\Eigene Dateien\Eigene Projekte\LMAA"` -> **`[CLEAN]`** (`Quellen=4`, Exit 0).
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine eigenen Hintergrundprozesse oder Timer aktiv (Subagent-Abschlussbericht an Parent `b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0` steht unmittelbar an).

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **Zero-Secret-Leakage:** Keine Secrets, API-Keys, Keystore-Daten, `signing.properties` oder `.env`-Inhalte gelesen, ausgegeben oder gespeichert.
- **Dateigrenzen (`0` Overlap):** Ausschließlich `backend/`, `android/README.md`, `PFLICHTLEKTUERE.md` und eigenes Scratchpad bearbeitet; `android/app/src/` unberührt; kein `git commit` / `git push`.
- **`server.py`-Entscheidung:** `backend/src/lmaa_backend/server.py` bewusst als reiner Referenz-/Testprototyp belassen, weil `backend/tests/test_server.py` direkt `runtime_address` importiert (5 Tests) und `backend/pyproject.toml` `[project.scripts] lmaa-backend = "lmaa_backend.server:main"` deklariert; unreferenzierte Deployment-Dateien (`Dockerfile`, `.dockerignore`, `scripts/run_local.ps1`) entfernt.
- **Quellen-Vorrang & Dateiformat:** `PFLICHTLEKTUERE-QUELLEN.json` unverändert `[CLEAN]`; alle bearbeiteten Markdown-Dateien strikt UTF-8 ohne BOM und LF-only.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Housekeeping- & Doku-Sync-Ticket **`lmaa-6yc`** (Abschlussbericht an Orchestrator `b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0`).
- **Nächste konkrete Schritte:**
  1. Scratchpad mit `validate_scratchpad.py` sowie UTF-8-ohne-BOM/LF-Check verifizieren.
  2. Kompakten Abschlussbericht per `send_message` an `b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0` senden.

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&` verwenden (immer `;` oder getrennte Befehle). Python stets mit `$env:PYTHONUTF8="1"` und `-B` starten (`0` `__pycache__`).
- **Git `core.autocrlf=true`:** Arbeitskopien auf Windows können CRLF enthalten; beim Editieren per `edit_file` vorab auf UTF-8 ohne BOM + LF normalisieren, damit `edit_file`-Targets sauber matchen und alle geschriebenen Markdown-Dateien strikt LF-only bleiben.
- **Referenz-Backend-CI:** `.github/workflows/ci.yml` prüft sowohl `ruff check .` als auch `ruff format --check .` sowie `pytest tests ../android/app/src/test/python`.
