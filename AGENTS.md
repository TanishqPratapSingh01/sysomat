# AGENTS.md: Sys-O-Mat

Diese Datei richtet sich an Coding-Agents (primär Mistral Vibe), die an diesem Repository arbeiten. Sie ist verbindlich. Aufgaben und Abnahmekriterien stehen in `TASKS.md`; lies diese Datei zu Beginn jeder Sitzung.

## 1. Projektüberblick

Sys-O-Mat (Paketwurzel `pub.source.sysomat`) ist ein interaktiver Simulator für Betriebssystem-Interna für die Lehre an der HAW Hamburg (Bachelor und Master). Die Software ist eine didaktische Spielwiese: Geführte Aufgaben entstehen außerhalb der Software durch Aufgabenblätter der Lehrenden. Die Software selbst bietet keine Aufgaben- oder Bewertungsfunktionen.

Ein simulierter Rechner (Prozessor mit MMU, Speicher, Geräte) ist das gemeinsame Fundament für Lernmodule (Speicherverwaltung, Scheduling, später Synchronisation). Studierende schreiben Programme in der Lernsprache SysC, betrachten den erzeugten Assembler und beobachten und manipulieren Maschine und Betriebssystem schrittweise.

## 2. Feste Randbedingungen

1. Lizenz: European Union Public Licence (EUPL) v1.2. Jede Java-Quelldatei beginnt mit dem Lizenzkopf.
2. Oberfläche: Swing. Sichtbare Texte ausschließlich zweisprachig Deutsch/Englisch über ResourceBundles (`src/main/resources/i18n`).
3. Keine Nutzeraccounts, keine Serverkomponente, keine Telemetrie. Rein clientseitig.
4. Keine proprietären Abhängigkeiten und keine Laufzeit, die das Projekt an einen Hersteller bindet (CheerpJ ist ausdrücklich nicht vorgesehen).
5. Der Produktname ist durchgängig „Sys-O-Mat“.

## 3. Architektur

### 3.1 Module

```
sysomat-core : Maschine und Standard-Betriebssystem, headless, pures Java
sysomat-lang : Assembler, Loader, SysC-Compiler (hängt nur von core ab)
sysomat-ui   : Swing-Oberfläche, dünne Schicht über core und lang
sysomat-dist : FAT-JAR und Startskripte
```

Kern-Pakete: `machine`, `machine.cpu`, `machine.mmu`, `machine.devices`, `machine.interrupts`, `kernel`, `scheduler`, `stats`; in `sysomat-lang`: `lang`, `lang.sysc`.

### 3.2 Strikte Schichten

`sysomat-core` und `sysomat-lang` sollen später ohne Anpassungen mit TeaVM (Apache 2.0) übersetzt werden können. Dort verboten:

- `java.awt`, `javax.swing`, `javafx.*`
- `java.io.File`, `java.nio.file`, `java.net`
- `Thread`, `java.util.concurrent`
- Reflection-basierte Laufzeitmagie und Logging-Frameworks mit nativen Bindungen
- `sealed`; Records in öffentlichen APIs

Beide Module werden mit `maven.compiler.release=17` gebaut, Laufzeit ist Java 21 LTS. Dateizugriffe und Taktung liegen im UI-Modul; der Kern liefert und liest Zustände als `byte[]` und führt Instruktionen auf Aufruf aus. Pakete mit dem Bestandteil `internal` sind für das UI-Modul tabu.

### 3.3 Betriebssystem: Java als Standard, durch SysC ersetzbar

Das Standard-Betriebssystem ist Java-Code im Paket `kernel`. Es läuft außerhalb der simulierten CPU, verändert die Maschine aber nur über dieselben Strukturen wie Gastcode (Seitentabellen, Trap-Frame, Geräteregister). Gastcode läuft simuliert in Ring 0 und kann Teile ersetzen:

| Teil | Ersatz in SysC | Mechanismus |
|---|---|---|
| Scheduler | `int sched_pick(int current, int* ready, int n)` liefert eine PID | Upcall |
| Seitenersatz | `int page_victim(int n, int* page, int* loaded_at, int* last_access, int* accessed)` liefert einen Rahmenindex | Upcall |
| Trap-Handler (auch Page Fault, Timer, Syscall) | `__interrupt(vektor)`-Funktion | IDT-Eintrag |

Regeln:

- **Dispatch:** Ist der IDT-Eintrag eines Vektors präsent, läuft der Gast-Handler. Sonst läuft der Java-Handler, falls registriert. Sonst entsteht #GP. Ringwechsel und Trap-Frame sind in beiden Fällen identisch.
- **Upcall:** Der Java-Kern ruft die Gastfunktion in Ring 0 mit IF=0 auf dem Kernel-Stack auf, mit begrenztem Instruktionsbudget (Default 100.000). Er prüft das Ergebnis (PID ist ready, Rahmen ist verdrängbar). Bei ungültigem Ergebnis, Exception oder Budgetüberschreitung entscheidet die Java-Standardstrategie, und ein Ereignis meldet den Grund.
- **Schutzumfang:** Geprüft werden nur Entscheidungen. Ring-0-Gastcode kann Speicher beschädigen; die Maschine geht dann definiert in den Zustand „crashed“ oder liefert sichtbar falsches Verhalten. Die Java-Anwendung selbst darf dabei nie abstürzen.
- **Page-Fault-Handler im Gast:** Er verwaltet den Rahmenpool selbst. Er nutzt die Boot-Info-Seite und das Swap-Gerät und kann optional `void on_process_exit(int pid)` bereitstellen.

`last_access` und `loaded_at` sind Wissen des Simulators, das echte Hardware nicht liefert (nötig für exaktes LRU). Die Dokumentation muss das benennen.

## 4. Maschinenmodell (Profil EDU32, verbindlich)

EDU32 ist ein vereinfachtes, am 80386 orientiertes Profil. Ein korrekt simulierter 80386 ist eine spätere Ausbaustufe und wird jetzt **nicht** implementiert. Vorbereitung darauf: Die CPU liegt hinter der Schnittstelle `machine.cpu.Cpu`; wo möglich gelten die Namen, Bitpositionen und Vektornummern des 80386; jede Abweichung steht in `docs/ISA.md`.

### 4.1 Register

- `eax`, `ebx`, `ecx`, `edx` (mit Low-Byte-Aliasen `al`, `bl`, `cl`, `dl`), `ebp`, `esp`, `eip`
- `eflags`: CF (Bit 0), ZF (6), SF (7), IF (9), OF (11)
- `cr0` (PG = Bit 31), `cr2` (Fehleradresse), `cr3` (Seitenverzeichnis), `idtr`
- `ksp`: Kernel-Stackpointer für den Wechsel von Ring 3 nach Ring 0 (Abweichung: ersetzt das TSS)
- CPL: 0 oder 3

Keine Segmentierung, kein GDT. `esi` und `edi` sind nicht Teil von EDU32.

### 4.2 Instruktionen

| Gruppe | Instruktionen |
|---|---|
| Transfer | `mov`, `movzx`, `movsx`, `lea`, `xchg`, `push`, `pop` |
| Arithmetik | `add`, `sub`, `inc`, `dec`, `neg`, `imul` (zwei Operanden), `div`, `idiv`, `cdq`, `cmp` |
| Logik | `and`, `or`, `xor`, `not`, `test`, `shl`, `shr`, `sar` |
| Sprünge | `jmp`, `je`, `jne`, `jl`, `jg`, `jle`, `jge`, `ja`, `jae`, `jb`, `jbe`, `call`, `ret` |
| System | `int`, `iret`, `hlt`, `cli`, `sti`, `lidt`, `in`, `out`, `nop` |

- Operandenbreite ist 32 Bit. 8-Bit-Zugriffe nur über `movzx`/`movsx` (Laden) und `mov [mem], al|bl|cl|dl` (Speichern).
- Speicheroperanden: `[disp]`, `[base]`, `[base+disp]`, `[base+index*1|2|4+disp]`. Sofortwerte 32 Bit.
- `div`, `idiv`, `cdq` arbeiten wie beim 80386 auf `edx:eax`. Division durch null und Quotientenüberlauf lösen #DE aus.
- Instruktionen haben eine feste Länge von 16 Byte und sind 16-Byte-ausgerichtet (Abweichung), kreuzen also keine Seitengrenze.
- Kein BCD, keine String-Befehle, keine FPU.

**Privilegiert (in Ring 3 → #GP):** `hlt`, `cli`, `sti`, `iret` (Abweichung), `lidt`, `in`, `out`, `mov` von und zu `cr0`, `cr2`, `cr3`, `ksp`.

`int n` ist aus Ring 3 erlaubt, wenn das Gate (IDT-Eintrag oder Java-Registrierung) DPL 3 hat, sonst #GP.

`hlt` mit IF=1 wartet auf den nächsten Interrupt. `hlt` mit IF=0 stoppt die Maschine. Benutzerprogramme enden mit dem Syscall `exit`.

### 4.3 Exceptions und Interrupts

- IDT mit 256 Einträgen zu je 8 Byte: Handleradresse (4), Flags (4: Bit 0 present, Bits 1–2 DPL). Abweichung vom Gate-Format des 80386.
- Vektoren: 0–31 Exceptions (0 #DE, 6 #UD, 8 #DF, 13 #GP, 14 #PF), 32–47 Geräte (32 Timer), 0x80 Syscall (DPL 3).
- Trap-Frame wie beim 80386. Bei Ringwechsel: `ss`, `esp`, `eflags`, `cs`, `eip`; ohne Ringwechsel: `eflags`, `cs`, `eip`. `cs`/`ss` sind Pseudo-Selektoren (Kernel 0x08/0x10, User 0x1B/0x23).
- Fehlercode nur bei 8, 13, 14. #PF: Bit 0 Schutzverletzung (sonst nicht präsent), Bit 1 Schreibzugriff, Bit 2 aus Ring 3. #GP: 0, bei IDT-bezogenen Fehlern `vektor*8+2`.
- Jeder Eintritt löscht IF; `iret` stellt `eflags` wieder her.
- Exceptions sind präzise: Die auslösende Instruktion hinterlässt keine Teiländerungen, `eip` zeigt auf sie, nach `iret` wird sie wiederholt. Bei `int` zeigt `eip` auf die Folgeinstruktion.
- Scheitert die Zustellung einer Exception, folgt #DF; scheitert auch diese, ist die Maschine „crashed“.
- Interrupts werden nur zwischen Instruktionen angenommen, bei mehreren zuerst der niedrigste Vektor.

### 4.4 Speicher und MMU

- Physischer RAM konfigurierbar (Default 64 MiB, maximal 256 MiB), Little Endian.
- Zweistufiges Paging wie beim 80386: 4-KiB-Seiten, 4-Byte-Einträge. Bits: P (0), R/W (1), U/S (2), A (5), D (6), Rahmenadresse (31–12).
- Ausgelagerte Seite: P=0, Bit 9 = „swapped“, Bits 31–12 = Swap-Slot.
- Wie beim 80386 ignoriert Ring 0 das R/W-Bit.
- TLB: vollassoziativ, Default 16 Einträge, FIFO-Ersatz. Invalidierung ausschließlich durch Schreiben von `cr3` (kein `invlpg`, das es erst ab dem 80486 gibt). Nicht präsente Einträge werden nie gecacht. Der erste Schreibzugriff über einen Eintrag mit D=0 setzt D in der Seitentabelle. Wer A-Bits löscht, muss den TLB leeren.

Virtuelles Layout eines Prozesses:

| Adresse | Inhalt | U/S |
|---|---|---|
| `0x00400000` | `.text`, ab der nächsten Seitengrenze `.data` | User |
| unterhalb `0xBFFFF000` | Stack, abwärts wachsend | User |
| ab `0xC0000000` | Direktabbildung des physischen RAM (Kernel-Code, Kernel-Stacks, Seitentabellen) | Kernel |
| `0xC0001000` | Boot-Info-Seite: Poolbeginn, Poolgröße, Anzahl Swap-Slots, maximale Prozesszahl, `cr3` je PID | Kernel |
| `0xF0000000` | Timer (MMIO) | Kernel |
| `0xF0001000` | Konsole (MMIO) | User |
| `0xF0002000` | Swap-Gerät (MMIO) | Kernel |

Bei PG=0 gilt virtuell = physisch, ohne Seitenschutz. Prozesse in Ring 3 laufen immer mit PG=1.

### 4.5 Geräte

Jedes Register ist über Port (`in`/`out`, nur Ring 0) **und** MMIO mit identischer Wirkung erreichbar. Zugriffe sind 32 Bit. Syntax: `in eax, port`, `out port, eax`; `port` ist ein Sofortwert oder `edx`. Ring-3-Code erreicht nur die Konsole, und zwar per MMIO.

| Gerät | Register | Port | MMIO |
|---|---|---|---|
| Timer | Reload (Instruktionen) | 0x40 | `0xF0000000` |
| Timer | Control (Bit 0 enable) | 0x41 | `0xF0000004` |
| Timer | Restzähler (nur lesen) | 0x42 | `0xF0000008` |
| Konsole | Daten (Zeichen ausgeben) | 0x60 | `0xF0001000` |
| Konsole | Status | 0x61 | `0xF0001004` |
| Swap | Slot | 0x70 | `0xF0002000` |
| Swap | physische Rahmenadresse | 0x71 | `0xF0002004` |
| Swap | Kommando (1 einlesen, 2 auslagern) | 0x72 | `0xF0002008` |
| Swap | Status | 0x73 | `0xF000200C` |

Swap-Kommandos wirken synchron mit dem Schreibzugriff. Tastatureingabe ist Backlog.

### 4.6 Prozesse und Syscalls

`int 0x80`, Nummer in `eax`, Argumente in `ebx`, `ecx`, Ergebnis in `eax`:

| Nr. | Syscall | Wirkung |
|---|---|---|
| 1 | `exit(code)` | Prozess → terminated |
| 2 | `write(addr, len)` | Ausgabe auf die Konsole |
| 3 | `yield()` | Prozessor abgeben |
| 4 | `sleep(ticks)` | Prozess → blocked für `ticks` Timer-Interrupts |

#DE, #UD, #GP und ungültige Seitenzugriffe aus Ring 3 beenden den Prozess mit sichtbarer Ursache. Ist kein Prozess ready, wartet die CPU mit `hlt` (IF=1). Sind alle beendet, stoppt die Maschine.

### 4.7 Determinismus

Die logische Zeit zählt ausgeführte Instruktionen und Leerlauftakte, nie die Wanduhr. Gleicher Startzustand, gleiche Konfiguration (inklusive Seed) und gleiches Ablaufprotokoll (externe Eingriffe mit logischem Zeitstempel) ergeben die identische Ereignisfolge.

## 5. Programmiermodell

- **Assembler:** Mnemonik aus 4.2, Labels, `section .text|.data`, `org`, `db`, `dw` (16 Bit), `dd` (32 Bit), `equ`.
- **Binärformat:** Magic `SYSO`, Version, Einsprungadresse, Segmentliste (virtuelle Adresse, Größe, Flags, Daten).
- **SysC, Stufe 1:** Typen `int` (32 Bit mit Vorzeichen), `char` (8 Bit), `void`, Zeiger, eindimensionale Arrays, String-Literale. Kein `struct`, kein `unsigned`, kein `float`. Globale und lokale Variablen, `if`/`while`/`for`/`return`, Funktionen, arithmetische, logische, Bit- und Vergleichsoperatoren. Zeigervergleiche sind vorzeichenlos. Attribute `__interrupt(n)` und `__kernel`, Blöcke `asm { ... }` (Zugriff auf globale Variablen per Name, nicht auf lokale).
- **Aufrufkonvention:** Argumente von rechts nach links auf den Stack, Aufrufer räumt ab, Ergebnis in `eax`, `ebx` und `ebp` sichert die aufgerufene Funktion.
- **Listing:** Der erzeugte Assembler ist kommentiert, jede Zeile ist auf eine Quellzeile zurückführbar.

## 6. Beobachtung und Steuerung

- Der Kern meldet jeden zustandsrelevanten Schritt als Ereignis mit den geänderten Werten (alt/neu), nicht mit Zustandskopien.
- Steuerung: Instruktionsschritt, Mikroschritt (Durchgehen der Ereignisse einer Instruktion in der Anzeige; die Ausführung bleibt atomar), Run/Pause, Tempo, Reset, Haltepunkte, Speichern und Laden des vollständigen Maschinenzustands.
- Statistik: Durchsatz, Verweil- und Wartezeit, Seitenfehlerrate, TLB-Trefferquote, Working-Set-Verlauf. Export als CSV und PNG.

## 7. Arbeitsweise

1. Bearbeite **eine Aufgabe pro Sitzung**, in der Reihenfolge aus `TASKS.md`. Danach ein Commit mit der Aufgaben-ID, kurzer Bericht, Stopp für das Review.
2. Keine Erweiterungen über `TASKS.md` hinaus. Vorschläge kommen in den Abschnitt „Vorschläge“.
3. Bestehende Tests und Golden-Dateien werden nicht geändert, gelöscht oder deaktiviert, nur damit der Build grün wird. Ist ein Test falsch, begründe die Änderung in `TASKS.md`.
4. Kennungen, Kommentare und JavaDoc auf Englisch. README und Nutzerhandbuch zweisprachig. `TASKS.md`-Einträge auf Deutsch.
5. JUnit 5. Jede Kernkomponente hat Unit-Tests, Maschinenabläufe zusätzlich Golden-Tests mit erwarteter Ereignisfolge. UI-Logik liegt in testbaren ViewModels.
6. Nur notwendige Abhängigkeiten. Im Kern keine UI-Bibliotheken; FlatLaf im UI-Modul ist erlaubt.
7. Fachliche Fehler als typisierte Exceptions, keine leeren `catch`-Blöcke.
8. Jeder Abschlussbericht enthält eine Schritt-für-Schritt-Anleitung, mit der der Auftraggeber die Änderungen selbst verifizieren kann (Befehle, Tests, manueller GUI-Weg).
9. Bei Mehrdeutigkeit oder Widerspruch: nicht eigenmächtig entscheiden. Frage unter „Offene Fragen“ in `TASKS.md` eintragen, kleine konservative Zwischenlösung wählen, keine Architekturexperimente.

Befehle:

```
mvn -q verify                                            # vollständiger Build
mvn -q -pl sysomat-core -am test                         # Kern testen
java -jar sysomat-dist/target/sysomat.jar                # Anwendung starten (ab T7.1)
```

## 8. Definition of Done

1. Alle Abnahmekriterien erfüllt, Abhängigkeiten erledigt.
2. `mvn -q verify` grün, keine Compiler-Warnungen in `core` und `lang` (`-Xlint:all -Werror`).
3. Tests für neue Kernklassen, JavaDoc für öffentliche APIs, zweisprachige Oberflächentexte.
4. Architekturprüfung aus T0.2 grün.
5. Checkbox in `TASKS.md` gesetzt, Notiz von höchstens zwei Zeilen ergänzt.
