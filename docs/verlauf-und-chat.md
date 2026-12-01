# Portabler Verlauf und Chat

## Übertragen ohne Account

1. Auf dem bisherigen Gerät in **Einstellungen → Verlauf übertragen → Verlauf exportieren**
   (Extension: **Verwaltung → Verlauf exportieren**) die JSON-Datei speichern.
2. Datei per Quick Share, USB oder einem selbst gewählten Dateitransfer übertragen.
3. Auf dem Zielgerät **Verlauf importieren** wählen. Vorhandene Briefings bleiben
   erhalten; derselbe Export kann wiederholt importiert werden. Neue Nachrichten
   werden anhand ihrer IDs ergänzt. Benutzerstile werden zusätzlich angelegt;
   der bereits aktive Stil auf dem Zielgerät bleibt aktiv.
4. API-Keys auf einem neuen Gerät separat eingeben. Der Transfer enthält weder Keys
   noch Providerprofile, Kontingentzähler oder laufende Jobs.

Die Datei ist Klartext und enthält persönliche Inhalte. Sie sollte privat bleiben.
Der automatische Android-Cloud-/D2D-Backup-Ausschluss bleibt unverändert. Ein Export
muss erfolgen, solange die Historie noch auf dem bisherigen Gerät vorhanden ist.

**Beispiel S7+ → Extension → S12+:** Importiere den Export vom S7+ in die Extension und stelle dort eine Rückfrage zu einem Briefing. Exportiere den Verlauf der Extension und importiere ihn auf dem S12+. Liegt das Briefing dort schon vor, ergänzt der Import nur die fehlenden Chatnachrichten. Das funktioniert auch zurück aufs S7+. Zwei unabhängig erstellte Briefings zum selben Video haben verschiedene IDs und bleiben eigene Einträge.

## Gemeinsames Format, Version 1

```json
{
  "format": "lmaa-history",
  "version": 1,
  "briefings": [{
    "id": "stabile-portable-id",
    "videoId": "abcdefghijk",
    "title": "Synthetisches Video",
    "channel": "Testkanal",
    "markdown": "Synthetisches Briefing",
    "ts": 1,
    "model": "gpt-5.6-sol",
    "styleName": "Kurz",
    "styleInstructions": "Ein Satz.",
    "styleOutputLanguage": "Deutsch",
    "transcript": {
      "content": "[00:00:01] Synthetischer vollständiger Quelltext.",
      "label": "TRANSKRIPT",
      "language": "de",
      "provider": "primary"
    },
    "messages": [{ "id": "message-1", "role": "user", "content": "Warum?", "ts": 2 }]
  }],
  "styles": [{ "name": "Kurz", "instructions": "Ein Satz.", "outputLanguage": "Deutsch" }]
}
```

Zeitwerte sind ganzzahlige Unix-Millisekunden. `label` ist `TRANSKRIPT` oder
`RAPIDAPI_RAW_RESPONSE`; `role` ausschließlich `user` oder `assistant`. IDs sind
alphanumerisch mit Bindestrich/Unterstrich. Die kanonische URL wird aus der
validierten Video-ID konstruiert, nicht aus der Datei übernommen. Metadaten und
Markdown werden weiter als untrusted behandelt.

Grenzen: 64 MiB pro Datei, 10.000 Briefings, 100.000 Nachrichten pro Briefing,
1.000 eigene Stile. Neue Formatversionen werden kontrolliert zurückgewiesen.
Importierte Inhalte ersetzen keine bestehenden historischen Ergebnisse. Bei
abweichendem Inhalt unter derselben ID wird der gesamte Import abgebrochen. Dabei werden auch Sprache und Anbieter des Transkripts verglichen. Beide Apps melden nach erfolgreichem Import die Anzahl neu hinzugefügter Briefings und Chatnachrichten. Ein unveränderter Wiederimport ergibt für beide Zähler null.
Android verwendet eine Room-Transaktion; die Extension validiert und führt alles
zusammen, bevor sie einen gemeinsamen Storage-Schreibvorgang ausführt.

Android vergibt bei Migration 3→4 zufällige portable IDs für bestehende Briefings;
neue Briefings nutzen UUIDs. Extension-Altdaten behalten ihre vorhandenen IDs.
Chat-IDs bleiben auf allen Geräten gleich. Chatnachrichten werden beim Löschen des
zugehörigen Android-Briefings durch den Fremdschlüssel mitgelöscht.

## Chat beim App-Wechsel auf Android

Nach dem Senden stehen Frage und Bearbeitungszustand in Room. WorkManager plant den Chat als beschleunigten Auftrag ein und kann ihn bei ausgeschöpftem Kontingent regulär ausführen. Beim Wechsel in eine andere App darf der Auftrag weiterlaufen. Eine fertige Antwort und die Freigabe der Frage werden gemeinsam gespeichert. Ausstehende Fragen lassen sich abbrechen und erneut versuchen, etwa wenn das Gerät offline ist. Android kann geplante Arbeit bei fehlender Verbindung oder knappen Ressourcen verzögern.

Briefing und Chat rendern Pipe-Tabellen einschließlich Spaltenausrichtung und horizontalem Scrollen. Das Feld „Gezielte Frage“ nutzt schon vor der ersten Eingabe die verfügbare Dialogbreite.

## Websuche im Chat

Android und Extension bieten `gpt-5.6-sol` im Briefing-Chat das Responses-Tool `web_search` mit automatischer Auswahl an. Suchergebnisse gelten als unvertrauenswürdige Inhalte. HTTPS-Quellen werden direkt in der Antwort als Markdownlinks gespeichert und über das vorhandene Archivformat übertragen. Die Briefing-Erstellung verwendet weiterhin eine leere Toolliste.

## Chat-Kontext und ältere Daten

Jede Anfrage enthält Quelle und Briefing sowie einen zusammenhängenden neuesten
Ausschnitt der Nachrichten. Die Quelle wird nicht zusammengefasst. UTF-8-Bytes
bilden eine konservative Obergrenze für Byte-BPE-Tokens; das gemeinsame Budget ist
300.000 Bytes plus separat reservierter Modellausgabe. Jeder Text erhält zusätzlich
64 Bytes Framing-Reserve. Der Verlauf selbst wird niemals beschnitten.

Wenn bereits Quelle und letzte Frage das Budget übersteigen, wird kein Request
gesendet. Die Oberfläche zeigt einen Kontextfehler. Das ist bewusst konservativ;
es ist keine Behauptung über die exakte Tokenisierung/Kontextgröße des Providers.

Frühere Extension-Versionen speicherten das Transkript nicht. Für solche Einträge
verwendet der Chat das erhaltene Briefing und kennzeichnet die fehlende Quelle im
Request. Neue Analysen speichern den vollständigen Quelltext. Android-Altdaten
besitzen bereits Transkripttext/Segmente und benötigen keinen erneuten Abruf.

## Funktionsvergleich (Stand 2026-12-01)

| Funktion | Android | Extension |
|---|---|---|
| Gezielte Anweisung und zusätzlicher später normaler Abschluss | implementiert; atomare DB-Statusgrenze | implementiert; Gate vor Modellphase |
| Chat, Verlauf, Retry, keine Chat-Zusammenfassung | Room + WorkManager (`BriefingChatWorker`) | chrome.storage.local + expliziter Retry nach Tab-Neustart |
| Verlaufstransfer | gemeinsames JSON v1 | gemeinsames JSON v1 |
| Live-Suche & Kurz-URL `?v=<videoId>` | History-Karten, Detail-Metazeile & Suche nach Titel, Kanal und Video-ID / `?v=<id>` (`lmaa-m2f`) | History, Detail & Suche nach Titel, Kanal und Video-ID / `?v=<id>` |
| 3-stufiger Metadaten-Fallback bei oEmbed `401`/`403` | oEmbed → Innertube-`playerResponse` aus lokalem Chaquopy-Abruf (0 Extra-Requests) → Graceful Degradation `YouTube-Video (?v=<videoId>)` + leerer Kanal (`lmaa-o3w`) | oEmbed → Video-/Seiten-Metadaten → Graceful Degradation `YouTube-Video (?v=<videoId>)` + leerer Kanal |
| Tap-to-Edit für Titel & Kanal im Detail-View | Modal (OK/Abbrechen) + sofortiges Room-Update (`updateVideoTitle`/`updateVideoChannel`) mit Live-Sync über Detail, History, Suche & Export (`lmaa-8jz`) | direkte Bearbeitung von Titel & Kanal im Detail-View mit Live-Sync über Detail, History, Suche & Export |
| Fokus-Schutz beim Briefing-Abschluss & parallele Aufträge | `singleTask`, `PendingShareQueue`, `PendingDuplicateQueue`, `AnalysisAutoOpenPolicy` (kein Übersteuern eines gelesenen Briefings), per-Job `BriefingAnalysisWorker` (`lmaa-atw`) + Laufend-Hinweis (`lmaa-ncx`) | Fokus-Schutz beim Briefing-Abschluss (kein Übersteuern eines gerade gelesenen Briefings) |
| URL-Feld-Vorschau & „In YouTube öffnen“-Icon | `trailingIcon` (kanonische HTTPS-URL) + `0 dp` platzneutrale asynchrone Label-Vorschau über `VideoPreviewLoader` (`lmaa-fwx`) | Open-Icon & URL-Vorschau im Eingabefeld |
| Kompakter Porträt-Detail-Header | `FlowRow`-Icon-Aktionen mit `48 dp`-Touch-Targets & Tooltips (`lmaa-frk`) | kompakte Aktionsleiste im Seitenpanel |
| Eigene Stile, geschützter Standard, Sprach-/Anweisungssnapshot | vorhanden; Cold-Start-Auswahl korrigiert | Schutz, Sprache, sichtbarer aktiver Stil ergänzt |
| Zeitmarken | bestehender sicherer Renderer | einfache MM:SS/HH:MM:SS zusätzlich verlinkt; Code bleibt Text |
| Neuerstellung, Kopieren, Teilen, Löschen | vorhanden (inkl. sauberer Leer-Kanal-Formatierung) | Neuerstellung und Teilen/Dateiexport ergänzt (inkl. sauberer Leer-Kanal-Formatierung) |
| Lange Transkripte im Briefing | bestehendes Map-Reduce | stilgesteuertes Chunking ergänzt; Originalquelle bleibt erhalten |
| RapidAPI | Profile inkl. einzelner Connect/Read/Write-Timeouts | POST-Body, Statuscodes, Antwortlimit, Gesamt-Timeout, eingeschränkter cURL-Import, Defaults und Zähler ergänzt |
| Wiederaufnahme einer Analyse | WorkManager automatisch (pro Job, `ExistingWorkPolicy.KEEP`) | gespeicherter Auftrag mit ursprünglichem Stil; explizites Fortsetzen nach Tab-Abbruch |
| Secret-Speicher | Keystore/Tink | weiterhin persönlicher BYOK in lokalem Extension-Speicher |

Browser-Fetch bietet keine getrennten Connect-/Read-/Write-Timeouts wie OkHttp.
Browser-Clipboard, Teilen und Shortcuts folgen den jeweiligen Plattform-APIs.
Eine Chrome-Extension kann Android WorkManager/Keystore nicht identisch abbilden.

## Stand vom 2026-11-22 bis 2026-12-01 (UX-, Stabilitäts- & Paritätsrunde)

- **Android (Code-Stand `676e990`):** Alle 7 Nachzüge (`lmaa-atw`, `lmaa-ncx`,
  `lmaa-m2f`, `lmaa-frk`, `lmaa-o3w`, `lmaa-8jz`, `lmaa-fwx`) umgesetzt und als
  signiertes Update datenbewahrend auf **Galaxy Tab S12+ (Android 17)** und
  **Galaxy Tab S7+ 5G (Android 13)** installiert. Verifiziert mit **139**
  Android-JVM-Tests, **59** Python-Tests (Gesamtlauf inkl.
  `android/app/src/test/python`) und **32** isolierten Gerätetests auf dem
  Galaxy Tab S12+ (`de.lmaa.app.testbed`).
- **Browser-Extension (`LMAA-Extension` @ `8294c29`):** Alle 6 Paritäts-Tickets
  (`lmaa-m9w`, `lmaa-3nh`, `lmaa-6xb`, `lmaa-242`, `lmaa-h4l`, `lmaa-48s`)
  umgesetzt; **53** Extension-Node-Tests bestanden plus manuelle Chrome-Abnahme.

## Gerätetest und Release vom 2026-11-08 (historischer 0.3.0-Basisstand)

Galaxy Tab S12 (SM-X846B, Android 17): Die isolierte Gerätesuite meldete `OK (17 tests)`. Der Archiv-Wiederimport vergleicht Zeitstempel numerisch. Das mit demselben Zertifikat signierte Update auf 0.3.0 wurde über der bestehenden Installation gestartet. Für den damaligen Chat-Websuchstand bestanden 57 Android-JVM- und 21 Extension-Tests sowie der Browsertest mit Quellenlink nach Archivtransfer. Ein separater API-Live-Test mit öffentlicher Frage lieferte einen Suchaufruf und eine URL-Zitation.

Der damalige Stand mit Live-Suche und Importzählern wurde auf S7+ und S12+ als signiertes Update installiert. Auf dem S7+ bestanden 18 isolierte Gerätetests, darunter der Test zum vollständigen Zurückrollen eines Imports bei abweichendem Anbieter oder abweichender Sprache. Für die Extension bestanden damals 22 Node-Tests und der Browsertest. Der Nutzer bestätigte App → App, Extension → App und App → Extension sowie die Live-Suche im Browser.

## Frühere Prüfungen vor dem ersten Gerätetest

- Android: 56 JVM-Tests, Debug-APK, Instrumentierungskompilierung und Lint bestanden.
- `python android/scripts/check-migration.py`: tatsächliche 3→4-SQL gegen
  Room-Schema 4, Bestandsdaten, IDs nach Reopen, Fremdschlüssel/Cascade bestanden.
- Extension: 20 Node-Vertragstests und ein Playwright-Lauf mit echter entpackter
  Extension und ausschließlich synthetischen Providerantworten bestanden.
