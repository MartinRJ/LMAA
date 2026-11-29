# Scratchpad — Subagent `sub16-ext-m9w` (`lmaa-m9w`)

> **Notfall-Wiederherstellung nach Komprimierung:** (1) Dieses Scratchpad lesen -> (2) Briefing-Lesesatz prüfen -> (3) `git status` & `git log -n 3` in `LMAA-Extension` prüfen -> (4) Erst dann weiterarbeiten.

## 1. Pflichtlektüre & Lesestand
- `LMAA-Extension/docs/plan-toast-und-android-paritaet.md` — selbst vollständig gelesen
- `LMAA-Extension/lmaa-core.js` — selbst vollständig gelesen
- `LMAA-Extension/lmaa-core.test.cjs` — selbst vollständig gelesen
- `LMAA-Extension/lmaa.html` — selbst vollständig gelesen
- `LMAA-Extension/lmaa.js` — selbst vollständig gelesen
- `LMAA-Extension/tests/browser-smoke.cjs` — selbst vollständig gelesen

## 2. Repo-, Deploy- & Prozess-Stand
- Repo: `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension`, Branch `main` (kein Push).
- Basis: `d941471`
- Commit 1: `373f6fa` — `docs: add toast notification and Android parity plan` (`docs/plan-toast-und-android-paritaet.md`)
- Commit 2: `12a2955` — `fix(ui): protect active briefing focus with ready toast and chat drafts (lmaa-m9w)` (`lmaa-core.js`, `lmaa-core.test.cjs`, `lmaa.html`, `lmaa.js`)
- Working Tree: clean (`git status --short` leer).
- Verifikation: `node --test lmaa-core.test.cjs lmaa-data.test.cjs` -> `27/27` grün (inkl. neuem Node-`vm`-DOM-Verhaltenstest für `lmaa.js`), `node --check lmaa-core.js lmaa.js` OK, `git diff --check` clean, alle editierten Dateien UTF-8 ohne BOM und LF-only (`0` CRLF), `0` neue Dependencies, `0` Secrets.

## 3. Dauerhafte Entscheidungen & Gates
- `lmaa-core.js`: `shouldAutoOpenCompletedBriefing`, `saveChatDraft`, `getChatDraft`, `clearChatDraft` als pure Funktionen exportiert; Draft-Store nutzt Duck-Typing (`isDraftStore`) statt `instanceof Map` für Realm-Sicherheit.
- `hasOpenModal()` prüft `.overlay`-Elemente auf `!el.hidden && (el.classList.contains("on") || getComputedStyle(el).display !== "none")`, da `#manageOverlay`/`#duplicateOverlay` über `.on` statt `[hidden]` gesteuert werden.
- Toast-Titel wird streng per `textContent` / DOM-API gesetzt (nie `innerHTML`); `dismissBriefingToast` iteriert `container.children` nach `dataset.briefingId` (keine Selector-Injection).
- Chat-Submit leert `#chatInput` nur, wenn `currentBriefing?.id === id`, um parallele Briefings bei Mid-Flight-Wechsel nicht zu überschreiben.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte
- Ticket `lmaa-m9w` vollständig umgesetzt, verifiziert und lokal committet.
- Hinweis für manuelle/CI-Browser-Abnahme: Playwright ist lokal nicht installiert (`MODULE_NOT_FOUND`, `LMAA_PLAYWRIGHT` nicht gesetzt); `tests/browser-smoke.cjs` wurde daher unverändert gelassen. Der vollständige UI-Interaktionsfluss (Briefing B + Draft -> Briefing A fertig -> Fokus bleibt auf B + Toast rechts oben -> Toast-Klick -> Zurück zu B -> Modal-Guard -> `✕`-Dismiss -> Mid-Flight-Submit -> External-Delete) ist zusätzlich über einen abhängigkeitsfreien `node:vm`-DOM-Test in `lmaa-core.test.cjs` verifiziert.

## 5. Umgebungs-Quirks
- Windows PowerShell 5.1: kein `&&`; `npm.ps1` durch Execution Policy blockiert; `git config core.autocrlf` ist `true` (Dateien vor Commit per Node explizit auf UTF-8 ohne BOM + LF-only normalisiert).
- Playwright nicht lokal installiert (`require.resolve('playwright')` -> `MODULE_NOT_FOUND`).
