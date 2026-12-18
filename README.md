# Sys-O-Mat

[![License: EUPL-1.2](https://img.shields.io/badge/License-EUPL--1.2-blue.svg)](LICENSE)

## Deutsch

Sys-O-Mat ist ein interaktiver Simulator für Betriebssystem-Interna für die
Lehre an der HAW Hamburg (Bachelor und Master). Ein simulierter Rechner
(Prozessor mit MMU, Speicher, Geräte) ist das gemeinsame Fundament für
Lernmodule zu Speicherverwaltung, Scheduling und Synchronisation.

Studierende schreiben Programme in der Lernsprache **SysC**, betrachten den
erzeugten Assembler und beobachten und manipulieren Maschine und
Betriebssystem Schritt für Schritt: Instruktionsschritt, Mikroschritt,
Register-, Speicher-, Seitentabellen- und Geräteansichten.

Die Software ist eine didaktische Spielwiese. Geführte Aufgaben entstehen
außerhalb der Software durch Aufgabenblätter der Lehrenden; die Software
selbst bietet keine Aufgaben- oder Bewertungsfunktionen.

### Module

| Modul | Inhalt |
|---|---|
| `sysomat-core` | Maschine und Standard-Betriebssystem, headless, pures Java |
| `sysomat-lang` | Assembler, Loader, SysC-Compiler |
| `sysomat-ui` | Swing-Oberfläche, dünne Schicht über core und lang |
| `sysomat-dist` | FAT-JAR und Startskripte |

### Bauen und Starten

Voraussetzungen: JDK 21 oder neuer, Maven 3.9 oder neuer.

```sh
mvn -q verify                                # vollständiger Build
mvn -q -pl sysomat-core -am test             # Kern testen
java -jar sysomat-dist/target/sysomat.jar    # Anwendung starten
```

### Beispiele

Zwölf ausführbare Assembler- und SysC-Beispiele mit erwarteten Endzuständen
stehen in [`examples/`](examples/README.md). Die zweisprachige Übersicht
dort enthält auch den Maven-Befehl, der alle Beispiele Ende-zu-Ende prüft.

### Nutzerhandbuch

Das zweisprachige Handbuch beschreibt Installation, Bedienung, Ansichten,
Maschinenmodell, Assembler und SysC:

- [Deutsch als Markdown](docs/user-manual.md) /
  [HTML](docs/user-manual.html)
- [English as Markdown](docs/user-manual-en.md) /
  [HTML](docs/user-manual-en.html)

### Lizenz

European Union Public Licence (EUPL) v1.2, siehe [LICENSE](LICENSE).

---

## English

Sys-O-Mat is an interactive operating-system internals simulator for teaching
at HAW Hamburg (bachelor and master). A simulated computer (processor with
MMU, memory, devices) is the shared foundation for learning modules on memory
management, scheduling, and synchronisation.

Students write programs in the learning language **SysC**, inspect the
generated assembler code, and observe and manipulate the machine and the
operating system step by step: instruction step, micro-step, and views for
registers, memory, page tables, and devices.

The software is a didactic playground. Guided exercises are created outside
the software on worksheets by the instructors; the software itself provides
no exercise or grading features.

### Modules

| Module | Content |
|---|---|
| `sysomat-core` | Machine and default operating system, headless, pure Java |
| `sysomat-lang` | Assembler, loader, SysC compiler |
| `sysomat-ui` | Swing user interface, thin layer over core and lang |
| `sysomat-dist` | Fat JAR and start scripts |

### Build and run

Requirements: JDK 21 or newer, Maven 3.9 or newer.

```sh
mvn -q verify                                # full build
mvn -q -pl sysomat-core -am test             # test the kernel
java -jar sysomat-dist/target/sysomat.jar    # start the application
```

### Examples

Twelve executable Assembler and SysC examples with expected end states are
available in [`examples/`](examples/README.md). The bilingual overview there
also contains the Maven command that verifies every example end to end.

### User manual

The bilingual manual describes installation, operation, views, the machine
model, assembler, and SysC:

- [Deutsch als Markdown](docs/user-manual.md) /
  [HTML](docs/user-manual.html)
- [English as Markdown](docs/user-manual-en.md) /
  [HTML](docs/user-manual-en.html)

### License

European Union Public Licence (EUPL) v1.2, see [LICENSE](LICENSE).