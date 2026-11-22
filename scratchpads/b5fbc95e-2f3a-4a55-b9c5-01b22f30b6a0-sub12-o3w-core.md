# Konversations-Scratchpad (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0-sub12-o3w-core`)

> **PFLICHT-NOTFALLROUTINE NACH KONTEXTKOMPRIMIERUNG (`<CONTEXT_SUMMARY>`) — KEIN VOLL-RELOAD!**
> Vor **jeder** inhaltlichen Weiterarbeit nach einer Komprimierung zwingend exakt diese 4 Schritte ausführen (Subagenten/Worker nutzen eigenes Kurz-Scratchpad + Briefing + Schritt 3):
> 1. **Scratchpad lesen:** Dieses Scratchpad vollständig einlesen.
> 2. **Projekt-Digest & Driftcheck statt Voll-Reload:** `PFLICHTLEKTUERE.md` / `PFLICHTLEKTUERE-QUELLEN.json` nur falls im Briefing vorgesehen — sonst ausschließlich den benannten Lesesatz verwenden.
> 3. **Rückwärts-Transkript ohne Thinking-/Tool-Ballast:** `"$HOME/.gemini/config/plugins/orchestrator-meta/skills/orchestrator-meta/scripts/recover_transcript_after_compaction.py" "<Artifact Directory Path>"` ausführen.
> 4. **Realitätsabgleich & Update:** `git status` / `git diff` prüfen, dieses Scratchpad bei Bedarf aktualisieren — erst danach antworten.

*(Zustandsbasierter, strikt historienloser und secretfreier Ist-Snapshot für Subagent `sub12-o3w-core`.)*

## 1. Pflichtlektüre & tatsächlicher Lesestand

| Datei | Leseridentität | Kernbefund / Gültigkeitsstand |
|---|---|---|
| `android/app/src/main/python/lmaa_transcript.py` | selbst vollständig gelesen | Chaquopy-Bridge erweitert um isolierten Innertube-`videoDetails`-Tap + Sanitizer |
| `backend/.venv/Lib/site-packages/youtube_transcript_api/_transcripts.py` | selbst vollständig gelesen | Gepinnte `1.2.4`-Schnittstelle (`TranscriptListFetcher._fetch_innertube_data`) geprüft |
| `android/app/src/main/java/de/lmaa/app/LocalTranscriptProvider.kt` | selbst vollständig gelesen | `EmbeddedVideoMetadata` + sicheres JSON-Parsing ergänzt (`opt(key) as? String`, `!isNull`) |
| `android/app/src/main/java/de/lmaa/app/TranscriptFallbackResolver.kt` | selbst vollständig gelesen | Reicht `TranscriptFetchResult.Success` unverändert inkl. `embeddedMetadata` durch |
| `android/app/src/main/java/de/lmaa/app/YoutubeOEmbedMetadataProvider.kt` | selbst vollständig gelesen | `VideoMetadata`-Companion (Fallback, Embedded-Builder, Sanitizer, `isFallbackVideoTitle`) ergänzt |
| `android/app/src/main/java/de/lmaa/app/BriefingPipeline.kt` | selbst vollständig gelesen | 3-stufiger Metadatenpfad bei `OEMBED_HTTP_401`/`OEMBED_HTTP_403` implementiert |
| `android/app/src/main/java/de/lmaa/app/BriefingService.kt` | selbst vollständig gelesen | Leeres `channelTitle` wird im `UNTRUSTED_OEMBED_METADATEN`-Block sauber weggelassen |
| `android/app/src/main/java/de/lmaa/app/history/LmaaDatabase.kt` | selbst vollständig gelesen | Schema Version 4 unverändert; `mergeVideoEntity`, `upsertVideoPreservingMetadata`, `updateVideoTitle`, `updateVideoChannel`, `observeBriefing` ergänzt |
| `android/app/src/main/java/de/lmaa/app/history/BriefingHistoryRepository.kt` | selbst vollständig gelesen | `observeBriefing`, `updateVideoTitle`, `updateVideoChannel` mit Sanitisierung & Validierung ergänzt |

## 2. Aktueller Repo-, Deploy- & Prozess-Stand

- **Working Tree (ohne Commit/Push):** Geänderte Produktdateien: `lmaa_transcript.py`, `LocalTranscriptProvider.kt`, `YoutubeOEmbedMetadataProvider.kt`, `BriefingPipeline.kt`, `BriefingService.kt`, `LmaaDatabase.kt`, `BriefingHistoryRepository.kt`. Tests erweitert/neu: `test_lmaa_transcript.py`, `BriefingPipelineTest.kt`, `BriefingServiceTest.kt`, `LocalTranscriptProviderTest.kt`, `BriefingHistoryRepositoryTest.kt`. UI-Dateien (`MainActivity.kt`, `strings.xml`, Layouts) und Room-Schema-4-JSON unberührt.
- **Test- & Verifikationsstand:**
  - Python `pytest` (`android/app/src/test/python/test_lmaa_transcript.py` + `backend/tests`): `59 passed` (`0` Fehler); `ruff check`: `All checks passed!`.
  - Android JVM-Tests (`.\gradlew.bat test --offline --rerun-tasks` -> `:app:testInstrumentedUnitTest`): `117 tests, 0 failures, 0 errors` über `28` Suites.
  - Android Kompilierung (`:app:compileDebugKotlin`, `:app:compileInstrumentedAndroidTestKotlin` `--offline`): `BUILD SUCCESSFUL`.
  - Schema-/Migrationscheck (`python -B android/scripts/check-migration.py`): `PASS` (Schema 4 unverändert).
- **Aktive Hintergrundprozesse / Worker / Timer:** Keine.

## 3. Dauerhaft geltende Entscheidungen & harte Gates

- **Zero-Secret-Leakage:** Nur synthetische Fixtures in allen Python- und Kotlin-Tests; keine Secret-Dateien oder realen Transkripte berührt.
- **1-Task-Scoping:** Keine Änderungen an `MainActivity.kt`, `strings.xml`, UI-Layouts, Room-Schema-Version 4, kein `git commit`/`git push`, kein `connectedDebugAndroidTest` gegen `de.lmaa.app`.
- **Fehler-Isolation & Rückwärtskompatibilität:** `videoDetails`-Extraktion in Python ist per `contextlib.suppress(Exception)`/`try-except` strikt vom Transkriptabruf isoliert; `TranscriptFetchResult.Success.embeddedMetadata` hat Default `null`.

## 4. Aktiver Fokus, Leitplanken & nächste Schritte

- **Aktives Arbeitspaket:** Core-/Python-/Pipeline-/Repository-Teil für `lmaa-o3w` (Option 2a) und DAO-/Repository-Grundlage für `lmaa-8jz` (Tap-to-Edit) abgeschlossen und verifiziert.
- **Nächste konkrete Schritte:**
  1. Exakte Abschlussmeldung inkl. Public-API-Signaturen, RED->GREEN-Belegen und Testergebnissen per `send_message` an Orchestrator (`b5fbc95e-2f3a-4a55-b9c5-01b22f30b6a0`) übermitteln.
  2. UI-Subagent integriert `observeBriefing`, `updateVideoTitle` und `updateVideoChannel` in Detail-/History-UI.

## 5. Umgebungs-Quirks & Fallstricke

- **Windows PowerShell 5.1:** Kein `&&`; `;` verwenden. Python stets mit `$env:PYTHONUTF8="1"` und `-B`.
- **Gradle Unit-Test-Task:** Im Modul `:app` existiert kein `testDebugUnitTest`-Task; die JVM-Unit-Tests laufen über `:app:testInstrumentedUnitTest` bzw. `.\gradlew.bat test --offline`.
- **Android `org.json.JSONObject.optString`:** Liefert bei JSON `null` den Literalstring `"null"` — daher konsequent `if (isNull(key)) null else opt(key) as? String` verwenden.
