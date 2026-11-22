# Konversations-Scratchpad (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub14-fwx-preview`)

> **PFLICHT-NOTFALLROUTINE NACH KONTEXTKOMPRIMIERUNG (`<CONTEXT_SUMMARY>`) — KEIN VOLL-RELOAD!**
> Vor **jeder** inhaltlichen Weiterarbeit nach einer Komprimierung zwingend exakt diese 4 Schritte ausführen (Orchestrator vollständig; Subagenten/Worker nutzen eigenes Kurz-Scratchpad + Briefing + Schritt 3):
> 1. **Scratchpad lesen:** Dieses Scratchpad vollständig einlesen.
> 2. **Projekt-Digest & Driftcheck statt Voll-Reload:** `PFLICHTLEKTUERE.md` ungekürzt einlesen (bei `> 46.080 Bytes` gestaffelt per `ByteOffset`) und Quellen-Drift gegen `PFLICHTLEKTUERE-QUELLEN.json` via `pflichtlektuere_quellen.py check` prüfen — niemals blind sämtliche Originaldokumente neu einlesen!
> 3. **Rückwärts-Transkript ohne Thinking-/Tool-Ballast:** `"$HOME/.gemini/config/plugins/orchestrator-meta/skills/orchestrator-meta/scripts/recover_transcript_after_compaction.py" "<Artifact Directory Path>"` ausführen (bei `> 9,2 KB` erzeugte `<Artifact Directory Path>/scratch/compaction_recovery.txt` in 1 `read_file`-Aufruf komplett lesen; alte Bilder nur bei wirklichem Bedarf neu laden).
> 4. **Realitätsabgleich & Update:** `git status` / `git diff`, aktive Worker und Timer prüfen, dieses Scratchpad bei Bedarf aktualisieren — erst danach antworten oder weiterarbeiten.

*(Zustandsbasierter, strikt historienloser und secretfreier Ist-Snapshot für LMAA-Subagent `sub14` / Ticket `lmaa-fwx`.)*

## 1. Pflichtlektüre & tatsächlicher Lesestand

| Datei | Leseridentität | Kernbefund / Gültigkeitsstand |
|---|---|---|
| `android/app/src/main/java/de/lmaa/app/MainActivity.kt` | selbst vollständig gelesen | Home-Eingabefeld (`OutlinedTextField`), `openCanonicalVideo`, `ActionTooltip` (zuvor `DetailActionTooltip`), `history`-Übergabe geprüft und erweitert |
| `android/app/src/main/java/de/lmaa/app/YoutubeOEmbedMetadataProvider.kt` | selbst vollständig gelesen | `MetadataProvider`-Interface, `VideoMetadata.sanitizeTitle`/`sanitizeChannelTitle`/`isFallbackVideoTitle` und oEmbed-Fehlercodes geprüft |
| `android/app/src/main/java/de/lmaa/app/YoutubeUrlParser.kt` | selbst vollständig gelesen | Validierung auf 11-stellige `videoId` und kanonische HTTPS-URL `https://www.youtube.com/watch?v=<videoId>` geprüft |
| `android/app/src/main/res/values/strings.xml` | selbst vollständig gelesen | Bestehende Strings `R.string.url_label` (`YouTube-Link`) und `R.string.open_youtube_video` (`Video auf YouTube öffnen`) wiederverwendet |
| `android/app/src/main/res/drawable/ic_action_open_video.xml` | selbst vollständig gelesen | Vorhandenes lokales Vector-Drawable (`24dp` aus `lmaa-frk`, statt nicht existierendem `ic_action_open_youtube`) wiederverwendet |
| `android/app/src/test/java/de/lmaa/app/BriefingMetadataUiHelpersTest.kt` | selbst vollständig gelesen | Testkonventionen für UI-Formatier- und Sanitisierungs-Helper eingesehen |

## 2. Aktueller Repo-, Deploy- & Prozess-Stand

- **Branch & Working Tree:** Nur eigene Änderungen unter `android/app/src/` (`MainActivity.kt` geändert, `VideoPreviewLoader.kt` und `YoutubeInputPreviewTest.kt` neu) sowie dieses Scratchpad; kein `git commit`, kein `git push`, `0` Overlap mit parallelem Housekeeping-Worker.
- **Beads-Defect-Tracker (`LMAA`-Board):** Ticket `lmaa-fwx` — Implementierung und Offline-Verifikation abgeschlossen; zentraler Commit, Tracker-Abschluss und Tablet-Deploy erfolgen durch den Orchestrator.
- **Test- & Verifikationsstand:**
  - **RED:** `.\gradlew.bat test --offline` scheiterte in `:app:compileInstrumentedUnitTestKotlin` wie erwartet mit `Unresolved reference` für `formatYoutubeInputLabel`, `VideoPreviewMetadata`, `parseYoutubeOpenTarget`, `VideoPreviewLoader`.
  - **GREEN + Full Build:** `.\gradlew.bat test lintDebug compileInstrumentedAndroidTestKotlin assembleRelease --offline` bestanden (`BUILD SUCCESSFUL in 56s`); `30` Testsuiten, `139` JVM-Tests (`16` neu in `YoutubeInputPreviewTest`), `0` Failures/Errors/Skipped; `lintDebug`, `compileInstrumentedAndroidTestKotlin` und `assembleRelease` erfolgreich; Secret-Scan über alle eigenen geänderten/neuen Dateien `0` Treffer.
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine aktiven Hintergrundprozesse; Rückmeldung an Orchestrator steht unmittelbar an.

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **Zero-Secret-Leakage:** Keine Secrets, API-Keys, Keystore-Daten oder echten Transkripte gelesen, geloggt oder in Tests verwendet (ausschließlich synthetische Fixtures).
- **0 dp extra vertikaler Platzverbrauch (`lmaa-fwx`):** Vorschau nutzt ausschließlich das bestehende einzeilige `OutlinedTextField`-`label` (`maxLines = 1, overflow = TextOverflow.Ellipsis`), kein `supportingText`, keine zusätzliche Zeile; YouTube-Open-Icon sitzt als kompaktes `IconButton` im `trailingIcon`-Slot (48dp Touch-Target, `ActionTooltip`).
- **0 neue Dependencies & strikte URL-Sicherheit:** Nutzung von vorhandenem `R.drawable.ic_action_open_video` und `openCanonicalVideo(context, validInput.canonicalUrl)` ausschließlich für validierte 11-stellige `videoId`.
- **Stille Fehlerbehandlung & Cancellation-Sicherheit:** `VideoPreviewLoader` priorisiert lokale `history` (ignoriert Fallback-Titel `YouTube-Video (?v=...)`), cached oEmbed-Treffer per LRU (max. 64 Einträge), debounced 250ms abbrechbar vor `Dispatchers.IO`-oEmbed, propagiert `CancellationException` und schluckt oEmbed-401/404/Netzwerkfehler still (`null`).
- **Isolations- und Git-Regeln:** Kein `connectedDebugAndroidTest`, kein `git commit`, kein `git push`, keine Änderungen außerhalb `android/app/src/` und dieses Scratchpads.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Abschlussmeldung zu `lmaa-fwx` (Home-YouTube-Open-Icon + platzneutrale asynchrone Titel-/Kanal-Vorschau) an den Orchestrator senden.
- **Nächste konkrete Schritte:**
  1. Scratchpad mit `validate_scratchpad.py` validieren und Zeilenenden (`LF`, UTF-8 ohne BOM) verifizieren.
  2. Strukturierte Abschlussmeldung inkl. Dateiliste, RED->GREEN-Nachweis und exakten Gradle-/Lint-/Build-Ergebnissen per `send_message` an `b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0` senden.

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&` verwenden (`;` oder getrennte Befehle); vor Python-Aufrufen `$env:PYTHONUTF8="1"` und `-B` setzen.
- **Dateiformat:** Neue Kotlin-Dateien und dieses Scratchpad strikt UTF-8 ohne BOM, LF-only (`\n`).
- **Drawable-Name im Bestand:** Das lokale YouTube-Open-Vector-Drawable aus `lmaa-frk` heißt `R.drawable.ic_action_open_video` (nicht `ic_action_open_youtube`) und der Eingabelabel-String heißt `R.string.url_label` (nicht `youtube_link_label`).
- **Gradle-Tasknamen:** Unit-Tests laufen über `:app:test` / `:app:testInstrumentedUnitTest` (kein `testDebugUnitTest`); Configuration Cache bleibt wegen Chaquopy 17 deaktiviert.
