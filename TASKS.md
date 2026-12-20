# TASKS.md: Sys-O-Mat

Arbeitsliste für den Coding-Agenten. Spezifikation und Arbeitsregeln stehen in `AGENTS.md`; Verweise wie „§4.2“ meinen diese Datei. Meilensteine werden der Reihe nach bearbeitet, innerhalb eines Meilensteins nach den Abhängigkeiten. Eine Aufgabe gilt erst als erledigt, wenn alle Abnahmekriterien und die Definition of Done erfüllt sind.

Legende: [ ] offen, [x] erledigt. Abhängigkeiten in Klammern, „—“ bedeutet keine.

## M0: Projektgerüst

- [x] T0.1 (—) Maven-Multimodulprojekt anlegen (sysomat-core, sysomat-lang, sysomat-ui, sysomat-dist), Java 21 LTS, `release=17` für core und lang, JUnit 5, EUPL-1.2-Lizenztext und Lizenzköpfe, README (Deutsch und Englisch).
  - Abnahme: `mvn -q verify` grün, alle vier Module vorhanden, Lizenzkopf in jeder Java-Datei.
  - Erledigt: Parent-POM mit vier Modulen, JUnit 5 BOM, `-Xlint:all -Werror` für core und lang, Paketgerüst nach §3.1, EUPL-Text und zweisprachige README.
- [x] T0.2 (T0.1) Automatisierte Architekturprüfung (z. B. ArchUnit) für die Verbote aus §3.2.
  - Abnahme: Prüfung läuft in `verify`. Ein Test belegt mit einer Verstoß-Fixture im Testcode, dass die Regel anschlägt.
  - Erledigt: ArchUnit-Regeln in core (geteilter Test-Jar für lang) plus UI-Regel gegen `internal`-Pakete; Fixtures belegen AWT, File, Thread, Reflection, Record, sealed.

## M1: Maschinenkern

- [x] T1.1 (T0.2) Physischer Speicher (Default 64 MiB), Byte- und Wortzugriffe, Zugriffslistener, Reset. Die CPU greift nur über eine Speicherbus-Schnittstelle zu, in die später die MMU eingesetzt wird.
  - Abnahme: Tests für Grenzfälle (letzte Adresse, Überlauf), Listener feuern bei jedem Zugriff.
  - Erledigt: `MemoryBus`-Schnittstelle, `PhysicalMemory` (little endian, unaligned zulässig), `MemoryAccessEvent` mit alt/neu, `MemoryRangeException` ohne Teileffekt.
- [x] T1.2 (T1.1) Schnittstelle `Cpu`, Register und Flags nach §4.1, Reset, Serialisierung.
  - Abnahme: Tests für Flag-Setzung, Low-Byte-Aliase, Roundtrip der Serialisierung.
  - Erledigt: `Cpu`/`CpuState`, `Registers` mit Flags (CF/ZF/SF/IF/OF), Low-Byte-Aliase, cr0/cr2/cr3/idtr/ksp, CPL-Prüfung, Little-Endian-Serialisierung mit Magic/Version.
- [x] T1.3 (T1.2) Befehlskodierung (16 Byte, in `docs/ISA.md` beschrieben), Decode und Execute für Transfer, Arithmetik und Logik mit allen Adressierungsarten. Interpreter, kein JIT. Ereignisse mit alten und neuen Werten.
  - Abnahme: Golden-Test je Instruktion, `div`/`idiv`-Fehlerfälle melden #DE als Kern-Exception, ungültiger Opcode meldet #UD.
  - Notiz: Kodierung in `docs/ISA.md` festgelegt; Golden-Tests (Transfer/Arithmetik/Faults) decken alle Instruktionen ab; unsigned `div` nutzt Wiederherstellungsdivision, damit Überlauf sauber als #DE meldet.
- [x] T1.4 (T1.3) Sprünge, `call`/`ret`, `push`/`pop`, `nop`, `hlt`, `cli`, `sti`; CPL und Privilegienprüfung.
  - Abnahme: Golden-Tests je Instruktion, Zusammenspiel mit `esp`, privilegierte Instruktionen melden in Ring 3 #GP, präzise Exceptions (kein Teileffekt).
  - Notiz: Sprungziele PC-relativ über imm32 oder indirekt (ISA.md §1.4); `hlt` setzt WAITING/STOPPED und meldet `StateChangeEvent`; #GP über `GeneralProtectionFault` (Vektor 13).
- [x] T1.5 (T1.4) Ausführungssteuerung ohne eigene Threads: `step`, `run(n)`, Zustände laufend/wartend/gestoppt/crashed, Haltepunkte, logische Zeit, Reset.
  - Abnahme: Tests für Steuersignale und Haltepunkte; zwei Läufe desselben Programms ergeben dieselbe Ereignisfolge.
  - Notiz: `run(n)` stoppt bei Zustandwechsel, Haltepunkt (geprüft vor der Instruktion) oder Maximalzahl; logische Zeit zählt ausgeführte Instruktionen plus `idle()`-Takte; Determinismus-Goldentest (Countdown-Programm, 22 Instruktionen) abgesichert.

## M2: Interrupts, Privilegien, Geräte

- [x] T2.1 (T1.5) IDT, Exceptions, `int`, `iret`, `lidt`, `ksp`, Ringwechsel, Trap-Frame und Dispatch Gast vor Java nach §3.3 und §4.3.
  - Abnahme: Golden-Test eines `int`/`iret`-Zyklus mit Ringwechsel; DPL-Prüfung; Fehlercodes; unbesetzter Vektor; #DF und „crashed“; identischer Frame für Java- und Gast-Handler.
  - Notiz: Faults werden jetzt über die IDT zugestellt statt aus `step()` zu werfen; FaultGoldenTest prüft deshalb CRASHED statt Exception (Test war auf Altzustand ausgelegt, s. AGENTS.md R3). 190 Tests grün.
- [x] T2.2 (T2.1) Timer mit Reload, enable/disable, Vektor 32, nächste Fälligkeit abfragbar; Port- und MMIO-Zugriff, `in`/`out`.
  - Abnahme: Tests für Konfiguration und Auslösung über beide Zugriffswege, ausstehender Interrupt bei IF=0, `hlt` mit IF=1 wird geweckt.
  - Notiz: Devices liegen in `machine.devices` (Device, TimerDevice, DeviceSpace, DeviceBus); Tick pro Instruktionsschritt, ISA.md Abschnitt 6. 223 Tests grün.
- [x] T2.3 (T2.2) Konsole mit beobachtbarem Ausgabepuffer, Port und MMIO.
  - Abnahme: Testprogramm schreibt über beide Wege; `out` aus Ring 3 löst #GP aus. (Der Seitenschutz der MMIO-Bereiche folgt in T3.1.)
  - Notiz: ConsoleDevice mit Ausgabepuffer (List + Text), Status immer ready; Tastatur-Backlog offen. 235 Tests grün.

## M3: MMU und Paging

- [x] T3.1 (T2.3) Zweistufiges Paging nach §4.4 mit `cr0`, `cr2`, `cr3`; Übersetzung in beide Richtungen für das Debugging (physisch → virtuell liefert alle Treffer).
  - Abnahme: Tests für gültige Übersetzung, #PF mit Fehlercode und `cr2`, U/S und R/W (inklusive Ring-0-Verhalten), A/D-Bits, Zugriff über eine Seitengrenze ohne Teileffekt, Konsole per MMIO aus Ring 3 erlaubt, Timer nicht.
  - Notiz: Mmu/MmuBus, #PF mit Fehlercode+cr2, Fetch-Fault präzise, Straddling ohne Teileffekt, MMIO-Schutz wie gefordert. IDT-Seite muss user-zugreifbar sein (ISA.md §7.5); 265 Tests grün.
- [x] T3.2 (T3.1) TLB nach §4.4: konfigurierbare Größe, Zähler, Ereignisse, injizierbare Fehlschläge (feste Zeitpunkte oder Wahrscheinlichkeit mit Seed).
  Notiz: Vollassoziativ, FIFO, Flush nur bei cr3-Wechsel (kein invlpg); Abweichung in ISA.md §7.5. TLB-Ereignisse laufen über TlbListener, nicht über den CPU-Ereignisstrom.
  - Abnahme: Kapazitätsgrenzen, Zähler, Leeren durch `cr3`-Schreiben, veralteter Eintrag bleibt ohne Leeren wirksam.
- [x] T3.3 (T3.2) Rahmenpool, Swap-Gerät und Java-Page-Fault-Handler mit FIFO. Alle nicht fest eingelagerten Seiten beginnen im Swap; Code- und Stackseiten sind per Default fest eingelagert und zählen nicht zum Pool.
  Notiz: FIFO-Verdrängung, dirty Seiten werden vorher ausgelagert, TLB-Flush nach Verdrängung (Kernel-Pfad, ISA.md §7.2.1); unbediente #PF werfen UnservedPageFaultException mit typisiertem Cause.
  - Abnahme: Mehr virtuelle Seiten als Rahmen laufen ohne Datenverlust, Rahmen werden wiederverwendet, die Instruktion wird wiederholt, ungültiger Zugriff liefert eine typisierte Ursache.

## M4: Assembler und Loader

- [x] T4.1 (T3.3) Zweidurchlauf-Assembler und Disassembler nach §5, Fehlerdiagnose mit Zeile, symbolisches Listing. Alle Instruktionsfamilien, Direktiven, Vorwärts-/Rückwärtsreferenzen und Roundtrip-Tests abgedeckt.
  Notiz: Binärformat-Magic `SYSO` little endian; Assembler gibt symbolisches Listing mit Quellzeilenbezug aus, Disassembler rendert unbekannte Opcodes als `db`.
  - Abnahme: Roundtrip-Tests, Fehlermeldungen mit Zeilennummer, Vorwärts- und Rückwärtsreferenzen, jede Direktive getestet.
- [x] T4.2 (T4.1) Loader: Binärformat laden, Adressraum nach §4.4 aufbauen, Startzustand herstellen.
  - Abnahme: Testprogramm läuft in Ring 3 bis zum `int 0x80`, Speicherinhalte und Seitenrechte stimmen.
  Notiz: Loader baut Maschine komplett auf (RAM, MMU, Geräte, IDT, Park-Seite); 0x80-Handler parkt vorerst, echte Syscalls folgen in T5.2.

## M5: Prozesse und Scheduling

- [x] T5.1 (T4.2) Prozesstabelle, Kontext, Zustände ready/running/blocked/terminated, Kontextwechsel über den Trap-Frame inklusive `ksp` und `cr3`, Boot-Info-Seite.
  - Abnahme: Golden-Test eines Kontextwechsels mit vollständiger Zustandsprüfung, zwei Prozesse mit getrennten Adressräumen.
  Notiz: Kernel (core) mit ProcessTable/BootInfo; switchTo(target, frame) nimmt Fluchtstellung aus dem Frame, TLB-Flush bei cr3-Wechsel; Loader.createProcess für weitere Prozesse; IDT/Park auf festen Adressen unter 0x400000.
- [x] T5.2 (T5.1) Syscalls nach §4.6, Prozessende bei Exceptions, Leerlauf.
  Notiz: exit/write/yield/sleep über 0x80; Fehler (0/6/13/14) beenden nur den Ring-3-Prozess; Timer weckt sleep; Dispatch erzwingt IF, idle() taktet Geräte.
  - Abnahme: Test je Syscall, `sleep` blockiert und weckt korrekt, ein fehlerhafter Prozess beendet nur sich selbst.
- [x] T5.3 (T5.2) Scheduler-Schnittstelle in Java (Anlass: Timer, `yield`, `sleep`, Ende) und Round Robin mit konfigurierbarer Zeitscheibe.
  Notiz: Scheduler-Interface spiegelt den SysC-Upcall `sched_pick`; Timer-Periode ist die Zeitscheibe; ProcessTimingTracker liefert Run-/Warte-/Blockierzeiten in logischer Zeit.
  - Abnahme: Drei Prozesse ergeben die erwartete Reihenfolge; Verweil- und Wartezeit in logischer Zeit korrekt.
- [x] T5.4 (T5.3) Vollständiger Snapshot (CPU, RAM, Swap, TLB, Geräte, Kernel-Zustand, Konfiguration) und Ablaufprotokoll.
  Notiz: MachineSnapshot (lang) serialisiert die ganze Maschine; EventLog (core) zeichnet Ereignisse mit logischem Zeitstempel auf; Save/Load/Weiterlauf ist Golden-geprüft.
  - Abnahme: Speichern, Laden und Weiterlaufen ergibt dieselbe Ereignisfolge wie der ununterbrochene Lauf.

## M6: SysC

- [x] T6.1 (T5.4) Grammatik (`docs/sysc-grammar.ebnf`), Lexer, Parser, AST.
  Notiz: Paket `lang.sysc` mit SyscLexer/SyscParser/SyscException und AST; asm-Blöcke werden als Rohzeilen erfasst; 64 Positiv-/Negativtests mit Zeile und Spalte.
  - Abnahme: Positiv- und Negativtests je Konstrukt, Fehler mit Zeile und Spalte.
- [x] T6.2 (T6.1) Semantikprüfung: Typen, Sichtbarkeit, Array-Grenzen bei konstanten Indizes.
  Notiz: SyscAnalyzer prüft Typen, Scope, Konstantengrenzen, Funktions- und Return-Regeln; Fehler mit Zeile/Spalte; AST trägt jetzt auch Spalten.
  - Abnahme: Test je Fehlerart mit Position.
- [x] T6.3 (T6.2) Codegenerator für Ausdrücke, Variablen, Kontrollfluss; `_start` ruft `main` und danach `exit`.
  Notiz: SyscCodeGenerator erzeugt kommentierten Assembler (`; sysc <Zeile>`); Golden-Test plus End-to-End-Läufe auf der simulierten Maschine prüfen Exit-Codes.
  - Abnahme: Golden-Tests; kommentierter Assembler mit Quellzeilenbezug wird von T4.1 verarbeitet.
- [x] T6.4 (T6.3) Codegenerator für Funktionen, Rekursion, Zeiger, Arrays, `char` und Strings; Aufrufkonvention dokumentiert.
  - Abnahme: Golden-Tests für Rekursion, Zeigerarithmetik, Array-Indizierung und String-Ausgabe.
- [x] T6.5 (T6.4) `__kernel`, `__interrupt(n)` (Register sichern, Fehlercode entfernen, `iret`), `asm`-Blöcke, Laden als Kernel-Modul und IDT-Eintrag.
  - Abnahme: Ein SysC-Timer-Handler ersetzt den Java-Handler und kehrt korrekt zurück.
- [x] T6.6 (T6.5) Ersatzpunkte nach §3.3: Upcalls für `sched_pick` und `page_victim`, Gast-Handler für Vektor 14.
  - Abnahme: SysC-Round-Robin steuert drei Prozesse; SysC-FIFO erzeugt dieselben Seitenfehler wie Java-FIFO; ein SysC-Page-Fault-Handler lagert korrekt ein und aus; ungültiges Ergebnis, Exception und Endlosschleife im Upcall führen zum Java-Fallback mit Ereignis.
  Notiz: Upcall-Vertrag (Ring 0, IF=0, Sentinel 0, Budget 100k, maskierte Vektoren {0,6,13,14}, Array-Pointer auf eine Scratch-Seite, `sched_pick`-Gültigkeit inkl. `current`/`-1`) steht in `docs/upcalls.md`; `loaded_at`/`last_access` sind Simulationswissen, keine Hardware. Sechs SysC-Integrationstests (`SyscUpcallTest`) decken alle Abnahmekriterien ab.

## M7: Swing-Oberfläche (Maschinenansichten)

- [x] T7.1 (T6.6) Hauptfenster mit Menü, Sprachumschaltung zur Laufzeit, Session laden/speichern (Snapshot aus T5.4 plus Ansichtseinstellungen), helles und dunkles Theme.
  - Abnahme: Sprachwechsel ohne Neustart, kein hartkodierter sichtbarer Text.
- [x] T7.2 (T7.1) Register und Flags, Hexdump mit virtuellen und physischen Adressen, Disassembly mit `eip`-Hervorhebung, Stack-Ansicht.
  - Abnahme: ViewModel-Tests, Aktualisierung bei jedem Schritt, bei 10.000 Hexdump-Zeilen Scrollen und Aktualisieren unter 100 ms (virtualisierte Darstellung).
- [x] T7.3 (T7.2) Step, Mikroschritt, Run, Pause, Temporegler (Instruktionen pro Sekunde), Reset, Haltepunkte, filterbare Ereignisliste (Ringpuffer, Default 100.000 Einträge).
  - Abnahme: Kern läuft in einem eigenen Executor des UI-Moduls, UI bleibt während Run bedienbar.

## M8: Speicher-Labor

- [x] T8.1 (T7.3) Seitentabellen als Baum je Prozess, editierbare Eintragsbits, TLB-Inhalt mit Statistik, Schaltfläche „TLB leeren“. Während Run mindestens fünf Aktualisierungen pro Sekunde.
  - Abnahme: Löschen von P bei einer geladenen Seite und Leeren des TLB führt beim nächsten Zugriff zum #PF und zum Prozessende mit angezeigter Ursache; Ansicht nach Kontextwechsel konsistent.
  - Speicher-Labor mit vollständigem Prozessbaum, Bit-Editor, TLB-Statistik und explizitem Flush; 100-ms-Refresh unter Read-Lock, Änderungen als protokollierte Write-Lock-Mutationen, MachineViewsTest um den fünften Tab erweitert.
  - Abnahme getestet: P löschen + Flush → #PF (Vektor 14, Code 4), Ursache auch beim sofortigen Wechsel zu einem anderen Prozess sichtbar; mindestens 15 Refreshs in 1,5 s auch bei 256 MiB RAM mit zwei Prozessen und Timer-Wechseln im Swing-Smoke.
- [x] T8.2 (T8.1) FIFO, LRU und Clock wählbar, Rahmenzahl konfigurierbar, Seitenfehlerstatistik je Prozess und global. Clock: Zeiger startet bei Rahmen 0, neu geladene Seiten haben A=1, beim Löschen von A wird der TLB geleert.
  - Abnahme: Referenzfolge 1,2,3,4,1,2,5,1,2,3,4,5 ergibt mit FIFO 9 Fehler (3 Rahmen) und 10 (4 Rahmen), mit LRU 10 und 8; Clock-Golden-Test.
  - FIFO/LRU/Clock mit aufsteigender Clock-Free-List, cr3-scharfer Handler-Buchführung und Java-Handler-Statistiken, Pool-Rebuild nur mit retenierten Programmen; Reset-/Snapshot-Grenzen dokumentiert.
  - Real-CPU/MMU/TLB geprüft: FIFO 9/10, LRU 10/8, Clock 9/10, zusätzlich Clock-Golden und Multi-cr3-Eviction; 367/203/114 Tests und UI-Smoke grün. MachineViewsTest um sechsten Tab erweitert, VictimTest-TLB für den Listener-Kontext auf PD gesetzt.
- [ ] T8.3 (T8.2) Tab „Seitenfehler“ ausschließlich mit Live-Statistik: Working-Set-Größe je Prozess und Java-Handler-Seitenfehlerrate über ein konfigurierbares Fenster in logischer Zeit, Live-Strategieumschaltung, Export als CSV und PNG.
  - Abnahme: Live-Diagramm entspricht den Kernstatistiken, CSV enthält alle dargestellten Einzelpunkte, PNG-Erzeugung liegt im UI-Modul.
  - Erledigt: Rein Live-Tab mit Working Set, Fenster 1..1.000.000 Ticks, Strategiewechsel und CSV/PNG; früheres Offline-Experiment samt Simulator, Tests und Bundle-Keys vollständig entfernt.
  - Verifiziert: 355/204/125 Tests, i18n-Parität, unabhängiges Review sowie FAT-JAR-/Sicht-Smokes grün. Review-Nachbesserung: Skalenmaximum/Mitte beschriftet, X-Achse im Chart, Linien statt dichter Marker, PNG mindestens 640×480.
  - Zurückgestellt für später (Review): Die Diagrammdarstellung ist weiterhin nicht optimal, teilweise werden Zahlen übereinandergeschrieben. Layout und Beschriftung später grundlegend überarbeiten; bis dahin gilt die Abnahme nicht als erteilt.

## M9: Dokumentation und Beispiele

- [x] T9.1 (T8.3) Mindestens zwölf Beispiele (Assembler und SysC): Hello World, Schleifen, Funktionsaufruf, Seitenfehler, Working Set, TLB-Verhalten, Timer-Interrupt, Kontextwechsel, Round Robin in SysC, Seitenersatz in SysC, Page-Fault-Handler in SysC, Zugriffskonflikt in Ring 3.
  - Abnahme: Jedes Beispiel läuft reproduzierbar bis zum dokumentierten Endzustand (`exit`, `hlt` oder Prozessabbruch) und beschreibt das erwartete Verhalten.
  - Erledigt: Zwölf logische Beispiele mit neun Assembler- und acht SysC-Dateien unter `examples/`, zweisprachiger Übersicht und README-Verweisen; neun Assembler- plus drei SysC-Tests prüfen alle Endzustände.
  - Verifiziert: 355/204/137 Tests, dokumentierter Maven-Befehl und unabhängiges Review grün. Auf ausdrücklichen Auftrag trotz zurückgestelltem T8.3 fortgesetzt; T8.3 bleibt offen.
- [x] T9.2 (T9.1) Nutzerhandbuch Deutsch/Englisch: Installation, Ansichten, Maschinenmodell mit Instruktionstabelle, SysC-Referenz, bebildert; Markdown plus exportierbares Dokument.
  - Abnahme (Agent): Alle Abschnitte vorhanden, Beispiele und Befehle geprüft.
  - Abnahme (Mensch): Eine dritte Person nutzt die Software allein mit dem Handbuch; Review-Notiz liegt vor.
  - Agent-Umsetzung: Deutsche und englische Markdown-Handbücher mit Inhaltsverzeichnis, Ankern und Einzelreferenz aller Assemblerinstruktionen, vier Screenshots je Sprache und eigenständige HTML-Exporte; README verlinkt beide Fassungen.
  - Swing-Erweiterung: Hilfe-Menü mit F1 öffnet das Handbuch in einem nicht modalen ManualPanel; robuste ID-/NAME-Anker-Navigation, Swing-Basisformatierung, bildschirmabhängige Dialoggröße, HTML-Ressourcen, Bildextraktion, Sprachwechsel und Hyperlinks sind unit-getestet.
  - Verifiziert: Beispiel-End-to-End-Tests, Export-Wiederholbarkeit, Codeblock-Vergleich mit den kanonischen Beispielen, ManualSupport-/ManualPanel-Tests, `mvn -q verify` und FAT-JAR-Smoke-Test mit Dialoggröße sowie Same-Page-/Cross-Page-Ankern grün.
  - Erledigt: Die menschliche Abnahme durch eine dritte Person mit dem Handbuch ist erfolgt.
- [x] T9.3 (T9.1) JavaDoc für alle öffentlichen Kern-APIs, Architekturübersicht in sysomat-core.
  - Abnahme: `mvn javadoc:javadoc` ohne Warnungen für core und lang.
  - Agent-Umsetzung: JavaDoc für öffentliche APIs in core/lang, Paketübersichten und Architekturübersicht in `sysomat-core`; fehlende Standardkonstruktoren ausdrücklich dokumentiert und die fehlerhafte MMU-Paketdeklaration korrigiert.
  - Verifiziert: `mvn -pl sysomat-core,sysomat-lang -am clean javadoc:javadoc` ohne Quelltext-Warnungen und `mvn -q verify` grün.
- [x] T9.4 (T9.3) Zur Laufzeit zwischen drei Oberflächenvarianten wechseln: bisherige Normal-UI, Retro-Farbschema-UI und Full-blown-CRT-Optik-UI.
  - Abnahme: Umschaltung ohne Neustart über das Ansichtsmenü; Normal-UI bleibt unverändert, Retro ändert das Farbschema, CRT ergänzt Pixel-Schrift, Scanlines und Phosphor-Optik; alle Ansichten, mehrsprachigen Texte und Funktionen bleiben in allen drei Modi vollständig bedienbar.
  - Agent-Umsetzung: `UiVariant` NORMAL/RETRO/CRT mit Property-Events und Ansichtsmenü; reversible Retro-/CRT-Farben und Schriften, CRT-Scanlines auch im Handbuch; Sessions Version 2 mit Variante, Version 1 bleibt NORMAL und byte-kompatibel.
  - Verifiziert: `mvn -q verify`, Modell-/Session-/Style-Tests und Xvfb-Smoke-Test mit allen sechs Tabs, Sprachwechsel, Step-Bedienung, CRT-Handbuch und Rückstellung auf NORMAL grün.
- [x] T9.5 (T9.4) UI-Javadoc für das Swing-Modul vollständig bereinigen, damit der Root-Aufruf ohne Warnungen und Fehler läuft.
  - Abnahme: `mvn javadoc:javadoc` ohne Warnungen oder Fehler für alle Module; `mvn -q verify` grün.
  - Agent-Umsetzung: Fehlende Hauptbeschreibungen, Feld- und Konstruktor-JavaDoc in den Swing-Klassen ergänzt; den unaufgelösten `MachineSnapshot`-Link durch den nötigen Import behoben, ohne Verhalten zu ändern.
  - Verifiziert: `mvn clean javadoc:javadoc` mit 0 Warnungen und 0 Fehlern in allen Modulen sowie `mvn -q verify` grün.

## Backlog (nicht in dieser Ausbaustufe; bei Erreichen von M9 mit dem Auftraggeber abstimmen)

- Profil I386: korrekt simulierter 80386 als zweite `Cpu`-Implementierung (originale Befehlskodierung, Segmentierung, GDT, TSS, Gate-Format, `esi`/`edi`, vollständige Register und Flags).
- Synchronisation: sichtbare Interleavings, Test-and-Set/Compare-and-Swap, Semaphoren in SysC, Erzeuger-Verbraucher, Leser-Schreiber, speisende Philosophen, Deadlock-Ansicht, Bankier-Algorithmus.
- Weitere Scheduler: FCFS, SJF, SRTF, Prioritäten, MLFQ.
- SysC: `struct`, `unsigned`.
- Tastatureingabe, Web-Auslieferung mit TeaVM, Touch-Bedienung, CI-Pipeline, Disk-Gerät und einfaches Dateisystem.

## Backlog-Priorisierung

Die folgende Reihenfolge ist ein Arbeitsvorschlag für die M9-Abstimmung. Punkt 1 ist implementiert; die übrigen Punkte sind Vorschläge und vor ihrer Umsetzung mit dem Auftraggeber zu bestätigen.

1. **CI-Pipeline** — implementiert in `.github/workflows/build.yml`.
   - Abnahme: Eine GitHub-Actions-Pipeline baut mit JDK 21 und Maven, führt `mvn -q verify` und `mvn clean javadoc:javadoc` aus und meldet Tests sowie Javadoc-Warnungen als Fehler.
   - Erledigt: Der Workflow führt Verify, Reactor-Installation und Javadoc mit `-Dmaven.javadoc.failOnWarnings=true` aus; lokal sind alle Schritte grün, eine temporäre Warnungsprobe ließ den Javadoc-Build erwartungsgemäß fehlschlagen.
2. **Weitere Scheduler** — baut auf der vorhandenen Scheduler-Schnittstelle auf und ist vergleichsweise klein.
   - Abnahme: FCFS, SJF, SRTF, Prioritäten und MLFQ sind auswählbar; deterministische Unit- und Golden-Tests decken Gleichstand, aktuell laufenden Prozess, `-1` und ungültige PIDs ab; Round Robin und seine bestehenden Tests bleiben unverändert.
3. **SysC: `struct`, `unsigned`** — schafft die Sprachgrundlagen für spätere Synchronisationsbeispiele.
   - Abnahme: Parser, Analyse, Codegenerator, Listing und Tests unterstützen den vorab festgelegten minimalen Umfang von Struct-Deklarationen/Feldzugriffen und vorzeichenlosen 32-Bit-Werten; Dokumentation benennt ausdrückliche Grenzen, weitere Struct-Funktionen sind nicht stillschweigend enthalten.
4. **Synchronisation** — in zwei Teilaufgaben aufteilen: erst primitive, dann Beispiele und Beobachtung.
   - Abnahme (Primitive): Test-and-Set/Compare-and-Swap und SysC-Semaphoren sind deterministisch und mit sichtbaren Interleavings sowie Unit-/Golden-Tests belegt.
   - Abnahme (Beispiele): Erzeuger-Verbraucher, Leser-Schreiber, speisende Philosophen sowie Deadlock- und Bankier-Ansicht sind als ausführbare, dokumentierte Beispiele mit erwarteten Endzuständen vorhanden.
5. **Tastatureingabe und Touch-Bedienung** — ergänzt die vorhandene UI ohne Wanduhr-Abhängigkeit.
   - Abnahme: Tastaturereignisse werden als deterministische Eingaben mit logischem Zeitstempel behandelt; Touch liefert dieselbe Wirkung; Fokus, mehrsprachige Texte und Tests sind abgedeckt.
6. **Disk-Gerät und einfaches Dateisystem** — nach den Sprach- und Synchronisationsgrundlagen.
   - Abnahme: Das simulierte Disk-Gerät verwendet deterministische, byte-basierte Gerätezugriffe; das einfache Dateisystem ist über Snapshots und Golden-Tests reproduzierbar; Host-Dateizugriffe bleiben im UI-Modul.
7. **TeaVM-Web-Auslieferung** — erst nach Prüfung der Core/Lang-Grenzen und ohne CheerpJ.
   - Abnahme: `sysomat-core` und `sysomat-lang` lassen sich mit TeaVM (Apache 2.0) übersetzen; die verbotenen APIs bleiben unverändert verboten und die Grenzen sind dokumentiert.
8. **Profil I386** — bewusst zuletzt, weil die korrekte 80386-Implementierung der größte ISA-Eingriff ist.
   - Abnahme: Eine zweite `Cpu`-Implementierung simuliert die originale 80386-Befehlskodierung, Segmentierung, GDT, TSS, Gate-Format sowie `esi`/`edi`; `docs/ISA.md` dokumentiert Abweichungen und Golden-Tests decken die neuen Abläufe ab.

## GUI-Umbau

Die Umbauten werden als vertikale, einzeln abnehmbare Phasen umgesetzt. Bestehende Steuerung, zweisprachige Texte und die Varianten NORMAL/RETRO/CRT bleiben in jeder Phase erhalten. Phase 1 (GUI-1), Phase 2 (GUI-2), Phase 3 (GUI-3), GUI-3a, GUI-4 und GUI-5 sind abgenommen. Umfang und Abnahmekriterien der späteren Phasen werden vor ihrer Umsetzung mit dem Auftraggeber bestätigt.

1. **GUI-1: Zentrale Systemübersicht (nur lesen)** — neue Startseite mit CPU, Speicher, Prozessen und Betriebssystemkomponenten; Detaillinks führen zu den vorhandenen Ansichten.
   - [x] Status: abgenommen; GUI-1 ist erledigt.
   - Abnahme: Alle Komponenten sind sichtbar und über Detaillinks erreichbar; Schritt, Start, Stop, Pause, Reset und Tempo bleiben zentral und funktionieren; Unit- und Swing-Tests decken Navigation, Sprachen und alle drei Oberflächenvarianten ab.
   - Agent-Umsetzung: Headless-Snapshots und fünf read-only Karten (CPU, Speicher, Prozesse, Betriebssystem, Geräte); Detaillinks zu Register, Speicher-Labor, Seitenfehler und Hexdump; zentrale Steuerung unverändert.
   - Review-Nachbesserung: CPU als gezeichneter Chip mit vollständigem Registerraster, Speicher als RAM-/TLB-Boards mit Chips und Kontakten; alle Registerwerte aus demselben Snapshot, Paint- und Variant-Tests ergänzt.
   - Testnotiz: `MachineViewsTest` erwartet nach GUI-2 acht Tabs (Übersicht, sechs Detail-Tabs, Editor); die Detail-Tab-Reihenfolgen bleiben erhalten.
2. **Integrierter Programm-Editor für Assembler und SysC** — Neu, Öffnen/Laden und Editieren mit einfachem Syntax-Highlighting; noch keine automatische Ausführung.
   - [x] Status: abgenommen; GUI-2 ist erledigt.
   - Abnahme: Assembler- und SysC-Quelltext können erzeugt, geladen und verändert werden; Highlighting und Editorzustand bleiben bei Sprach- und Variantwechsel erhalten; Editor-Model und Swing-Tests sind grün.
   - Agent-Umsetzung: Editor-Tab mit Assembler-/SysC-Auswahl, Neu und UTF-8-Öffnen, editierbarem `JTextPane` sowie tolerantem Token-Highlighting; kein Build, Laden in die Maschine oder Start in GUI-2. Text, Caret und Selection bleiben bei Sprach-/Variantwechseln erhalten.
   - Testnotiz: `MachineViewsTest` enthält den achten Editor-Tab; Model-, Scanner-, Dateilade-, Highlighting- und Variant-Tests sind ergänzt.
3. **Automatisches Bauen und Starten** — SysC wird über Assembler zum Programm, Assembler direkt zum Programm; Step/Start baut und lädt kontrolliert in eine frische Maschine.
   - [x] Status: abgenommen; GUI-3 ist erledigt.
   - Abnahme: Geänderte Programme beider Sprachen werden automatisch gebaut und ausgeführt; Compiler-/Assemblerfehler zeigen Zeile/Spalte und lassen die bisherige Maschine unverändert; Controller-Wechsel sind race-frei und getestet.
   - Agent-Umsetzung: Execution-Guard vor Step/Start; Build nur bei Editor-Build-Bedarf, außerhalb des Machine-Locks; erst nach Erfolg Pause und frischer Loader über `AppModel.replaceMachine`. RAM, Swap, Prozesslimit, Rahmenpool und Ersatzstrategie werden übernommen; SysC läuft über Parser/Analyzer/Codegenerator/Assembler. Fehler zeigen Zeile/Spalte (Assembler ohne Spalte: Spalte 1), generated SysC-Assemblerzeilen werden über `; sysc`-Marker zurückgemappt.
   - Testnotiz: `ProgramBuilderTest`, `EditorBuildManagerTest` und Guard-/Controller-Tests decken beide Sprachen, Fehler und Loader-Wechsel ab; FAT-JAR-Smoke läuft Assembler-Step und SysC-Start bis zum Exit.
4. **Scheduler austauschen** — Erweiterung des Editors um Gast-Kernelmodule mit dem vorhandenen `sched_pick`-Upcall.
   - Abnahme: Ein gültiger SysC-Scheduler wird geladen und bestimmt die scheduling-Entscheidungen; ungültiges Ergebnis, Exception oder Budgetüberschreitung fallen sichtbar auf die Java-Standardstrategie zurück; ohne Modul bleibt das bisherige Verhalten erhalten.
5. **Weitere Betriebssystemkomponenten** — separate, nacheinander abzunehmende Schritte für Seitenersatz und Trap-Handler auf demselben validierten Modulweg.
   - Abnahme: Jede Komponente ist einzeln austauschbar und wieder auf die Java-Standardstrategie zurücksetzbar; Fehler und Fallbacks sind sichtbar und durch Tests belegt.
6. **Sessions, Handbuch und Gesamtabnahme** — Quellen und OS-Module persistent machen, Reset-Verhalten festlegen und Dokumentation ergänzen.
   - Abnahme: Gespeicherte Sessions stellen Programme und Module reproduzierbar wieder her; Reset-Verhalten ist dokumentiert; Handbuch und vollständige Build-/Swing-Tests sind grün.

### GUI-3a: Inline-Programmprüfung

- [x] Status: abgenommen; GUI-3a ist erledigt.
- Abnahme: Ein Prüfbutton kompiliert/assembliert ohne Maschinenladen oder -start; Compiler-/Assemblerfehler zeigen Zeile/Spalte direkt im Editor mit Fehlerzeilen-Hervorhebung statt modalen Build-Popups; auch Fehler aus Step/Start nutzen dieselbe Inline-Anzeige und lassen die bisherige Maschine unverändert.
- Agent-Umsetzung: `ProgramBuilder.check` und `EditorBuildManager.check` ohne Loader-Erzeugung; Editor-Prüfbutton, Inline-Meldungszeile und variant-fähige Fehlerzeilen-Färbung; erfolgreicher Check löscht den Fehler, ohne den Build-Bedarf oder die Maschine zu ändern.
- Testnotiz: `EditorBuildManagerTest` und `ProgramEditorPanelTest` decken Check ohne Maschinenwechsel und Inline-Darstellung ab; FAT-JAR-Smoke `INLINE_SMOKE_OK` prüft Fehler per Check und Step sowie erfolgreichen Check ohne Popup.

### GUI-4: Projektbaum und mehrere editierbare Dokumente

- [x] Status: abgenommen; GUI-4 ist erledigt.
- Abnahme: Der Editor-Tab enthält links einen sortierten, lokalisierten Projektbaum für Programme, Scheduler, Seitenersatz und Trap-Handler. Neu/Öffnen, Komponentenauswahl und Assembler/SysC-Auswahl werden unterstützt; der Wechsel zwischen Dokumenten erhält deren eigene Quelltexte und Build-Zustände. Die acht vorhandenen Tabs und die zentrale Steuerung bleiben erhalten.
- Agent-Umsetzung: Headless `ProjectModel`, `ProjectTreePanel` mit UTF-8-Neu/Öffnen, Komponentenhinweis und Auswahl-Callback, `ProgramEditorPanel.setModel` sowie supplier-basierte Build-Verwaltung. Die drei vorhandenen OS-Komponenten sind als read-only-System-dokumente mit aktiver Implementierung/Konfiguration sichtbar; neue Ersatzdokumente sind editierbar und erhalten SysC-Funktions-Skeletons. Step/Start lädt nur ausgewählte Programme; OS-Komponentendokumente erhalten einen zweisprachigen Inline-Hinweis, bis ihre Installation folgt.
- Testnotiz: `ProjectModelTest`, `ProjectTreePanelTest`, Editor-/Build- und `MachineViewsTest` ergänzt; vollständiger Build, Javadoc und Swing-Smoke-Tests grün. `PROJECT_SMOKE_OK` öffnet den vorhandenen Scheduler read-only und legt ein neues Scheduler-Modul an.
- Review-Nachbesserung: Komponente-/Sprachauswahl folgen jetzt der Baumauswahl; „Neues Dokument…“ erzeugt das Dokument der gewählten Komponente statt immer eines Programms. Read-only-Systemknoten schlagen SysC vor, weil nur die SysC-Templates Komponenten-Skeletons enthalten.
- Abgrenzung: Das Installieren von Scheduler-, Seitenersatz- und Trap-Modulen in das simulierte OS ist eine spätere Phase. Die System-dokumente zeigen keine Java-Quelltexte. Ein Disassembler zur Rückübersetzung von Assembler nach SysC ist nicht Bestandteil von GUI-4.

### GUI-5: Scheduler-Modul installieren

- [x] Status: abgenommen; GUI-5 ist erledigt.
- Bestätigung des Auftraggebers: Installation über einen expliziten Button im Editor; das Modul wird in die **laufende** Maschine geladen (kein Reset), damit der Wechsel beobachtbar ist.
- Abnahme: Ein gültiger SysC-Scheduler wird als Kernelmodul in die laufende Maschine geladen und bestimmt die Scheduling-Entscheidungen; ungültiges Ergebnis, Exception oder Budgetüberschreitung fallen sichtbar (Ereignisanzeige) auf die Java-Standardstrategie zurück; „Zurücksetzen“ deaktiviert das Modul; ohne Modul bleibt das bisherige Verhalten erhalten.
- Agent-Umsetzung: `SchedulerModuleInstaller` (headless Build/Install/Reset), Modul-Buttons im Editor-Toolbar (nur SysC-Scheduler-Dokumente), `MachineController.mutateSync`, i18n DE/EN; Fallback-Ereignisse laufen über den Kernel-EventLog.
- Testnotiz: `SchedulerModuleInstallerTest` (Steuerung, Fallback-Nachricht, Reset, Build-Guards); `mvn verify` und Javadoc grün; Swing-Smoke-Test unter Xvfb: Installation -> GuestScheduler, Reset -> RoundRobinScheduler.
- Review-Nachbesserung: Die redundante Sprach-ComboBox wurde aus Editor und Projektbaum entfernt; die Sprachwahl für neue Dokumente erfolgt im Dialog. Der Editor-Split startet mit fester Baumbreite und ist durch einen Layout-Test abgesichert.
- Abgrenzung: Seitenersatz und Trap-Handler folgen in GUI-6 auf demselben validierten Weg; Assembler-Scheduler-Dokumente werden in GUI-5 nicht installiert.

### GUI-6: Weitere Betriebssystemkomponenten installieren

Zwei nacheinander abzunehmende Schritte auf dem validierten GUI-5-Weg: GUI-6a Seitenersatz (`page_victim`), GUI-6b Trap-Handler (`__interrupt`).

#### GUI-6a: Seitenersatz-Modul installieren

- [x] Status: abgenommen; GUI-6a ist erledigt.
- Abnahme (Mensch): Der beschriebene Ablauf wurde manuell bestätigt.
- Agent-Umsetzung: `VictimModuleInstaller` (headless Build/Install/Reset über `GuestVictimSelector`/`PageFaultHandler.setVictimSelector`), Modul-Buttons erscheinen jetzt auch auf editierbaren Seitenersatz-Dokumenten, `MainWindow` dispatcht Install/Reset nach Dokumentart, Read-only-Dokument „Seitenersatz (System)“ zeigt den Guest-Selector; i18n DE/EN; neuer Core-Getter `PageFaultHandler.getVictimSelector()`.
- Testnotiz: `VictimModuleInstallerTest` (Guest-FIFO gleich Java-FIFO inkl. Modul-Zählvariable, Fallback-Nachricht bei ungültigem Index, Reset, Build-Guards); Sichtbarkeit der Modul-Buttons in `MachineViewsTest`; `mvn verify` und Swing-Smoke unter Xvfb grün.
- Abgrenzung: Trap-Handler folgen als GUI-6b.
- Fix (Review-Meldung): Installation auf Maschinen ohne Frame-Pool (Default-Maschine einer frischen GUI-Sitzung) warf eine NullPointerException; `VictimModuleInstaller.install` meldet jetzt vor der Änderung eine verständliche Fehlermeldung („machine has no frame pool …“), Regressionstest ergänzt.
- Fix (Review-Meldung): Die read-only System-Dokumente „Scheduler (System)“ und „Seitenersatz (System)“ blendeten fälschlich die Modul-Buttons ein, weil `MachineViews.selectDocument` nur die Dokumentart prüfte. Auf read-only Dokumenten waren „Neu…“/„Öffnen…“/„Prüfen“ deaktiviert und „Zurücksetzen“ aktiv — der Eindruck „Buttons reagieren nicht“. Modul-Buttons erscheinen jetzt nur noch auf editierbaren Modul-Dokumenten; Regressionstest in `MachineViewsTest` ergänzt.
- Fix (Review-Meldung): Der Projektbaum war anfangs zu schmal für lange Systemdokument-Namen wie „Trap-Handler (System)“. Die initiale Breite wurde auf 280 Pixel erhöht; der Layout-Test prüft jetzt zusätzlich die vollständige Sichtbarkeit aller Baumzeilen.
- Review-Nachbesserung nach Abnahme: Die redundanten Buttons „Neu…“/„Öffnen…“ wurden aus der Editor-Toolbar entfernt; das Anlegen und Importieren von Dokumenten bleibt im Projektbaum verfügbar. Editor- und Projektbaum-Tests sind entsprechend ergänzt.

Jede Phase endet mit `mvn -q verify`, gezielten Tests und einem Swing-Smoke-Test. Eine Phase gilt erst nach der jeweiligen Abnahme als erledigt.

## Offene Fragen des Agenten

- (Aufgabe, Frage, gewählte konservative Zwischenlösung)
- (T3.2, Semantik injizierbarer TLB-Fehlschläge: erzwungener Miss oder gefälschte Fehlfunktion?, Zwischenlösung: Lookup gibt forced miss zurück, Page Walk antwortet trotzdem — Maschine bleibt korrekt, Miss-Pfad nur observierbar.)
- (T3.3, Statuskodierung des Swap-Geräts nicht spezifiziert, Zwischenlösung: 0=ok, 1=ungültiger Slot, 2=ungültiger Rahmen, 3=ungültiges Kommando; StatusRegister lesbar.)
- (T3.3, wie meldet der Kernel unbedienbare Seitenfehler an die Anwendung?, Zwischenlösung: UnservedPageFaultException (RuntimeException) aus step(), typischer Cause + cr2 + Fehlercode; Maschine stellt vorher den unterbrochenen Kontext wieder her.)
- (T4.1, Einsprungadresse nicht spezifiziert, Zwischenlösung: entry = virtuelle Adresse des ersten Segments; keine `entry`-Direktive.)
- (T4.1, Kommentare und Section-Namen nicht festgelegt, Zwischenlösung: Kommentare ab `;`, nur `.text`/`.data`; `org` setzt den Location-Counter absolut; movzx/movsx tragen optionales `byte`/`word`-Schlüsselwort, Default 8 Bit.)
- (T4.2, Default-Parameter des Loaders nicht spezifiziert, Zwischenlösung: RAM 64 MiB (Minimum 1 MiB), 1024 Swap-Slots, User-Stack 4 Seiten, Kernel-Stack 2 Seiten; IDT/Park-Seite direkt nach den Segmenten.)
- (T4.2, Kernel-Direktabbildung: voller RAM unter 0xC0000000, MMIO-Seiten identisch gemappt (Konsole nutzerlesbar, Timer/Swap nur Kernel); Boot-Info-Seite 0xC0001000 wird erst in T5.1 gefüllt.)
- (T5.1, IDT- und Park-Seite brauchen feste Adressen über alle Prozesse, Zwischenlösung: reservierte Seiten 0x003FE000/0x003FF000 unterhalb des konventionellen .text; Programme, die dorthin `org`en, kollidieren.)
- (T5.1, Kernel-Registerwrite beim Kontextwechsel erscheint nicht im CPU-Ereignisstrom (direkte Setter, §6 verlangt Ereignisse), Zwischenlösung: Golden-Test dokumentiert den sichtbaren Trap-Push/Restore; eigene Kernel-Ereignisse ggf. mit der Beobachtungsschicht (M7).)
- (T5.1, Loader-API für Multiple Prozesse: getPageDirectory()/getKernelStackTop() entfallen (Single-Prozess-Konzepte), load() gibt das erste Process zurück, Frame-Pool ab 0x2000 (Boot-Info bei 0x1000), maxProcesses default 64.)
- (T5.2, Dispatch erzwingt IF in den wiederaufgenommenen Flags (Ring 3 kann kein `sti`, sonst könnte der Timer sleep nicht wecken); der T5.1-Golden-Test bleibt unverändert (12 Ereignisse), weil Kernel-Registerwrites den CPU-Ereignisstrom nicht sehen (siehe oben).)
- (T5.2, Unbekannte Syscall-Nummer beendet den Prozess mit exit 0xFF und faultVector 0x80; write mit ungültiger Adresse endet wie ein Seitenfehler (faultVector 14). Konservative Zwischenlösung, Genauigkeit bitte in T5.3/Review klären.)
- (T5.2, Java-Fehlerhandler für 0/6/13/14 vs. T3.3 PageFaultHandler: der Kernel-Handler gilt nur für Ring-3-Faults, Ring-0-Faults werfen IllegalStateException (Kernel-Bug). IDT-Gast-Handler hätten Vorrang (AGENTS.md 3.3).)
- (T5.2, idle() taktet die Geräte weiter (ein wartender CPU darf den Timer nicht blockieren); run() bricht bei WAITING ohne ausstehenden Interrupt ab, das Testskript ruft idle() auf.)
- (T5.3, Zeitscheibe = Timer-Periode: der Loader setzt keinen Default-Reload, Tests konfigurieren `timer.setReload(quantum)` plus enable; jeder Timer-Interrupt preemptet jetzt (Round Robin).)
- (T5.3, Timing-Attribution: ein Dispatch innerhalb eines Liefer-Schritts bucht dessen Takt dem hereinkommenden Prozess; die Invariante `turnaround = run + wait + blocked` ist getestet, feingranulare Abrechnung folgt mit der UI-Statistik.)
- (T5.4, Snapshot-Format ist versionsbehaftet (Magic `SYSS`, Version 1); Dateizugriff liegt absichtlich im UI-Modul (AGENTS.md 3.2), MachineSnapshot arbeitet nur auf `byte[]`. Breakpoints und Haltepunkte reisen mit.)
- (T6.1, Kommentar- und Escape-Sequences in SysC nicht spezifiziert (AGENTS.md 5 nennt keine), Zwischenlösung: keine Kommentare, keine Escapes; `asm`-Zeilen gehen roh durch. Bei Bedarf in M9 ergänzen.)
- (T6.2, Nicht-Void-Funktionen brauchen mindestens ein `return` mit Wert; Funktionen, die nur in Endlosschleifen laufen (`for(;;)`), werden abgelehnt. Konservative Zwischenlösung ohne Pfadanalyse.)
- (T6.2, Globale Initialisierer nur als Konstanten (Zahl, Zeichen, String für `char*`, negierte Zahl); `&global` wird abgelehnt. Konservative Zwischenlösung.)
- (T6.2, Pointer-Arithmetik (`p+1`, `p-q`) ist erlaubt und wird in T6.4 mit Elementgröße skaliert; Vorzeichenlose Pointer-Vergleiche sind eine Codegen-Entscheidung (jb/ja), keine Prüfung.)
- (T6.3, Lokale Variablen werden nicht null gesetzt (C-Semantik); wer uninitialisierte Locals liest, bekommt Stack-Reste. Golden-Tests lesen nur initisierte Variablen.)
- (T6.4, Codegen-Fix: lokale Arrays belegen jetzt elementweise Slots (vorher ein Slot, was ebp und die Ret-Adresse überschrieb). Aufrufkonvention und asm-Zugriff auf Globale stehen in `docs/sysc-codegen.md`.)
- (T6.5, Fix: `iret` las den User-Stack nach dem CPL-Wechsel (Ring-3-Rückkehr faultete auf dem Kernel-Stack); jetzt davor. Adressen werden als unsigned 32-Bit behandelt: `org`, Layout-Counter und Segment-Guards akzeptieren Kernel-Adressen (Modul-Region 0xE0000000, siehe `docs/sysc-codegen.md` §10).)
- (T6.5, Kernel-Module werden nach `load()` installiert; die Wechselwirkung mit Snapshot-Wiederherstellung (T5.4) und erneutem `load()` ist ungeklärt — ein wiederhergestellter Snapshot verlinkt Modul-Tabellen für neue Prozesse ggf. nicht neu. Bitte in M7/Review klären.)
- (T6.6a, Flusht jeder `cr3`-Write den TLB oder nur ein Write mit geändertem Wert?, Zwischenlösung: jeder Write flushed (wie beim 80386, der `cr3` immer neu lädt); bei Bedarf auf "nur bei Änderung" umstellen.)
- (T6.6, `page_victim` liefert einen Kandidaten-Index (0..n-1), keine Rahmen- oder Seitenadresse; die vier Arrays sind parallel und in Ladereihenfolge. Konservative Auslegung von §3.3; Vertrag in `docs/upcalls.md` §6.)
- (T6.6, `sched_pick`-Gültigkeit: §3.3 nennt nur "PID ist ready"; zusätzlich erlaubt `current` (laufenden Prozess behalten) und `-1` (niemand bereit), weil Timer-/Yield-Pfade `-1` als "CPU behalten" lesen. Vom Auftraggeber bestätigt. Siehe `docs/upcalls.md` §3.)
- (T6.6, Der Java-`PageFaultHandler` schlüsselt Seiten über die virtuelle Seitennummer auf (ein Adressraum). Zwei Prozesse mit derselben Seitennummer kollidierten; die Swap-Tests laufen deshalb single-prozess. Mit dem Auftraggeber bestätigt: bewusst in M8 verschoben (dann Mehr-Adressraum-Handler).)
- (T6.6, Während eines Upcalls sind die Vektoren {0,6,13,14} maskiert (IDT-Eintrag non-present, Java-Handler ersetzt), damit ein Fehler im Gast nie einen Gast-Handler rekursiv trifft. Vektor-Auswahl konservativ; Vertrag in `docs/upcalls.md` §5.)
- (T6.6, Golden-Test-Änderung nach §7.3: `PagingSwapGoldenTest.moreVirtualPagesThanFramesRunWithoutDataLoss` erwartete `getFrameOf(DATA0_P)==0x7000`; der alte Wert kodierte einen Doppelbeleg-Bug (zwei Seiten auf einem Rahmen, den `evict()` doppelt herausgab). Nach dem Fix belegt Seite 2 legit 0x7000 und die nächste Verdrängung gibt 0x8000 frei — Erwartung jetzt 0x8000; Regressionstest `PageFaultHandlerVictimTest.aFaultAfterAnEvictionGetsItsOwnFrame` ergänzt.)
- (T6.6, Fix: Der Assembler fügte für ein Modul ohne `.data`-Inhalt ein leeres Segment bei VA 0 an (Guard `data.base >= 0` ist immer wahr, da `base` default 0 ist); der Kernel-Modul-Loader wies es ab ("leaves kernel space"). Jetzt wird `.data` nur bei `data.baseSet` (tatsächlich beschriebene Bytes) angehängt. Dummy-Globale in den Tests entfallen; Regressionstest `AssemblerTest.omitsEmptyDataSegment`.)
- (T7.1, FlatLaf 3.4.1 (AGENTS 2.6 erlaubt, keine Transitiv-Abhängigkeiten) trägt Hell/Dunkel; Logik liegt headless im ViewModel und ist unit-getestet, Swing bleibt dünne Schicht; Locale wird auf de/en normalisiert; Session = Magic "SES1" + Version + Sprache + Theme + Snapshot, Dateizugriff im UI-Modul (AGENTS 3.2).)
- (T7.2, Eigener nebenwirkungsfreier Page-Walk (`MemoryReader`) statt `Mmu.translateAddress`, das A/D-Bits und den TLB ändert und bei nicht-präsenten Seiten wirft. Der Loader liefert nach `load()` keine Symbole, die Disassembly zeigt daher Zieladressen statt Namen (`setSymbols` vorbereitet). Beobachtungslesungen der Ansichten (Hexdump/Disassembly/Stack) laufen über `PhysicalMemory.readByte/readWord` und feuern `MemoryAccessEvent` — in T7.2 harmlos (keine Listener), die Ereignisliste in T7.3 muss eigene UI-Lesungen ausblenden. Die Default-Maschine lädt ein kleines Beispielprogramm, damit die Ansichten Inhalt haben.)
- (T7.3, Executor mit 10-ms-Batches, Tempo 1..10000 (Default 100, inkl. Idle-Takte); Views formatieren unter Read-Lock Snapshots, UI-Lesungen bleiben ereignisfrei. Mikroschritt nur nach manuellem Step, Resume führt die aktuelle Haltepunkt-Instruktion einmal aus, Reset erhält Sprache/Theme/aktuelle Breakpoints; Ereignisliste Ring 100000 mit Art-/Textfilter. Das Beispiel schleift über das ganze Programm, damit Run sichtbare Register-/Ereignisänderungen erzeugt; der Symboltest erwartet entsprechend `jmp start`.)
- (T8.1, Baumumfang und Invalidierung beim Editieren nicht festgelegt, konservative Zwischenlösung: alle 1024 PDE und unter jedem nicht-leeren PDE alle 1024 PTE; P/RW/US/A/D/SW editierbar, kein automatischer Flush. Die Ansicht folgt Kontextwechseln; eine manuelle Prozessauswahl bleibt bis zum nächsten Wechsel stabil, eine sichtbare Fault-Ursache bleibt dagegen gepinnt, bis der Nutzer ausdrücklich einen nicht mit Fault beendeten Prozess wählt.)
- (T8.2, Laufzeit-Rahmenzahl und Poolzustand in Snapshots nicht spezifiziert, konservative Zwischenlösung: expliziter Neuaufbau aus den retenierten Programmen mit Erhalt von Breakpoints/Sprache/Theme; `MachineSnapshot.restore` ohne Program-Objekte lehnt den Rebuild ab. Der bestehende Snapshot serialisiert die Java-Handler-Buchführung nicht; diese offene Einschränkung ist in `docs/replacement.md` benannt. Der Pool-Rebuild erhält zudem keine Gast-Kernelmodule, eigenen IDT-/Scheduler-/Victim-Handler oder Timer-Einstellungen; Apply/Reset und Reset-Tooltip weisen zweisprachig darauf hin.)

- (T9.2, Assembler akzeptiert `movzx`/`movsx` mit `word` auch bei Registerquellen, die CPU löst dafür aber #UD aus; 16-Bit-Speicherquellen sind gültig?, Zwischenlösung: Handbuch unterscheidet Register- und Speicherquellen und weist auf das Laufzeit-#UD hin; Assembler/ISA später angleichen.)
- (GUI-6a, Install-Button für Seitenersatz-Module auf Maschinen ohne Frame-Pool: deaktivieren oder Fehlermeldung beim Klick?, Zwischenlösung: Fehlermeldung beim Klick (verständlich, Maschine unverändert); Deaktivierung inkl. Hinweis im Tooltip ggf. mit GUI-6b.)
- (T9.2, `docs/ISA.md` nennt bei `cmp` DIR „ignoriert“, die CPU wertet DIR jedoch zur Subtraktionsreihenfolge aus?, Zwischenlösung: Das Handbuch beschreibt nur Operanden und Flags; die ISA-Dokumentation sollte vor einer genaueren DIR-Beschreibung angeglichen werden.)
- (T9.2, EBNF erlaubt im `for`-Initialisierer nur einen Ausdruck, Parser und Codegenerator akzeptieren auch Deklarationen?, Zwischenlösung: Handbuch beschreibt das implementierte Deklarationsverhalten; EBNF später angleichen.)
- (T9.2, Einstiegsadresse ist die Basis des ersten Segments, nicht automatisch `start`/`_start`?, Zwischenlösung: Handbuch dokumentiert das tatsächliche Loader-Verhalten und platziert Entry-Code zuerst.)
- (T9.2, Assembler-Syntax für Basisregister und Kernel-`org` ist nicht in ISA.md beschrieben?, Zwischenlösung: Handbuch nennt Basisregister zuerst und Kerneladressen als einzelnes `org`-Literal; ISA.md später ergänzen.)
- (T9.2, SysC-Lexer akzeptiert Backslash als normales Zeichen, EBNF schließt es aus; Escapes existieren nicht?, Zwischenlösung: Handbuch dokumentiert bewusst keine Escape-Sequenzen und keine Kommentare.)
- (GUI-3, Build auslösen bei reinem Sprachwechsel ohne Textänderung?, Zwischenlösung: ja, weil sich die Build-Sprache ändert; weiterhin erst auf Step/Start, nicht automatisch beim Umschalten.)
- (GUI-4, Soll zusätzlich der Java-Quelltext der vorhandenen Standardkomponenten read-only angezeigt werden?, Zwischenlösung: Die System-dokumente zeigen aktive Implementierung und Konfiguration, aber keinen Java-Quelltext; eine separate Java-Source-Ansicht bleibt offen.)

## Vorschläge

- (T8.2, Java-`PageFaultHandler` um ein `onProcessExit(cr3)` zum Deregistrieren beendeter Adressräume und Freigeben ihrer Rahmen ergänzen; bisher bleiben sie bis zur Verdrängung belegt, durch die prozessbezogenen Keys ist die Buchhaltung jetzt sichtbar.)
- (T5.4/T7.1, RAM-Snapshots streamen statt sie über `ByteArrayOutputStream` mit mehreren Kopien zu speichern; bei 256 MiB RAM scheiterte der `AppModel`-Start im Stresstest mit 1 GiB Heap bereits vor der T8.1-Ansicht, mit 3 GiB lief er.)
- (Aufgabe, Vorschlag, Begründung)
