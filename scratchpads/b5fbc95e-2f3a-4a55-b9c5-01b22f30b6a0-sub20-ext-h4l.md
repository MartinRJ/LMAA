<!-- Notfallblock nach Compaction: (1) dieses Scratchpad lesen, (2) benannten Lesesatz prüfen, (3) git status/log in LMAA-Extension abgleichen, (4) erst danach berichten. -->

# Scratchpad — Sub20 Extension `lmaa-h4l`

## (1) Pflichtlektüre & Lesestand
- `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension\docs\plan-toast-und-android-paritaet.md` — selbst vollständig gelesen
- `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension\lmaa-core.js` — selbst vollständig gelesen
- `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension\lmaa-core.test.cjs` — selbst vollständig gelesen
- `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension\lmaa.html` — selbst vollständig gelesen
- `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension\lmaa.js` — selbst vollständig gelesen

## (2) Repo-, Deploy- & Prozess-Stand
- Repo: `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension` (Branch `main`, sauber, kein `git push`)
- Vorheriger HEAD: `7061c59`
- Neuer Commit: `e088fe5` — `feat(home): add YouTube open icon and async URL preview (lmaa-h4l)`
- Geänderte Dateien (4): `lmaa-core.js`, `lmaa-core.test.cjs`, `lmaa.html`, `lmaa.js` (`+804/-10`)
- Tests: RED `45 pass / 6 fail` -> GREEN `51 pass / 0 fail` (`node --test lmaa-core.test.cjs lmaa-data.test.cjs`), `node --check` OK, `git diff --check` clean, alle Dateien UTF-8 ohne BOM und LF-only (`0` CR), `0` neue Dependencies, `0` Secrets.

## (3) Dauerhafte Entscheidungen & Gates
- Cross-Realm-Sicherheit: LRU-Cache-Helfer (`getPreviewCacheEntry`, `setPreviewCacheEntry`) nutzen Duck-Typing (`isPreviewCache`) statt `instanceof Map`; Cache-Miss liefert `undefined`, negativer Cache-Hit liefert `null`.
- XSS-/URL-Sicherheit: `#ytUrlLabel` nutzt ausschließlich `textContent` (nie `innerHTML`); `#ytUrlOpenLink` setzt `href` ausschließlich über `CORE.canonicalYoutubeUrl(videoId)` (streng 11-stellige ID) und entfernt das Attribut via `removeAttribute("href")` bei ungültiger/leerer URL.
- Platzneutralität (`0 px` vertikale Mehrhöhe): Bestehendes `<label id="ytUrlLabel" class="url-preview-label" for="ytUrl">` einzeilig mit `overflow:hidden;text-overflow:ellipsis;white-space:nowrap`; `.url-input-wrap` übernimmt `margin:8px 0 16px` von `#ytUrl`, `#ytUrlOpenLink` sitzt `position:absolute` rechts im Feld mit `#ytUrl.has-open-link { padding-right:40px }`.
- 3-Stufen-Pipeline in `lmaa.js`: (1) Instant-Hit aus `BRIEFINGS` (ignoriert Fallback-Titel), (2) In-Memory-LRU-Cache (`max=64`, inkl. negativer `null`-Hits), (3) `250 ms` Debounce + `AbortController` gegen `fetchOEmbed(vid, { signal })` mit stiller Fehlerbehandlung (`AbortError` wird nicht negativ gecacht; Sequenz-, Abort- & aktuelle-ID-Prüfung verhindern Race Conditions).

## (4) Aktiver Fokus, Leitplanken & nächste Schritte
- Ticket `lmaa-h4l` vollständig abgeschlossen und lokal committet (`e088fe5`).
- Keine offenen Blocker oder temporären Workarounds.

## (5) Umgebungs-Quirks
- Windows PowerShell 5.1: `;` statt `&&`; bei `node -e` keine verschachtelten Doppelquotes direkt an native Executables übergeben.
- Ältere VM-Harnesses in `lmaa-core.test.cjs` definieren kein `removeAttribute` auf `FakeElement` und kein `AbortController` im Sandbox-Objekt — `lmaa.js` prüft beides defensiv (`typeof ... === "function"`), während der neue `lmaa-h4l`-Harness echte `AbortController`- und `removeAttribute`-Semantik verifiziert.
