# Anforderungsvalidierung und -verifikation

Stand: 2026-12-01

## Zweck und Begriffe

Dieses Dokument trennt zwei Fragen:

- **Validation:** Ist die Anforderung in sich konsistent und entspricht sie dem
  tatsächlichen Bedarf der Stakeholder?
- **Verification:** Ist die validierte Anforderung in Code, Konfiguration und
  Tests nachweisbar korrekt umgesetzt?

Primärer Stakeholder ist der Nutzer und Betreiber des persönlichen Galaxy Tab
S7+ 5G (Android 13 / One UI 5.1.1) sowie seit November 2026 zusätzlich eines
Galaxy Tab S12+ (Android 17). Weitere Perspektiven sind Datenschutz/Secret-Schutz,
Wartbarkeit und die begrenzten Providerkontingente.

## Korrigierte Stakeholderanforderung

LMAA muss auf dem Android-Tablet ohne eigenen Server, Hosting-Dienst oder
laufenden PC funktionieren. Der Primärtranskriptabruf erfolgt innerhalb der App
mit `youtube-transcript-api`. Externe Netzwerkziele sind nur YouTube/oEmbed,
OpenAI und bei explizit aktiviertem Fallback RapidAPI.

„Komplett lokal“ bezeichnet damit die App-Laufzeit, Orchestrierung,
Transkriptbeschaffung und Persistenz. Es bedeutet nicht Offline-Inferenz:
`gpt-5.6-sol` wird weiterhin über die OpenAI API ausgeführt.

## V&V-Matrix

| ID | Anforderung | Validation | Verification (Stand 2026-12-01) | Nächster Nachweis |
|---|---|---|---|---|
| LOC-001 | Kein LMAA-Server, kein PC, keine Domain | **validiert**; entspricht dem persönlichen mobilen Workflow und vermeidet zusätzliche Betriebskosten | **erfüllt**; produktiver Ein-Schritt-Pfad und Room-Historie laufen autonom auf dem Tablet, gespeicherte Details öffnen nach Kaltstart ohne Analyse | Netzwerkziel-Regression in M4 |
| TRN-001 | `youtube-transcript-api` läuft primär in der APK | **validiert**; Chaquopy 17 passt zu AGP 9.2.1, minSdk 26, Python 3.10 und ARM64 | **erfüllt**; APK-/Offline-Build, mehrere reale Abrufe, kontrollierter Short ohne Captions und erfolgreicher CC-Short `Rq5iOD-mcEI` bestanden | weitere repräsentative Videos in M4 |
| TRN-002 | Kein API-Key für den Primärtranskriptpfad | **validiert**; die Bibliothek fordert keinen Key und keinen Headless Browser | **erfüllt auf dem Zielgerät**; lokale Key-Dateien fehlen in der APK, RapidAPI wurde nicht aufgerufen | APK-Secret-Scan fortführen |
| FAL-001 | Frei konfigurierbare RapidAPI-Quelle mit `Aus`, `Nur als Fallback` und `RapidAPI bevorzugt` | **validiert**; ermöglicht Anbieterwechsel bei Ausfall der undokumentierten YouTube-Schnittstelle und kann RapidAPI bewusst als Primärquelle verwenden | **erfüllt**; deklaratives Profil mit Endpoint, GET/POST, Query, erlaubten Headern, Body, Erfolgsstatuscodes, vier Timeouts und Antwortlimit; eingeschränkter cURL-Import; Default-Wiederherstellung; symmetrische Routing-Wahrheitstabelle und exakt ein Zweitprovideraufruf sind per JVM/MockWebServer geprüft. Profilpersistenz und Settings-UI liefen isoliert auf Android 13; ein realer Release-E2E-Lauf im bevorzugten Modus erhöhte den Stand auf 5 Versuche/5 Erfolge | beide Providerreihenfolgen in der Regression beibehalten |
| FAL-002 | Beliebige RapidAPI-Response ohne providerspezifische Deserialisierung vollständig an OpenAI geben | **validiert**; vermeidet unwartbare Response-Platzhalter und bindet LMAA nicht an ein fremdes Schema | **erfüllt**; Status, Content-Type, UTF-8 und Größenlimit werden geprüft; der vollständige Body bleibt unverändert in `rawContent` und wird als `UNTRUSTED_RAPIDAPI_RAW_RESPONSE` promptseitig abgegrenzt. Raw-Treue, Chunking, leere/zu große/falsche Responses und fehlender Retry sind getestet; realer Defaultanbieter → Raw-Block → `gpt-5.6-sol` → persistiertes Briefing ist auf dem Release bestanden | Provideränderungen weiter mit synthetischen Fixtures absichern |
| FAL-003 | cURL-Import darf niemals Shellcode ausführen oder den Key im Profil speichern | **validiert**; Dashboard-Komfort ohne Command-Injection oder Secret-Duplikation | **erfüllt**; nur GET/POST, URL, begrenzte Header und Body-Optionen werden tokenisiert; Pipes, Redirects, Verkettung und unbekannte Optionen werden verworfen. Ein literal enthaltener RapidAPI-Key wird extrahiert, im Profil durch `{{rapidapi_key}}` ersetzt und von der UI getrennt an den verschlüsselten Secret-Store übergeben; Profil-DataStore und UI wurden isoliert auf Android 13 geprüft | Regression mit synthetischen Werten beibehalten |
| MET-001 | Titel, Kanalname und Thumbnail schlüssellos über 3-stufigen Metadaten-Fallback plus Tap-to-Edit | **validiert**; schützt gegen `OEMBED_HTTP_401/403` ohne Zusatz-Key, ohne Extra-Requests und ohne LLM-Titelraten und erlaubt manuelle Korrektur | **erfüllt**; (1) YouTube oEmbed primär, (2) bei `401`/`403` `video_title`/`video_author` aus dem lokal ohnehin geladenen Innertube-`playerResponse` (`lmaa_transcript.py`, 0 Extra-Requests, isoliert & sanitisiert), (3) Graceful Degradation `YouTube-Video (?v=<videoId>)` + leerer Kanal `""`; Überschreibschutz `upsertVideoPreservingMetadata` in `LmaaDatabase`, saubere Leer-Kanal-Formatierung, Tap-to-Edit im Detail-View (`updateVideoTitle`/`updateVideoChannel`, Live-Sync über Detail/History/Suche/Export, `lmaa-o3w`/`lmaa-8jz`) sowie platzneutrale Home-Vorschau (`VideoPreviewLoader`, `lmaa-fwx`). MockWebServer-, Pipeline-, Repository-, Python-Bridge- und S12+-Instrumentierungstests bestanden; weitere Felder bleiben nullable | bei YouTube-Innertube-/oEmbed-Änderungen regressieren |
| AIG-001 | Briefing mit exakt `gpt-5.6-sol`, ohne Modellfallback | **validiert**; Modell und Responses-Endpunkt existieren und wurden praktisch erreicht | **erfüllt**; kurzer und umfangreicher direkter Android-Pfad mit `store=false`, leerer Toolliste, Map-Reduce, allen Pflichtüberschriften, Zeitmarken und Inline-Code bestanden | weitere repräsentative Inhalte fortlaufend evaluieren |
| SEC-001 | Persönliches BYOK; kein Secret in APK, Git, Logs oder Backup | **bedingt validiert**; Proto DataStore + Tink AEAD mit Android-Keystore-geschütztem Keyset erfüllt das lokale Bedrohungsmodell, direkter Client-Key bleibt ein Restrisiko | **erfüllt**; Ciphertext-/Keystore-Instrumentierung für OpenAI und RapidAPI, No-Backup-Regeln, Kaltstart, eigene Settings-View, `****`, leeres Ersetzen sowie APK-/Git-Scan bestanden | Restrisiko bleibt akzeptierte persönliche Sideload-Ausnahme |
| DAT-001 | Historie, Snapshots, Chats und Analyseaufträge lokal in Room | **validiert** | **erfüllt**; Room 2.8.4, exportiertes **Schema 4**, validierte **Migrationen `1→4` und `3→4`** (inkl. `chat_messages` mit FK-Cascade und `python android/scripts/check-migration.py`), normalisierte Daten, Überschreibschutz `upsertVideoPreservingMetadata`, `updateVideoTitle`/`updateVideoChannel`, persistente Jobs, Stil-Snapshots, getrennte immutable Briefings, gezielte Löschung und Reopen-Smokes bestanden | jede folgende Schemaänderung mit Migration und Migrationstest |
| UI-001 | Sicheres, langes Markdown einschließlich Code und Tabellen | **validiert** | **erfüllt**; Parsertests (inkl. Pipe-Tabellen mit Spaltenausrichtung und horizontalem Scroll) und Zielgerät-Smokes bestanden | Regressionstests fortführen |
| UX-001 | Linkprüfung, Transkript und Briefing sind eine Nutzeraktion; parallele Shares & Fokus-Schutz | **validiert**; entspricht dem täglichen „informiert statt ansehen“-Workflow auch bei mehreren parallelen YouTube-Shares | **erfüllt**; Direkteingabe mit Analyse-Button, „In YouTube öffnen“-`trailingIcon`, platzneutraler `0 dp`-Titel-/Kanal-Vorschau (`VideoPreviewLoader`, `lmaa-fwx`) und KISS-Laufend-Hinweis (`lmaa-ncx`); `ACTION_SEND` nutzt `singleTask`, `PendingShareQueue`, `PendingDuplicateQueue` und `AnalysisAutoOpenPolicy` (kein Übersteuern eines gelesenen Briefings, `lmaa-atw`); Room/WorkManager stellen laufende Aufträge nach Prozessabbruch wieder her | manuelle S7+-Restnachweise (`lmaa-x59`) abschließen |
| UX-002 | Vor versehentlicher Neuerstellung auf vorhandenes Briefing hinweisen | **validiert**; vermeidet unnötige OpenAI-Kosten und doppelte Historieneinträge, lässt bewusste Neuerstellung zu | **erfüllt**; kanonische URL sucht das neueste Briefing, Dialog zeigt Titel/Datum antippbar und bietet „Neu erstellen“ (bei parallelen Shares geordnet über `PendingDuplicateQueue`, `lmaa-atw`); Zielgerätetest wählte bei mehreren Einträgen korrekt den neuesten | in Regression beibehalten |
| UI-002 | Briefing erscheint in einem eigenen View | **validiert** | **erfüllt**; eigener Detail-View mit System-Zurück, kompaktem Porträt-Header (`FlowRow`-Icon-Aktionen mit `48 dp`-Touch-Targets & Tooltips, `lmaa-frk`), Kurz-URL `?v=<videoId>` (`lmaa-m2f`), Tap-to-Edit für Titel/Kanal (`lmaa-8jz`), Video, Kopieren, Teilen, Briefing-Chat und kleinem Löschen-Button mit „Löschen?“-Bestätigung; Hoch-/Querformat, getrennte Scrollbereiche, Dark Mode und 150-%-Schrift live geprüft | in Regression beibehalten |
| UI-003 | Eigenständiges, angenehmes App-Icon und professionelles helles Farbsystem aus dem Referenzfoto | **validiert**; verbessert Auffindbarkeit und visuelle Kohärenz ohne den sachlichen Workflow zu dominieren | **erfüllt**; maskensicheres Adaptive Icon, Android-13-Monochromvariante und kontrastierte Material-3-Light-/Dark-Rollen implementiert; Light Theme und rund maskiertes Icon auf dem Galaxy Tab visuell geprüft | manuelle Langzeitbewertung im täglichen Workflow |
| HIS-001 | Nutzer kann einzelne Briefings gezielt löschen und suchen | **validiert**; doppelte oder unerwünschte persönliche Ergebnisse müssen auffindbar und entfernbar sein | **erfüllt**; Live-Suche filtert sofort nach Titel, Kanal **und** Video-ID / `?v=<videoId>` (`lmaa-m2f`); Links-Swipe legt ausschließlich am betroffenen Listeneintrag die Aktion frei, Detail verlangt Bestätigung; Transkript/Video werden nur bei Verwaisung und Chatnachrichten per FK-Cascade mitbereinigt, Repository-Reopen-Test und reale Testdatenbereinigung bestanden | Accessibility-/Gesture-Regression beibehalten |
| STY-001 | Stil-CRUD, aktiver Stil, Standardschutz und unveränderliche Snapshots | **validiert**; ermöglicht konfigurierbare Briefings ohne rückwirkende Veränderung | **erfüllt**; eingeführt in Schema 3 und unverändert bis **Schema 4** migriert (Migrationen `1→4` & `3→4`), CRUD-/Schutz-/Duplikatnamen-Tests, Auftragssnapshot nach Reopen und realer `M3-Test`-Briefinglauf mit Kotlin-Codeblock bestanden; anschließend sauber auf `Standard` zurückgesetzt | Stiltreue-Evals fortlaufend prüfen |
| STY-002 | Benutzerdefinierte Stile bestimmen Inhalt, Struktur und Ausgabeformat ohne globale Pflichtgliederung | **validiert**; Quellenkritik, Unsicherheiten, Zeitmarken, Markdown und Standardüberschriften sind redaktionelle Präferenzen und gehören in den geschützten Default-Stil, nicht in den unveränderlichen Systemprompt | **erfüllt**; Final- und Map-Prompt enthalten nur Datenabgrenzung/Providergrenzen plus den aktiven Stil, erhalten dessen Zeilenumbrüche und erzwingen keine Überschriften. Der vollständige bisherige Vertrag liegt in `Standard`; nur dessen aktuelle Definition wird synchronisiert, historische Snapshots bleiben unverändert. Ein realer Zielgerätelauf mit `gpt-5.6-sol` erzeugte gemäß Custom-Stil exakt einen kurzen Satz ohne Überschrift, Liste, Zeitmarke oder Markdown-Struktur; Testdaten wurden entfernt und `Standard` reaktiviert | freie Stilstruktur in OpenAI-Evals fortlaufend regressieren |
| EXP-001 | Copy/Share enthalten Kontext und Briefing | **validiert**; exportiertes Markdown muss außerhalb der App zuordenbar sein | **erfüllt**; beide Aktionen verwenden dieselbe getestete Exportfunktion mit Titel, Kanalname (sauber ausgeblendet bei leerem Kanal nach `lmaa-o3w`), kanonischer URL und vollständigem Markdown | in Regression beibehalten |
| INT-001 | LMAA ist installiertes `ACTION_SEND`-/`text/plain`-Ziel für YouTube; die bevorzugte Samsung-Sharesheet-Position bleibt Nutzer-/Systemkonfiguration | **validiert**; der App-Vertrag und die von One UI verwaltete Rangfolge sind getrennte Verantwortlichkeiten. Ein künstlicher Direct-Share-Kontakt ohne Kommunikationshistorie passt fachlich nicht zu LMAA | **erfüllt**; gemergtes Release-Manifest (`launchMode="singleTask"`) und Laufzeit akzeptieren ausschließlich `ACTION_SEND` mit `text/plain`. JVM-Test, Lint, signierter Build und isolierter PackageManager-Test bestehen; die installierte Release-App löst positiv für `text/plain` und negativ für `text/html`, Bilder sowie `ACTION_VIEW` auf. Der erfolglose Direct-Share-Shortcut ist entfernt und der System-Shortcut-Store leer. Der Nutzer hat LMAA anschließend über Samsung Good Lock erfolgreich neben Quick Share, Telegram und Outlook angeheftet | Exakten Manifest-/Resolververtrag in der Regression beibehalten; Sharesheet-Favorit bleibt Nutzerkonfiguration |
| TST-001 | Tests dürfen tägliche BYOK-/Historiedaten nicht zerstören | **validiert**; persönliche App-Daten sind produktive Stakeholderdaten | **erfüllt**; Default-Testvariante `instrumented` nutzt `de.lmaa.app.testbed`. Aktuell **32 isolierte Gerätetests** auf dem Galaxy Tab S12+ (Android 17) sowie 18 isolierte Tests auf dem S7+ (Android 13, Stand 2026-11-08) bestanden; Testbed-Pakete bleiben strikt getrennt von `de.lmaa.app`. Der Live-BYOK-Test ist standardmäßig durch eine explizite Annahme gesperrt | Isolation in CI und bei künftigen Gerätetests beibehalten |
| RES-001 | Laufende Analyse übersteht Activity-/Prozessneustart ohne doppeltes Briefing (auch bei parallelen Aufträgen) | **validiert**; umfangreiche Modellläufe dürfen nicht an eine sichtbare Activity gekoppelt sein | **erfüllt**; persistenter Room-Job, per-Job `BriefingAnalysisWorker` mit eindeutigem Job-Namen (`ExistingWorkPolicy.KEEP`), best-effort Foreground-Ausführung gegen Android-12+ `ForegroundServiceStartNotAllowedException` und atomare Ergebnistransaktion (`lmaa-atw`); Force-Stop in `BRIEFING` wurde zu exakt einem neuen Eintrag fortgesetzt | Reboot-/Doze-Regression beibehalten |
| COST-001 | Kein eigener Server; RapidAPI meist innerhalb Basic/Free | **validiert**; eigener Server entfällt, RapidAPI bleibt Ausnahme | **erfüllt**; Hauptpfad und semantischer Short-Fehler benötigen keinen Server und keinen RapidAPI-Aufruf; Adapter hat keinen automatischen Retry; lokaler Zähler steht nach zwei M4-Live-Smokes bei 5 Versuchen/5 Erfolgen und kennzeichnet `/100` ausdrücklich nur als Basic-Hinweis | Dashboard-Abgleich bleibt Nutzeraufgabe |
| REL-001 | Reproduzierbar signierte, installierbare persönliche APK | **validiert**; stabile Signatur ist für künftige datenbewahrende Updates der persönlichen Sideload-App erforderlich | **erfüllt**; ignorierter RSA-4096-Keystore und Signing-Konfiguration, versionierte Vorlage/Erzeugungshilfe sowie `verifyReleaseSigning`; v2-Signatur, Secret-Scan, bewusster Clean-Cutover, Installation und Kaltstart auf dem Zieltablet bestanden. Ein anschließendes `adb install -r` mit demselben Key bewahrte die App-Daten | Keystore und `signing.properties` gemeinsam extern sichern |

## Machbarkeitsprüfung des lokalen Transkriptpfads

### Passende Randbedingungen

- Chaquopy 17.0 unterstützt Android Gradle Plugin 7.3 bis 9.2 und minSdk 24.
  Das Projekt verwendet AGP 9.2.1 und minSdk 26.
- Chaquopy 17 bietet Python 3.10 bis 3.14. Python 3.10 ist bereits für den
  Desktop-Referenzprototyp verwendet und unterstützt 64-Bit-Android-ABIs.
- Das Zielgerät ist ARM64; zunächst genügt `arm64-v8a`.
- `youtube-transcript-api==1.2.4` unterstützt Python 3.8 bis kleiner 3.15. Die
  installierte Distribution enthält keine nativen `.so`, `.pyd` oder `.dll` und
  hängt nur von `requests` sowie `defusedxml` ab.
- Chaquopy kann reine Python-Pakete über seinen Pip-Block in die App einbauen.

### Verifizierte Befunde und Restpunkte

- Chaquopy installiert die vollständig gepinnten Python-Abhängigkeiten und
  reproduziert den Build anschließend offline.
- TLS/CA- und HTTP-Verhalten von `requests` funktioniert auf dem Galaxy Tab.
- Der undokumentierte YouTube-Webclient-Abruf lieferte über die Geräte-IP
  manuelle und automatisch erzeugte deutsche/englische Transkripte.
- Ein langes Transkript mit 7.311 Segmenten und 210.682 Zeichen überquerte die
  Python/Kotlin-Bridge erfolgreich; die Debug-APK ist rund 27,8 MB groß.
- Shorts mit und ohne Captions sowie die Prozesswiederaufnahme während der
  Briefingphase sind explizit verifiziert. Detaillierte Laufzeit-/
  Speichermessung bleibt offen.

## Zielkonflikt: serverloser MVP und OpenAI-Key

Die OpenAI-Dokumentation verlangt, API-Keys nicht in Browsern oder Apps
offenzulegen und empfiehlt serverseitige Secret-Verwahrung. Gleichzeitig schließt
LOC-001 einen eigenen Server aus. Beide Forderungen sind in strenger Form nicht
gleichzeitig erfüllbar.

Für den persönlichen Sideload-MVP wird der Konflikt so begrenzt:

1. BYOK: Der Key wird nicht eingebaut, sondern vom einzigen Nutzer eingegeben.
2. Nur mit Tink AEAD verschlüsselter Ciphertext wird in Proto DataStore
   persistiert; das Tink-Keyset wird durch einen nicht exportierbaren Schlüssel
   im Android Keystore geschützt.
3. Key-Ciphertext und App-Daten sind von Cloud- und Device-to-Device-Backups
   ausgeschlossen.
4. Der OpenAI-Projektkey besitzt ein hartes Spend-Limit und wird bei Verlust oder
   Auffälligkeiten rotiert.
5. Der Klartext wird nur für den HTTPS-Authorization-Header kurzzeitig im
   App-Prozess materialisiert und nie geloggt.
6. Nach dem Speichern zeigt die UI konstant `****`; sie lädt den gespeicherten
   Klartext nicht zurück und verrät weder Präfix noch Länge.
7. Die App bleibt persönlicher Sideload. Vor Weitergabe an andere Personen wird
   diese Ausnahme neu validiert.

Bewertung: **funktional validierbar, sicherheitstechnisch nur bedingt validiert**.
Android Keystore reduziert Risiken, beseitigt aber nicht die grundsätzliche
Client-Key-Abweichung von der OpenAI-Empfehlung.

Zusätzlicher Befund: `EncryptedSharedPreferences` und `MasterKey` sind seit
AndroidX Security Crypto 1.1.0 deprecated. Sie wurden daher ebenso wie
unverschlüsselte `SharedPreferences` als Zielarchitektur verworfen. Gewählt ist
Proto DataStore + Tink AEAD mit Android-Keystore-geschütztem Keyset.

Das offizielle AndroidX-Modul `datastore-tink` ist derzeit Alpha. Der Spike hat
deshalb stabiles Proto DataStore 1.2.1 mit eigenem Tink-1.23-AEAD-Serializer
gewählt. Das verschlüsselte Tink-Keyset liegt im No-Backup-Bereich und wird durch
einen nicht exportierbaren Android-Keystore-AES-GCM-Schlüssel geschützt. Der
Instrumentierungstest belegt den Roundtrip, fehlenden Klartext im Dateibytestrom
und atomisches Löschen; ein Kaltstart-Smoke belegt die persistente `****`-Maske.

## Verification-Plan für M0

1. **Erfüllt:** Chaquopy/Python und exakt gepinnte Transcript-Abhängigkeiten
   bauen online und offline.
2. **Erfüllt:** Drei synthetische Python-Bridge-Tests prüfen Normalisierung,
   Vorvalidierung und Sprachcodefilter; reale Geräte-Smokes prüfen die
   Python/Kotlin-Grenze.
3. **Erfüllt:** Geräte-Smokes rufen manuelle/automatische, deutsche/englische,
   kurze und lange Transkripte primär lokal ab; ein expliziter Short wurde
   kontrolliert als `TRANSCRIPTS_DISABLED` klassifiziert.
4. **Erfüllt:** MockWebServer erzwingt jeden zulässigen und unzulässigen
   Fallbackfall und zählt ausgehende RapidAPI-Requests.
5. **Erfüllt:** Direkter oEmbed- und OpenAI-Pfad läuft auf dem Tablet; OpenAI
   antwortete mit exakt `gpt-5.6-sol` und allen Pflichtüberschriften.
6. **Erfüllt:** Netzwerkprüfung zeigt ausschließlich erwartete Providerhosts und keinen
   LMAA-eigenen Server.
7. **Erfüllt:** UI-Test prüft nach dem Speichern ausschließlich `****`, ein leeres
   Ersetzungsfeld und atomisches Löschen ohne Klartextwiederanzeige.
8. **Erfüllt und fortlaufend:** APK-, Git- und Log-Scan findet weder lokalen Testkey noch bekannte
   Key-Präfixe; Backupregeln schließen Secret-/Room-Dateien aus.
9. **Erfüllt:** App-Neustart erhält fertige Briefings lokal; Room und
   WorkManager nehmen einen laufenden Auftrag nach Prozessabbruch wieder auf,
   ohne einen doppelten Historieneintrag zu erzeugen.

## Historische Abweichung

Die ursprüngliche Planung entschied sich wegen der Python-Bibliothek für
FastAPI. Dadurch wurden Hosting, Server-Contracts und RapidAPI-Weiterleitung
ausgebaut, während der entscheidende Chaquopy-Gerätespike ausblieb. Der damalige
Prototyp verifiziert LOC-001 oder TRN-001 nicht; die aktuelle Android-
Implementierung erfüllt inzwischen TRN-001 und den Transcript-Anteil von
LOC-001.

Der Backend-Prototyp darf deshalb nur als Testreferenz verwendet werden. Neue
Produktlogik wird zuerst in Android implementiert; keine Funktion darf einen
LMAA-Backend-Host voraussetzen.

## Quellen

- [Chaquopy 17 – Android/Gradle/Python/Pip](https://chaquo.com/chaquopy/doc/current/android.html)
- [Chaquopy – Versionsmatrix](https://chaquo.com/chaquopy/doc/current/versions.html)
- [youtube-transcript-api](https://github.com/jdepoix/youtube-transcript-api)
- [OpenAI API – Authentifizierung](https://developers.openai.com/api/reference/overview)
- [OpenAI – gpt-5.6-sol](https://developers.openai.com/api/docs/models/gpt-5.6-sol)
- [Android Keystore](https://developer.android.com/privacy-and-security/keystore)
- [Android – EncryptedSharedPreferences (deprecated)](https://developer.android.com/reference/androidx/security/crypto/EncryptedSharedPreferences)
- [Android – Security Checklist: Keystore und Tink](https://developer.android.com/privacy-and-security/security-tips)
- [AndroidX DataStore – Tink-Verschlüsselungsmodul](https://developer.android.com/jetpack/androidx/releases/datastore)
- [Android – Backup-Sicherheit](https://developer.android.com/privacy-and-security/risks/backup-best-practices)


## Websuche im Briefing-Chat

Der Chat darf für aktuelle oder ausdrücklich recherchierte Fragen `web_search` verwenden. Zitate sind als sichtbare HTTPS-Links an der Antwort zu speichern und beim Verlaufstransfer mitzunehmen. Die Briefing-Pipeline erzeugt ihre Ausgabe weiter ohne Websuche.

## Ergänzung 2026-11-08 – gezielte Fragen, Chat, Migration und Regressionen

| ID | Anforderung | Nachweis in dieser Änderung | Noch offen |
|---|---|---|---|
| FOC-001 | Zusätzliche Anweisung vor Modellstart; späte normale Ergebnisse bleiben erhalten | Atomare SQL-Statusgrenze, Stil-Snapshot mit Frage, kompilierter Instrumentierungstest | Frühe/späte Bedienung und Recreation auf Android 13/Samsung |
| CHAT-001 | Persistenter Chat pro Briefing, keine Zusammenfassung | Room-Schema 4 mit FK-Cascade; WorkManager; JVM-Tests für vollständige Quelle, neueste Nachrichten, übergroßen Kontext | Geräte-UI, Kaltstart und reale Modellantwort |
| MIG-001 | Accountloser App↔Extension↔Gerät-Transfer | Android-Gerätetest für Wiederimport, neue Nachrichten und Rollback bei abweichender Sprache oder abweichendem Anbieter. Importzähler im Browsertest geprüft. App → App, Extension → App und App → Extension vom Nutzer bestätigt. | Bei Änderungen am Archivformat erneut prüfen |
| DAT-002 | Datenbewahrende Migration 3→4 | SQL-Vertrag und isolierte Room-Gerätetests 1→4 und 3→4 bestanden. Auf dem S7+ waren nach dem Update von 0.1.0 alle acht vorab sichtbaren Historieneinträge wieder sichtbar. Ein bestehendes Briefing ließ sich öffnen. | Bei der nächsten Schemaänderung erneut prüfen |
| INT-002 | Rückkehr zur App verarbeitet alten Share nicht erneut | Launch-Intent geleert, History-Flag ignoriert, pending Share im SavedInstanceState; zusätzlicher JVM-Vertrag bestanden | Samsung-Recents-/Prozess-Recreation-Smoke |
| STY-003 | Aktiven Stil auch vor erster UI-Flow-Emission verwenden | Direkter DB-Lesezugriff; Test für Auswahl ohne Flow-Collector kompiliert; bestehende Prompt-/Map-Tests bestanden | Geräte-Kaltstart mit aktivem Custom-Stil |

Die signierte App 0.3.0 wurde am 2026-11-08 auf S7+ und S12+ über die bestehende Installation aktualisiert. Der damalige Such- und Importstand bestand Android-Build und Lint, 18 isolierte Tests auf dem S7+ sowie 22 Extension-Tests und den Browsertest. Auf beiden Tablets war das Suchfeld sichtbar, in der Extension bestätigte der Nutzer das Filtern und Zurücksetzen der Liste.

## Ergänzung 2026-11-21 bis 2026-12-01 – Parallele Shares, Metadaten-Fallback und UX-Härtung

- **Umgesetzter Android-Stand (`676e990`, 0 neue Produkt-Dependencies, Room-Schema bleibt Version 4):**
  - `lmaa-atw`: `launchMode="singleTask"`, `PendingShareQueue`, `PendingDuplicateQueue`, `AnalysisAutoOpenPolicy` (Fokus-Schutz), per-Job `BriefingAnalysisWorker` (`ExistingWorkPolicy.KEEP`, best-effort Foreground-Service gegen Android-12+ `ForegroundServiceStartNotAllowedException`).
  - `lmaa-ncx`: KISS-Laufend-Hinweisbanner, wenn für die aktuell eingegebene URL bereits eine Analyse läuft (ohne Zwangs-Leeren des Feldes).
  - `lmaa-m2f`: Kurz-URL `?v=<videoId>` in History-Karten, Detail-Metazeile und Live-Suche (filtert nach Titel, Kanal **und** Video-ID / `?v=<videoId>`).
  - `lmaa-frk`: Kompakter Porträt-Detail-Header mit `FlowRow`-Icon-Aktionen (`48 dp`-Touch-Targets + Tooltips).
  - `lmaa-o3w`: 3-stufiger Metadaten-Fallback gegen `OEMBED_HTTP_401/403` (oEmbed primär → Innertube-`playerResponse` `video_title`/`video_author` aus `lmaa_transcript.py` mit 0 Extra-Requests → Graceful Degradation `YouTube-Video (?v=<videoId>)` + leerer Kanal `""`), `upsertVideoPreservingMetadata` in `LmaaDatabase` und saubere Leer-Kanal-Formatierung.
  - `lmaa-8jz`: Tap-to-Edit für Titel und Kanal (bzw. „Kanal hinzufügen“) im Detail-View mit Modal (OK/Abbrechen), sofortigem Room-Update (`updateVideoTitle`/`updateVideoChannel`) und Live-Sync über Detail, History, Suche und Export.
  - `lmaa-fwx`: Home-URL-Feld „In YouTube öffnen“-`trailingIcon` + `0 dp` vertikale Mehrhöhe durch einzeilige asynchrone Titel-/Kanal-Vorschau im Feld-Label (`VideoPreviewLoader`: Instant-Hit aus Room-History → `250 ms`-Debounce + 64er-LRU-Cache gegen oEmbed mit stiller Fehlerbehandlung).
- **Verifizierter Test- & Rollout-Stand (2026-12-01):**
  - **139** Android-JVM-Tests bestanden.
  - **59** Python-Tests bestanden (Gesamtlauf inkl. `android/app/src/test/python` in CI).
  - **32** isolierte Gerätetests auf dem Galaxy Tab S12+ (Android 17, `de.lmaa.app.testbed`) bestanden.
  - **53** Extension-Node-Tests (`LMAA-Extension` @ `8294c29`, aktueller Doku-/Architektur-Sync `fa95251`) bestanden + manuelle Chrome-Abnahme.
  - Signiertes Release-Update (`676e990`) datenbewahrend auf Galaxy Tab S12+ (Android 17) und Galaxy Tab S7+ 5G (Android 13) installiert.
- **Ehrlich offene Restpunkte:**
  - `lmaa-x59`: Die vier manuellen S7+-Restnachweise aus der Tabelle vom 2026-11-08 (`FOC-001` frühe/späte Bedienung & Recreation, `CHAT-001` Geräte-UI/Kaltstart/reale Modellantwort, `INT-002` Samsung-Recents-/Prozess-Recreation-Smoke, `STY-003` Geräte-Kaltstart mit aktivem Custom-Stil) stehen weiterhin aus.
  - `lmaa-q9f`: Detaillierte Chaquopy-Kaltstart- und Speichermessung auf dem Tablet steht weiterhin aus.
  - `lmaa-avw`: Externes Wiederherstellungs-Backup von Release-Keystore und `signing.properties`.
