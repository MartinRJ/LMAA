# Scratchpads — Konversations-Register für LMAA

Dieses Register verwaltet die zustandsbasierten Konversations-Scratchpads für **LMAA** (`E:\Eigene Dateien\Eigene Projekte\LMAA`) gemäß den globalen Orchestrator-Betriebsregeln (`orchestrator-meta`).

## Verbindliche Betriebsregeln

- **3-Schichten-Lesepfad (Start & nach Komprimierung):**
  1. `PFLICHTLEKTUERE.md` ungekürzt lesen und Aktualität gegen `PFLICHTLEKTUERE-QUELLEN.json` via `pflichtlektuere_quellen.py check --root "."` prüfen (kein Voll-Reload aller Originale).
  2. Eigenes zustandsbasiertes Scratchpad (`scratchpads/<KONVERSATIONS-ID>.md`) lesen und alle 2–3 Runden sowie vor Übergabe, Unterbrechung, Komprimierung und Abschluss aktualisieren.
  3. Originaldokumente (`AGENTS.md`, `README.md`, `docs/anforderungs-vv.md`, `docs/verlauf-und-chat.md`, read-only `../Lambda/docs/DEFECT-TRACKER-HANDBUCH.md`) gezielt On-Demand gemäß Routing-Tabelle in `PFLICHTLEKTUERE.md` laden oder als `benannten Lesesatz` an Worker delegieren.
- **Zwingender `< 5m`-KV-Cache-Timer & Modellkonstanz:** Bei **jedem** Subagenten-/Worker-Einsatz sofort einen `< 5m`-Timer (`schedule`, `DurationSeconds: 240`, `TimerCondition: "any"` bzw. `"never"`) setzen und vor Ablauf erneuern (`KV-Cache-TTL = 5 Min.`). Modellwechsel innerhalb einer laufenden Orchestrator-Konversation vermeiden (Cache-Miss).
- **Vorlage & Pflichtvalidierung:** Jedes neue Scratchpad folgt exakt [`scratchpads/_template_scratchpad.md`](scratchpads/_template_scratchpad.md) (4-Schritte-Notfallkopf vor Sektion 1, exakt 5 Pflichtsektionen, gültige `Leseridentität`, secretfrei, UTF-8 ohne BOM, LF-only) und muss `validate_scratchpad.py` mit Exitcode `0` bestehen.

## Konversations-Register

| Konversations-ID / Datei | Rolle & Modell | Status | Fokus / Scope |
|---|---|---|---|
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0.md) | Reiner Orchestrator (`Gemini 4 Neon High`) | aktiv | Pflichtlektüre-/Scratchpad-System; LMAA-Tickets `lmaa-atw`, `lmaa-ncx`, `lmaa-m2f`, `lmaa-frk`, `lmaa-o3w`, `lmaa-8jz` abgeschlossen; Nachzug `lmaa-fwx` & `lmaa-6yc` |
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub1-orchestrator-docs.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub1-orchestrator-docs.md) | Subagent Tiefe 1 (`sub1-orchestrator-docs`) | abgeschlossen | Erstellung & Nachzug von `PFLICHTLEKTUERE.md`, `PFLICHTLEKTUERE-QUELLEN.json`, `Scratchpads.md`, initialen Scratchpads & 5-Stufen-Methode in `AGENTS.md` |
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub2-atw-investigator.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub2-atw-investigator.md) | Subagent Tiefe 1 (`sub2-atw-investigator`, Code Read-Only) | abgeschlossen | Evidenzbasierte Root-Cause-Analyse & TDD-Fix-Plan für P1-Bug `lmaa-atw` |
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub3-spec-author.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub3-spec-author.md) | Subagent Tiefe 1 (`sub3-spec-author`) | abgeschlossen | Formale Spec (Rev. 1 & Rev. 2 inkl. Codefragmenten) für `lmaa-atw` |
| `spec-val-1`..`spec-val-5` *(ephemer, Read-Only QA-Schwarm)* | 5× QA-Reviewer (`gemini-4-hydrogen-high`) | abgeschlossen | Unbiased open-ended 5er-Schwarm-Spec-Validierung für `lmaa-atw` |
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub4-tdd-core.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub4-tdd-core.md) | Subagent Tiefe 1 (`sub4-tdd-core`) | abgeschlossen | Funktionslevel-TDD-Implementierung Core/Repository/WorkManager für `lmaa-atw` |
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub5-tdd-ui.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub5-tdd-ui.md) | Subagent Tiefe 1 (`sub5-tdd-ui`) | abgeschlossen | Funktionslevel-TDD-Implementierung UI/Activity/ViewModel & lokaler Commit `ffedf3f` für `lmaa-atw` |
| `commit-val-1`..`commit-val-5` *(ephemer, Read-Only QA-Schwarm)* | 5× QA-Reviewer (`gemini-4-hydrogen-high`) | abgeschlossen | Unabhängige open-ended 5er-Schwarm-Commit-Überprüfung auf `ffedf3f` für `lmaa-atw` |
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub6-review-fixes.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub6-review-fixes.md) | Subagent Tiefe 1 (`sub6-review-fixes`) | abgeschlossen | Post-Review-Härtung & TDD-Nachbesserung (`84a5215`) nach `commit-val-1..5` für `lmaa-atw` |
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub7-device-verify.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub7-device-verify.md) | Subagent Tiefe 1 (`sub7-device-verify`) | abgeschlossen | Isolierte Gerätetests (`30/30` auf `de.lmaa.app.testbed`, Galaxy Tab S12+ / Android 17) & datenbewahrendes Release-Update (`adb install -r`) |
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub9-ncx-kiss-fix.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub9-ncx-kiss-fix.md) | Subagent Tiefe 1 (`sub9-ncx-kiss-fix`) | abgeschlossen | KISS-Hinweisbanner (`lmaa-ncx`) & Foreground-Stage-Deduplizierung (`C2-02`, Commit `695f8b3`) |
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub10-short-url-ux.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub10-short-url-ux.md) | Subagent Tiefe 1 (`sub10-short-url-ux`) | abgeschlossen | Kurz-URL `?v=<videoId>` in History & inline in Detail-Metadatenzeile (`lmaa-m2f`, Commits `d421d91` + `7bd072e`) |
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub11-frk-detail-ux.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub11-frk-detail-ux.md) | Subagent Tiefe 1 (`sub11-frk-detail-ux`) | abgeschlossen | Kompakter Briefing-Detail-Header für Porträtmodus (`lmaa-frk`, Commit `7af0f8c`) |
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub12-o3w-core.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub12-o3w-core.md) | Subagent Tiefe 1 (`sub12-o3w-core`) | abgeschlossen | Python-Bridge Innertube-`videoDetails` Fallback, 3-stufige Metadaten-Pipeline & Room-Update/Schutz (`lmaa-o3w`/`lmaa-8jz`) |
| [`scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub13-o3w-ui.md`](scratchpads/b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub13-o3w-ui.md) | Subagent Tiefe 1 (`sub13-o3w-ui`) | abgeschlossen | Tap-to-Edit Titel/Kanal im Briefing-Detail, Leer-Kanal-Darstellung, Room-Instrumented-Tests & Commit `f02f20f` (`lmaa-o3w`/`lmaa-8jz`) |
