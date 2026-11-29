# Notfallblock (vor Weiterarbeit nach Komprimierung)
1. Dieses Scratchpad vollständig lesen.
2. Briefing-Auftrag (`lmaa-3nh`) prüfen (kein Voll-Reload fremder Projektdokus).
3. Realitätsabgleich (`git status`, `git log -1`, `node --test`).
4. Ergebnis an Parent (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0`) melden.

## 1. Pflichtlektüre & Lesestand
- `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension\docs\plan-toast-und-android-paritaet.md`: selbst vollständig gelesen
- `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension\lmaa-core.js`: selbst vollständig gelesen
- `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension\lmaa-core.test.cjs`: selbst vollständig gelesen
- `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension\lmaa-data.js`: selbst vollständig gelesen
- `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension\lmaa-data.test.cjs`: selbst vollständig gelesen
- `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension\lmaa.js`: selbst vollständig gelesen

## 2. Repo-, Deploy- & Prozess-Stand
- Repo: `E:\Eigene Dateien\Eigene Projekte\LMAA-Extension` (Branch `main`, clean working tree, kein `git push`).
- Basis-HEAD: `12a2955` -> neuer lokaler Commit: `fdc4179` (`fdc4179b0ffe0caf71cff151a1bcf7744a1c8f3f`), `fix(metadata): add oEmbed r.ok check, Innertube fallback and empty-channel formatting (lmaa-3nh)`.
- Geänderte Dateien: `lmaa-core.js`, `lmaa.js`, `lmaa-core.test.cjs`, `lmaa-data.test.cjs` (alle UTF-8 ohne BOM, `0` CRLF, `0` neue Dependencies, Secret-Scan sauber).
- Verifikation: `node --test lmaa-core.test.cjs lmaa-data.test.cjs` (`34/34` grün), `node --check lmaa-core.js lmaa-data.js lmaa.js` (OK), `git diff --check` (clean).

## 3. Dauerhafte Entscheidungen & Gates
- 3-stufige Metadaten-Auflösung in `lmaa-core.js`: `oEmbed` (`r.ok` + Sanitisierung) -> `Innertube playerResponse.videoDetails` (strikt `try/catch`-isoliert) -> Sicherheitsnetz `YouTube-Video (?v=<videoId>)` / `""` inkl. Überschreibschutz aus `BRIEFINGS` derselben `videoId` (Legacy-`"Unbekannt"` und Fallback-Titel blockieren kein Upgrade).
- Untrusted-Metadaten (`title`, `channel`) strikt typgeprüft, steuerzeichen-bereinigt, längenbegrenzt (`300`/`200` Zeichen inkl. Surrogate-Pair-Schutz) und ausschließlich per `textContent` gerendert (`renderHistory`, `openBriefing` `#detailTitle`/`#detailMeta`, Toast, Duplikatdialog — kein `innerHTML`).
- `b.transcript` persistiert explizit `{ content, label, language, provider }` ohne `embeddedMetadata`-Restfeld.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte
- Ticket `lmaa-3nh` vollständig implementiert, verifiziert und lokal committet; keine offenen Punkte für diesen Slice.

## 5. Umgebungs-Quirks
- Windows PowerShell 5.1: kein `&&`, stattdessen `;`; Git zeigt `LF will be replaced by CRLF`-Warnung bei `core.autocrlf=true`, Arbeitskopie-Dateien sind alle streng LF-only (`crlf=0`) und BOM-frei geprüft.
