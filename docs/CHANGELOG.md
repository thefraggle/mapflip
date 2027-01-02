## 1.5.12
- Schnellere Kaltstarts & Direkt-Weiterleitungen: Vorkompilierte ART-Baseline- und Startup-Profile für die Hauptansicht sowie den Link-Hotpath eingebunden
- Zuverlässigere Link-Einstellungen: Einrichtungs-Hilfe und Schnelleinstellungs-Kachel nutzen eine gemeinsame Intent-Kette mit automatischem Fallback auf herstellerspezifischen Android-Oberflächen sowie vereinheitlichte Statusprüfung
- Reproduzierbare Builds & Lieferkettensicherheit: Deterministisches Gradle-Dependency-Locking aktiviert und Store-Metadaten aktualisiert

## 1.5.11
- Mapy-Kurzlink- & Fallback-Schutz: Fremde Kurzlinks (Google Maps, Apple Maps) werden bei Ziel-App Mapy.cz nun zuverlässig vorab aufgelöst bzw. sauber im Standard-Browser geöffnet statt ungeprüft an Mapy übergeben
- Mapy-2-Punkt-Routen: Start- und Zielkoordinaten ohne Zwischenstopps werden für `mapy.cz/route` nun korrekt in `lon,lat`-Reihenfolge konvertiert

## 1.5.10
- Mapy-Routen & Zwischenstopps: Dekodiert kodierte Mapy-Routen (`rc=`) samt Fortbewegungsart (`mrp`/`rp_c`) und übergibt Zwischenstopps an Google Maps, Vela, HERE WeGo, Yandex Maps und Mapy.cz
- Mapy-Place-ID-Auflösung: Löst `mapy.com`-/`mapy.cz`-Ortslinks (`?source=...&id=...`) und POI-Kurzlinks per HTTPS in exakte Koordinaten und Ortsnamen auf
- Strikte Offline-Variante: Die `rc=`-Routen- und Zwischenstopp-Dekodierung läuft im FOSS-Build zu 100 % offline ohne `INTERNET`-Berechtigung (inspiriert von @brozkeff)

## 1.5.9
- Erweiterte Kurzlink-Auflösung: Opake Teilen-Links von Apple Maps (`maps.apple/p/...`, `/place`) und Mapy (`mapy.cz/s/...`, `mapy.com/s/...`) werden nun analog zu Google-Kurzlinks asynchron und strikt ökosystem-isoliert per HTTPS in Koordinaten oder Ortsziele aufgelöst
- OpenStreetMap- & Apple-Maps-Parser: Unterstützt `#map=...&layers=...`-Fragmente, klassische `?lat=&lon=`- und `?marker=`-Links von OpenStreetMap sowie `?sll=`-Koordinaten von Apple Maps
- Strikte Offline-Variante: Im FOSS-Build bleibt der Kurzlink-Resolver ein reiner Offline-Stub ohne `INTERNET`-Berechtigung

## 1.5.8
- Google-Maps-Kurzlinks für Drittanbieter-Apps (Play-Flavor): Opake Share-Links (`maps.app.goo.gl/...`, `goo.gl/maps/...`) werden im `play`-Build bei Bedarf asynchron über HTTPS-Redirects aufgelöst, sodass Waze, Organic Maps, OsmAnd & Co. direkt Koordinaten oder Ortsnamen erhalten (Danke an @wewark, PR #29)
- Strikte FOSS-Trennung & Performance: Im `foss`-Flavor bleibt der Resolver ein Offline-Stub ohne `INTERNET`-Berechtigung; im `play`-Flavor blockiert die Auflösung nicht den Main-Thread und bricht per Early-Exit ab, sobald der `Location`-Header ein Ziel enthält

## 1.5.7
- Spracherweiterung auf 26 Sprachen: Neu unterstützt werden Tschechisch, Slowakisch, Finnisch, Ukrainisch, Ungarisch und Griechisch (inkl. nativer Android-Systemsprachauswahl)
- Erweiterte Testabdeckung: Zusätzliche Format-String-, Untertitel- und Registry-Tests für alle 26 unterstützten Sprachen

## 1.5.6
- Zuverlässigere Share-Sheet-Erkennung: Verarbeitet nun auch formatierte `CharSequence`-Texte (`SpannableString`) sowie URI-/Text-Einträge aus `ClipData`
- Erweiterte Link- & Domain-Unterstützung: Unterstützt neue Apple-Maps-Kurzlinks (`maps.apple`, `beta.maps.apple.com`), lokalisierte Waze-Live-Map-Links (`/<locale>/live-map`), `www.here.com`, `maps.yandex.*` sowie `en.mapy.cz`/`de.mapy.cz` bei strikter Host-Prüfung
- Sauberes Short-Link-Fallback: Nicht auflösbare Kurzlinks anderer Dienste werden direkt im Standard-Browser geöffnet statt als URL-Suchtext an Ziel-Apps übergeben; präzisere Fehler- und Erfolgs-Telemetrie

## 1.5.5
- Schnellere & einheitliche Link-Analyse: `UniversalMapParser.resolve()` bündelt URL-Extraktion, Diensterkennung und Parsing in einem einzigen Durchlauf
- Modernes Edge-to-Edge-Theming: Veraltete XML-Attribute für Status- und Navigationsleiste entfernt (vollständig über `enableEdgeToEdge()` gesteuert)
- Sicherheits- & Manifest-Härtung: Strengere Network-Security-Konfiguration und deaktiviertes Backup im `:baselineprofile`-Modul sowie dokumentierte Export-Grenzen

## 1.5.4
- Zuverlässigere Zwischenablage-Erkennung: Auslesen der Zwischenablage zusätzlich bei Window-Fokus (behebt Android-10+-Timing-Probleme beim App-Wechsel) sowie Fallback auf URI- und HTML-ClipData-Einträge
- Erweiterte Google-Maps-Erkennung: Akzeptiert kopierte Google-Maps-Links auch ohne vorangestelltes `https://`-Schema
- Besserer Link-Tester: Kurzes Toast-Feedback, wenn die Zwischenablage beim Einfügen leer oder nicht lesbar ist

## 1.5.3
- Erweiterte Koordinaten- & Link-Erkennung: Offline-Dekodierung von OpenStreetMap-Kurzlinks (`osm.org/go/...`), Unterstützung für Dezimalminuten (DM), leerzeichengetrennte Koordinaten und hochpräzise Koordinaten (>10 Nachkommastellen)
- Verbesserter Link-Tester: Zeigt den erkannten Kartendienst an und gibt einen klaren Hinweis, wenn ein Text keinen unterstützten Karten-Link enthält
- Fehlerhandling & Stabilität: Feedback-Toast bei fehlgeschlagenen Share-Sheet-Weiterleitungen, abgesicherte Quick-Settings-Tile-Intents, bereinigte Pausen- und Parser-Erkennung sowie erweiterte Format-String-Tests für alle 20 Sprachen

## 1.5.2
- Sicherheit & Datenschutz: Reduzierte Protokollierung bei abgelehnten Nicht-Web-URIs (nur noch Schema-Angabe) sowie gehärtete Release-Workflow-Konfiguration
- Dokumentation: Architektur- und Changelog-Dokumentation auf den aktuellen Stand gebracht

## 1.5.1
- Zuverlässigere Weiterleitung: Verbesserte Paket-Bindung für Mapy.cz-Kurzlinks und direkte Browser-Übergabe bei Web-Fallbacks
- Sauberere App-Auswahl: MapFlip wird im System-Auswahldialog konsequent ausgeblendet, um unnötige Rücksprünge zu vermeiden
- Interne Optimierungen: Vereinfachte Architektur, klarere Zuständigkeiten und erweiterte Testabdeckung

## 1.5.0
- Verbesserte Link-Erkennung: Zuverlässigeres Abfangen von HERE-Share-Links (`share.here.com`) und Google-Maps-Koordinaten ohne Nachkommastellen
- Stabilere Weiterleitung: Einheitliche App-Prüfung und intelligenter Fallback auch über das Zwischenablage-Banner und den Link-Tester
- Erhöhte Zuverlässigkeit: Präzisere Host-Validierung, robustere Plus-Code-Prüfung und bereinigte Zustandsverwaltung
- Performance-Optimierung: App-eigenes Baseline Profile (`:baselineprofile`) für schnelleren Kaltstart und sofortige Link-Weiterleitung
- Interne Optimierungen: Bessere Fehlerprotokollierung und Code-Bereinigung

## 1.4.4
- Verbesserte Weiterleitung: Optimierte Erkennung von Karten-Links, Routen und Zwischenzielen
- Präzisere Standorte: Zuverlässigere Verarbeitung von Adressen, Koordinaten und Kartenausschnitten
- Erhöhte Stabilität: Fehlerbehebungen und reibungslose Übergabe an bevorzugte Karten-Apps
- Feinschliff der Oberfläche: Bessere Bedienung und automatische Anpassung der Einstellungen

## 1.4.3
- Erhöhte Zuverlässigkeit: Zeit-Integritätsprüfung (Clock-Skew-Schutz) und sofortige synchrone Speicherung des Erstinstallations-Zeitstempels
- Verbesserte Repository-Hygiene: Neue Pull-Request-Vorlage und optimierte Workflow-Trigger
- Doku- & Sprach-Feinschliff: Aktualisierte Beitragsrichtlinien für 20 unterstützte Sprachen und regionale Varianten
- Allgemeine Optimierungen: Interne Stabilitätsverbesserungen und Code-Bereinigung

## 1.4.2
- Dynamische Untertitel-Anpassung: Zuverlässige Anzeige der gewählten Ziel-App im Untertitel für alle Sprachen (u. a. Japanisch, Chinesisch, Koreanisch, Arabisch, Russisch)
- Verbesserte Link-Erkennung: Konsistente Bereinigung von Satzzeichen und Klammer-Zusätzen über alle unterstützten Kartendienste
- Erhöhte Zuverlässigkeit: Verbesserte Parsing-Stabilität und Fehlerabsicherung für Mapy.cz- und Mapy.com-Links
- Interne Optimierungen: Bereinigte Build-Konfiguration und schnellere Paketauflösung

## 1.4.1
- Erweiterte Link-Erkennung: Bessere Unterstützung für Plus-Code-Weblinks (`plus.codes`), Waze-Kurzlinks (`ul.waze.com`) und Geo-URIs mit Ortsnamen
- Verbesserte Ziel-Übergabe: Zuverlässigere Erkennung installierter Karten-Varianten und optimierte Adress-Suche für Komoot
- Oberflächen- & Sprach-Feinschliff: Dynamischer Untertitel passend zur gewählten Ziel-App, erweiterte Zwischenablage-Erkennung und korrigierte Übersetzungen

## 1.4.0
- Verbesserte App-Auswahl: Die Liste der Navigations-Apps in den Einstellungen ist jetzt flüssig scrollbar und auf allen Bildschirmgrößen vollständig erreichbar
- Präzisere Weiterleitung: Zuverlässigere Prüfung von geteilten Texten sowie optimierte Übergabe an den Standard-Browser und Web-Fallbacks
- Bedienkomfort & Design: Verbesserte Tastaturnavigation (ESC), optimierte Klickflächen und vereinheitlichte Statusfarben

## 1.3.10
- Erhöhte Zuverlässigkeit: Verbesserte Hintergrundverarbeitung und noch stabilere Weiterleitung von Karten-Links
- Allgemeine Detailverbesserungen: Interne Optimierungen und Fehlerbehebungen für einen reibungslosen Ablauf

## 1.3.9
- Neue Ziel-App: Mapy.cz kann jetzt als bevorzugte Navigations-App ausgewählt werden
- Bessere Erkennung: Verbesserte Unterstützung für internationale Google-Maps-Links
- Erhöhte Zuverlässigkeit: Stabilere und sicherere Weiterleitung von geteilten Karten-Links
- Detailoptimierungen: Vollständige mehrsprachige Untertitel und Fehlerbehebungen

## 1.3.8
- Zuverlässigere Weiterleitung: Verbesserte Erkennung und noch stabilere Übergabe an deine bevorzugte Karten-App
- Schnellere Reaktion: Reibungslosere Abläufe und optimierte Hintergrundverarbeitung
- Allgemeine Verbesserungen: Fehlerbehebungen für eine noch flüssigere Nutzung

## 1.3.7
- Verbesserte Zuverlässigkeit: Präzisere Standorterkennung und optimierte Weiterleitung von Karten-Links
- Erweiterte Sprachunterstützung: Verbesserte Übersetzungen und regionale Sprachoptionen
- Stabilitätsoptimierungen: Fehlerbehebungen für eine noch flüssigere Nutzung

## 1.3.6
- Verbesserte Zuverlässigkeit: Optimierte Weiterleitung und Erkennung von Karten-Links im Hintergrund
- Stabilitätsverbesserungen: Fehlerbehebungen beim Verarbeiten von Standorten und Routen
- Detailoptimierungen: Flüssigere Benutzeroberfläche und allgemeine Performance-Verbesserungen

## 1.3.5
- Neuer Kartendienst: Unterstützung für Mapy.cz und Mapy.com Weblinks hinzugefügt
- Präzise Koordinaten: Standorte, Suchen und Routen aus Mapy werden direkt und offline verarbeitet
- Datenschutz garantiert: 100 % offline ohne Internetberechtigung

## 1.3.4
- Neue Navigations-Apps: Unterstützung für CoMaps und Vela hinzugefügt
- Verbesserte App-Auswahl: Installierte Navigations-Apps werden in den Einstellungen nun zuerst angezeigt
- Optimierte Weiterleitung: Zuverlässigere Erkennung und Formatierung von Navigationszielen

## 1.3.3
- Zuverlässigere Navigation: Verbesserte Übergabe von Standorten und Routen an externe Navigations-Apps
- Standortdetails erhalten: Ortsnamen bleiben auch bei ausgewählter Wegbeschreibung zuverlässig sichtbar
- Stabilitätsverbesserungen: Allgemein optimierte Verarbeitung von Karten-Links

## 1.3.2
- Verbesserte Lokalisierung: Vollständige Übersetzungen für alle 20 Sprachen und optimierte Erkennung norwegischer Systemsprachen
- Erhöhte Stabilität: Robuste Validierung von Geokoordinaten und sicheres Fallback bei beschädigten Karten-Links
- Detailverbesserungen: Zuverlässigeres Öffnen von Web-Fallbacks im Browser

## 1.3.1
- Aufgeräumte Benutzeroberfläche: Schnellere Ladezeiten und noch flüssigere Bedienung
- Verbesserte Zuverlässigkeit: Stabilere automatische Erkennung und Weiterleitung von geteilten Karten-Links
- Detailverbesserungen: Optimierte Erkennung der App-Version und allgemeine Fehlerbehebungen

## 1.3.0
- Freie Kartenauswahl: Unterstützung für 12 Navigations-Apps (u. a. Organic Maps, OsmAnd, Waze) sowie System-Auswahldialog
- Mehr Kartendienste: Liest Apple Maps, Google Maps, OpenStreetMap, Bing, DuckDuckGo, HERE WeGo, Yandex Maps, Geokoordinaten & Plus Codes
- Reisemodi: Behält Routen für Auto, Fußgänger, Fahrrad und ÖPNV bei
- Schritt-für-Schritt-Hilfe: Einfache Anleitung zur Link-Aktivierung auf Android 12+
- Systemintegration: Material You App-Icon & Quick Settings Tile

## 1.2.22
- Interaktive Setup-Hilfe: Eine Schritt-für-Schritt-Anleitung zeigt direkt, wie Weblinks nahtlos für deine Karten-App freigeschaltet werden
- Übersichtlicher Status: Die Startseite zeigt auf einen Blick, wie viele Weblinks bereits aktiv sind und ob noch Verknüpfungen fehlen
- Schnelle Alternativen: Praktische Tipps, um Karten-Links jederzeit auch ohne Einstellungen über das Teilen-Menü oder die Zwischenablage zu öffnen

## 1.2.21
- Neue Ziel-Apps: Unterstützt jetzt auch Sygic und Locus Map (inkl. Locus Map Pro)
- DuckDuckGo Maps: Erkennt Karten- und Routen-Links aus der DuckDuckGo-Suche
- Nahtlos im Alltag: Normale Internetsuchen bleiben unberührt und öffnen direkt im Browser
- Verbesserte Erkennung: Präzise Übergabe von Geokoordinaten und Zielen an Offline-Karten

## 1.2.20
- Neue Ziel-Apps: Unterstützt jetzt auch Magic Earth, Citymapper, Komoot und TomTom AmiGO
- Mehr Erkennung: Liest Google Maps Weblinks, direkte Geokoordinaten und Google Plus Codes
- Mobilität: Erkennt Fußwege, Fahrradrouten und ÖPNV automatisch
- Android 13+ Design: Modernes App-Icon (Themed Icon) und native Sprachauswahl pro App
- Zuverlässig: Schneller Hinweis bei Weiterleitung und automatische Hilfe, falls eine Karten-App deinstalliert wurde

## 1.2.19
- Rechtliches & Transparenz: Impressum neben Datenschutzerklärung im Footer verlinkt
- Lokalisierung: Vollständige Übersetzung für Impressum in allen 19 Sprachen
- Benutzeroberfläche: Aufgeräumtes Footer-Layout mit klaren Direktlinks

## 1.2.18
- Quick Settings: Tile zeigt fehlende Link-Einrichtung an und öffnet direkt die Einstellungen
- Zwischenablage: Falscherkennung von Web-Links behoben, Prüfung auf Kartendienste & Fehler-Feedback
- Pause-Modus: Nachtpausen vor 06:00 Uhr stoppen jetzt verlässlich am selben Morgen
- Qualität: Test-Suite auf 81 Tests erweitert (Zeitzonen-, Datums- & Sonderzeichen-Prüfung)

## 1.2.17
- UX: Status-Badges („Installiert“ / „Nicht installiert“) im Ziel-App-Auswahldialog
- Barrierefreiheit: Touch-Target für „Einfügen“-Button im Link-Tester auf 48 dp vergrößert
- GPS-Präzision: Koordinatenübergabe auf 6 Nachkommastellen (~11 cm) optimiert
- Kartendienste: HERE WeGo und Yandex Maps als Ziel-Apps sowie Multi-Karten-Parsing vereinheitlicht
- Open Source: GitHub Issue-Templates für Bug-Reports und Feature-Requests ergänzt

## 1.2.16
- Sicherheit & Open-Source-Hygiene: Telemetrie-Zugangsdaten (Aptabase Ingest-Key & Host) vollständig aus dem öffentlichen Quellcode entfernt und in sichere Build-Konfigurationen ausgelagert
- Robustheit & Stabilität: Automatischer No-Op-Fallback für Telemetrie bei fehlenden Konfigurationsdaten in Test- und Fork-Builds

## 1.2.15
- Stabilität & Crash-Schutz: Absicherung sämtlicher Zwischenablage-Zugriffe im Link-Tester gegen leere Daten und Sicherheitsbeschränkungen
- GPS-Präzision: Koordinatenübergabe auf 6 Nachkommastellen (~11 cm Genauigkeit) für exakte Zielnavigation optimiert
- Vollständige Lokalisierung: Aktions-Banner, Screenreader-Texte und Hinweismeldungen über alle 19 Sprachen vervollständigt
- Unsichtbare Weiterleitung: Schließanimationen für nahtlose Weiterleitung unterdrückt
- Parser-Härtung & Web-Fallback: Robusteres Parsing bei Sonderzeichen in Karten-URLs

## 1.2.14
- Stabilitäts-Fix: Behebt einen kritischen Start-Absturz bei abgelaufenen Pausenzeiten in den Einstellungen
- Fehlerbehandlung & Robustheit: System- und Zwischenablage-Zugriffe beim Start noch widerstandsfähiger gestaltet

## 1.2.13
- Automatische Zwischenablage-Erkennung: Erkennt kopierte Karten-Links beim App-Start sofort und bietet ein 1-Tap-Aktions-Banner zum direkten Öffnen in deiner Lieblings-Navigations-App
- Optimierte Benutzeroberfläche: Aufgeräumte Statusanzeige und verbesserte Übersicht im Pausen-Modus
- Feinschliff & Zuverlässigkeit: Präzisere Link-Verifizierung für aktuelle Android-Versionen und optimierte App-Reaktionszeiten

## 1.2.12
- Stabilität & Performance: Zuverlässigere Hintergrund-Verarbeitung und optimierte App-Reaktionszeiten
- Verbesserte Kompatibilität: Verfeinerte Weiterleitung für aktuelle Android-Versionen und Drittanbieter-Karten-Apps
- Feinschliff: Allgemeine Qualitätsverbesserungen und Bereinigungen unter der Haube

## 1.2.11
- Stabilität & Performance: Zuverlässigere Hintergrund-Verarbeitung und optimierte App-Reaktionszeiten
- Verbesserte Kompatibilität: Verfeinerte Weiterleitung für aktuelle Android-Versionen und Drittanbieter-Karten-Apps
- Feinschliff: Allgemeine Qualitätsverbesserungen und Bereinigungen unter der Haube

## 1.2.10
- Direktes Teilen: Links aus WhatsApp oder Browsern jetzt einfach über das Android-Teilen-Menü an MapFlip senden und sofort in deiner Lieblings-Karten-App öffnen
- Komfortabler Link-Tester: Automatisches Einfügen aus der Zwischenablage beim Öffnen sowie neue Buttons zum Teilen und schnellen Leeren
- Mehr Kartendienste: Unterstützt jetzt auch Links von HERE WeGo und Waze im Web sowie HERE WeGo und Yandex Maps als Ziel-Apps

## 1.2.9
- Link-Tester Zwischenablage: Konvertierte Ziel-Links können jetzt per Fingertipp oder über den neuen Button „Link kopieren“ direkt in die Zwischenablage kopiert werden
- Optimierte Bedienung: Direktes Teilen und Weiterleiten umgewandelter Karten-Links erleichtert
- Vollständige Übersetzungen für alle 20 unterstützten Sprachen

## 1.2.8
- Dynamischer Link-Tester: Test-Button passt seine Beschriftung jetzt automatisch an die gewählte Navigations-App an (z. B. „In Waze testen“, „In Organic Maps testen“, „In OsmAnd testen“)
- Zuverlässiger Intent-Fallback: Behebt ein Problem, bei dem das Öffnen von Links zu Drittanbieter-Karten (wie Waze oder OsmAnd) fälschlicherweise auf Google Maps zurückfiel
- Verbesserte Kompatibilität: Automatische Erkennung von Varianten installierter Karten-Apps (z. B. OsmAnd+)

## 1.2.7
- Freie Wahl der Navigations-App: Wähle in den Einstellungen deine bevorzugte Karten-App (z. B. Google Maps, Waze, Organic Maps, OsmAnd) oder lass dich jedes Mal fragen
- Mehr Kartendienste: Unterstützt neben Apple Maps jetzt auch Links von Bing Maps, OpenStreetMap und Yandex Maps
- Einheitliches Design: Aufgeräumte Einstellungen und aktualisierte Kurzanleitung

## 1.2.6
- Höhere Zuverlässigkeit: Verbesserte Übergabe von Koordinaten und Apple-ID-Standorten an Navigations-Apps
- Barrierefreiheit & Bedienung: Optimierte Sprachausgabe (TalkBack) und vergrößerte Touch-Flächen
- Architektur-Modernisierung: Reaktives Einstellungs- und Statusmanagement im Hintergrund

## 1.2.5
- Individuelles Erscheinungsbild: Wahl zwischen Systemeinstellung, Hell- und Dunkelmodus in den Einstellungen
- Aufgeräumterer Startbildschirm: Link-Tester lässt sich bei Bedarf ein- und ausklappen
- Verbesserte Übersicht: Einstellungen und Kurzanleitung noch verständlicher gestaltet
- Vollständige Übersetzungen für alle 20 unterstützten Sprachen

## 1.2.4
- Übersichtlicherer Startbildschirm: Wichtigste Status-Infos und Pause-Funktion auf einen Blick
- Neues Einstellungs- und Info-Menü: Schneller Zugriff auf Sprache, Hilfe, Datenschutz und Feedback
- Verbessertes Design: Harmonischere Farben und Kontraste im Hell- und Dunkelmodus

## 1.2.3
- Zuverlässigere Link-Erkennung: Erkennt jetzt noch mehr geteilte Apple-Karten-Links, Routen und Messenger-Nachrichten direkt
- Link-Tester & Zwischenablage: Apple-Maps-Links können jetzt direkt in der App eingefügt und sofort in Google Maps getestet werden
- 6 neue Sprachen: MapFlip spricht jetzt zusätzlich Koreanisch, Chinesisch (Vereinfacht & Traditionell), Arabisch, Russisch und Indonesisch (insgesamt 20 Sprachen)
- Spürbares Feedback: Dezente Vibrationen beim Tippen auf Tasten und Schalter

## 1.2.2
- Modernisierte Benutzeroberfläche: Premium-Typografie und Glassmorphism-Kartenrahmen hinzugefügt
- Verbesserte Animationen: Neuer pulsierender Radar-Status-Glow zeigt die App-Aktivität noch lebendiger an
- Responsive Darstellung: Optimiertes, zentriertes Layout für Tablets, Foldables und Querformat
- Dialog-Ergonomie: Dialoge und Sprachwahl lassen sich per physischer ESC-Taste und Klick auf das Backdrop schließen

## 1.2.1
- Kachel-Verhalten verbessert: Wenn die Umleitung aktiv ist, öffnet ein Klick auf die Schnelleinstellungs-Kachel nun direkt die App mit dem Pausen-Auswahldialog
- Kachel-Direkt-Fortsetzen: Wenn MapFlip pausiert ist, reaktiviert ein Klick auf die Kachel die App sofort weiterhin per Ein-Klick-Aktion
- Interne gradle Bereinigungen

## 1.2.0
- Neue Funktion: Umleitung vorübergehend pausieren (für 1 Stunde, 8 Stunden oder bis zum nächsten Morgen) mit automatischer Reaktivierung
- Pausenzustand wird jetzt in der System-Kachel detailliert angezeigt
- Interne Verbesserungen und Bereinigungen

## 1.1.6
- Neue Funktion: Umleitung vorübergehend pausieren (für 1 Stunde, 8 Stunden oder bis zum nächsten Morgen) mit automatischer Reaktivierung
- Pausenzustand wird jetzt auch in der System-Kachel detailliert angezeigt

## 1.1.5
- Statischen VersionCode für zuverlässige reproduzierbare Builds eingeführt
- Interne Stabilitäts-Updates für den Build-Prozess

## 1.1.4
- Build-Konfiguration für reproduzierbare Builds optimiert (JDK 21, dependenciesInfo)
- Interne Anpassungen

## 1.1.3
- Grafische Store-Assets und Metadaten hinzugefügt
- Interne Bereinigung der Ressourcen

## 1.1.2
- Interne Sicherheits-Updates für Build-Prozesse
- Metadaten-Updates zur Vorbereitung weiterer Veröffentlichungen

## 1.1.1
- Einstellungen aufgeräumt: Menü vereinfacht und Lesbarkeit verbessert
- Build-Konfiguration erweitert

## 1.1.0
- Neuer Bewertungs-Button zum schnellen Bewerten der App
- Dezenten Datenschutzhinweis in der App-UI hinzugefügt (100% lokal, kein Datentracking)
- App-Beschreibung für bessere Auffindbarkeit optimiert

## 1.0.9
- Link-Tester zeigt jetzt in der richtigen Sprache an – auch bei Englisch, Japanisch und allen anderen
- Kachel-Beschriftung passt sich nicht mehr ab, egal wie lang die Übersetzung ist

## 1.0.8
- In-App Link-Tester & Zwischenablage-Button zum schnellen Ausprobieren von Links hinzugefügt
- Verbesserte Stabilität und Zuverlässigkeit bei der Link-Umwandlung

## 1.0.7
- Schnelleinstellungs-Kachel für die Android-Benachrichtigungsleiste hinzugefügt
- Pausieren und Fortsetzen der Umleitung direkt über das Kontrollzentrum möglich

## 1.0.6
- In-App Mehrsprachigkeit für alle 14 Store-Sprachen hinzugefügt
- Automatische Erkennung der Systemsprache mit einfachem Sprachwahl-Menü

## 1.0.5
- Browser-Weiterleitung im pausierten Zustand für neuere Android-Versionen korrigiert
- Zuverlässiges Öffnen der originalen Karten-Links beim Pausieren

## 1.0.4
- Fehler beim Öffnen von Links im pausierten Zustand behoben
- Nahtloses Öffnen von Apple-Maps-Links im Browser bei pausierter Weiterleitung

## 1.0.3
- Neuer Pause-Schalter in der App zum vorübergehenden Deaktivieren der Weiterleitung
- Statusanzeige signalisiert jetzt auch den pausierten Zustand

## 1.0.2
- Erkennung von Karten-Links aus Chats und Nachrichten verbessert
- Unterstützung für Routen mit Start- und Zielort hinzugefügt
- Noch schnellere und zuverlässigere Weiterleitung zu Google Maps

## 1.0.1
- Feedback-Button zum schnellen Melden von Wünschen und Fehlern hinzugefügt
- Neue pulsierende Anzeige signalisiert die aktive Hintergrundfunktion
- Performance und Stabilität verbessert

## 1.0.0
- Erstveröffentlichung von MapFlip
- Automatische Weiterleitung von Apple Maps Links zu Google Maps
- Läuft komplett unsichtbar im Hintergrund
- Datenschutzfreundlich ohne Datenerfassung
