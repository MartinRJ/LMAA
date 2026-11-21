# Konversations-Scratchpad (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub1-orchestrator-docs`)

> **PFLICHT-NOTFALLROUTINE NACH KONTEXTKOMPRIMIERUNG (`<CONTEXT_SUMMARY>`) — KEIN VOLL-RELOAD!**
> Vor **jeder** inhaltlichen Weiterarbeit nach einer Komprimierung zwingend exakt diese 4 Schritte ausführen (Orchestrator vollständig; Subagenten/Worker nutzen eigenes Kurz-Scratchpad + Briefing + Schritt 3):
> 1. **Scratchpad lesen:** Dieses Scratchpad vollständig einlesen.
> 2. **Projekt-Digest & Driftcheck statt Voll-Reload:** `PFLICHTLEKTUERE.md` ungekürzt einlesen (bei `> 46.080 Bytes` gestaffelt per `ByteOffset`) und Quellen-Drift gegen `PFLICHTLEKTUERE-QUELLEN.json` via `pflichtlektuere_quellen.py check` prüfen — niemals blind sämtliche Originaldokumente neu einlesen!
> 3. **Rückwärts-Transkript ohne Thinking-/Tool-Ballast:** `"$HOME/.gemini/config/plugins/orchestrator-meta/skills/orchestrator-meta/scripts/recover_transcript_after_compaction.py" "<Artifact Directory Path>"` ausführen (bei `> 9,2 KB` erzeugte `<Artifact Directory Path>/scratch/compaction_recovery.txt` in 1 `read_file`-Aufruf komplett lesen; alte Bilder nur bei wirklichem Bedarf neu laden).
> 4. **Realitätsabgleich & Update:** `git status` / `git diff`, aktive Worker und Timer prüfen, dieses Scratchpad bei Bedarf aktualisieren — erst danach antworten oder weiterarbeiten.

*(Zustandsbasiertes Kurz-Scratchpad des Dokumentations- und Governance-Subagenten Tiefe 1 für LMAA.)*

## 1. Pflichtlektüre & tatsächlicher Lesestand

| Datei | Leseridentität | Kernbefund / Gültigkeitsstand |
|---|---|---|
| `AGENTS.md` | selbst vollständig gelesen | Alle 566 Zeilen gelesen: 20 Architekturregeln, M0–M4 + Post-MVP + 2026-11-08-Stand vollständig erfasst |
| `README.md` | selbst vollständig gelesen | Alle 577 Zeilen gelesen: Release 0.3.0, Laufzeitgrenzen, BYOK/Tink/DataStore, Datenmodell, Milestones, Risiken |
| `docs/anforderungs-vv.md` | selbst vollständig gelesen | Alle 191 Zeilen gelesen: V&V-Matrix (LOC–REL + FOC/CHAT/MIG/DAT-002/INT-002/STY-003), offene S7+-Restpunkte |
| `docs/verlauf-und-chat.md` | selbst vollständig gelesen | Alle 126 Zeilen gelesen: `lmaa-history` v1 Format/Limits, WorkManager-Chat, `web_search`, Funktionsvergleich |
| `orchestrator-meta/resources/_template_scratchpad.md` | selbst vollständig gelesen | Vorlage inkl. 4-Schritte-Notfallkopf und 5 Pflichtsektionen übernommen |
| `orchestrator-meta/resources/_template_pflichtlektuere.md` | selbst vollständig gelesen | 5-Sektionen-Struktur und Vorrangregel übernommen |
| `orchestrator-meta/resources/_template_pflichtlektuere_quellen.json` | selbst vollständig gelesen | Schema v1 und erlaubte Quellenrollen geprüft |

## 2. Aktueller Repo-, Deploy- & Prozess-Stand

- **Branch & Working Tree:** `main` @ `ffedf3f` (`Fix parallel share briefings history loss (lmaa-atw)`); vorbestehend `M .gitignore`; bearbeitete Governance-/Doku-Dateien: `AGENTS.md`, `PFLICHTLEKTUERE.md`, `PFLICHTLEKTUERE-QUELLEN.json`, `Scratchpads.md`, `scratchpads/_template_scratchpad.md`, `scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0.md`, `scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub1-orchestrator-docs.md` (kein `git add`/`git commit`).
- **Unberührte Bereiche:** `android/`, `backend/`, `README.md`, `docs/`, `../Lambda` (0 Schreibzugriffe), `../CovidAmpel` (0 Zugriffe).
- **Verifikation:** `pflichtlektuere_quellen.py update` + `check` (Exitcode `0`, `[CLEAN]`), `validate_scratchpad.py` (Exitcode `0`) sowie BOM-/LF-only-Prüfung ausgeführt.

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- Striktes 1-Task-Scoping auf Governance- & Orchestrator-Dokumentation; keinerlei Änderungen unter `android/` oder `backend/`; kein `git add`/`git commit`.
- Zero-Secret-Leakage: keine lokalen Key-Dateien, Keystores oder `.env` gelesen oder referenziert.
- `PFLICHTLEKTUERE.md`, `PFLICHTLEKTUERE-QUELLEN.json`, `Scratchpads.md` und alle Scratchpads strikt `UTF-8` ohne BOM und `LF`-only (`0` CRLF); `AGENTS.md` bewahrt konsistent bestehendes CRLF ohne BOM.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Abgeschlossen — Erweiterte 5-Stufen-Methode für komplexere Änderungen zentral in `AGENTS.md` verankert, `PFLICHTLEKTUERE.md` & `PFLICHTLEKTUERE-QUELLEN.json` synchronisiert und `Scratchpads.md` um alle `lmaa-atw`-Subagenten & 5er-QA-Schwärme ergänzt.
- **Nächste konkrete Schritte:**
  1. Verifikationsergebnisse per `send_message` an den Parent-Orchestrator `b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0` übermitteln.

## 5. Umgebungs-Quirks & Fallstricke

- Windows PowerShell 5.1: Kein `&&`, stattdessen `;` oder getrennte Befehle; Python stets via `$env:PYTHONUTF8="1"; python -B ...`.
- `write_file` unter Windows nach dem Schreiben auf LF-only und BOM-Freiheit prüfen und bei Bedarf bereinigen.
