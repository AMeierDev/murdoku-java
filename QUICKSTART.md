# Murdoku Solver – Quick-Start (für zukünftige Sessions)

## Kurzübersicht

Dieses Projekt löst Murdoku-Rätsel komplett lokal:
1. Bilder → LLM extrahiert JSON (board.json + clues.json)
2. JSON → Constraint-Propagation + Backtracking-Solver findet ALLE Lösungen
3. Ergebnis → Console-Ausgabe mit Mörder-Erkennung

## Schnellstart

```bash
# 1. Server starten (Bionic oder OpenAI-kompatibel)
#    Base-URL: http://localhost:1235/v1
#    Modell: qwen3.8-35b-a3b-distill (oder Vision-fähig)

# 2. Verbindung prüfen
java -jar target/murdoku-solver-1.0-SNAPSHOT.jar check

# 3. Bilder extrahieren
java -jar target/murdoku-solver-1.0-SNAPSHOT.jar extract \
    --board tatort.png --clues hinweise.png --out work/

# 4. Rätsel lösen
java -jar target/murdoku-solver-1.0-SNAPSHOT.jar solve --dir work/

# Oder alles auf einmal:
java -jar target/murdoku-solver-1.0-SNAPSHOT.jar run \
    --board tatort.png --clues hinweise.png
```

## Wichtige Dateien zum Nachschauen

| Datei | Zweck |
|-------|-------|
| PROGRESS.md | Aktueller Stand, was fertig/fehlend ist |
| TECHNICAL_DECISIONS.md | Design-Entscheidungen, Architektur |
| TODO.md | Aufgabenliste mit Prioritäten |
| QUICKSTART.md | Diese Datei – Schnellzugriff |
| README.md | Benutzer-Dokumentation |

## Wichtige Code-Dateien

| Datei | Zweck |
|-------|-------|
| solver/MurdokuSolver.java | AC-3 + Backtracking Solver (ALLE Lösungen) |
| extraction/LlmClient.java | HTTP/1.1 Client, JSON-Parsing, Base64-Bilder |
| extraction/BoardExtractor.java | tatort.png → board.json |
| extraction/CluesExtractor.java | hinweise.png → clues.json |
| validation/ValidationService.java | Validierung + JSON-Parser |
| rendering/BoardRenderer.java | Console-Ausgabe mit Mörder |
| cli/*.java | Picocli CLI (check, extract, solve, run) |

## Bekannte Probleme

1. **Solver-Debug-Ausgabe**: Sehr laut bei großen Rastern. Sollte --verbose Flag bekommen.
2. **AND/OR/NOT im Solver**: parseClue() parst sie, aber checkConstraintAll() ignoriert sie! Muss implementiert werden.
3. **ALONE_IN_ROOM**: Wird nur am Ende geprüft (checkAloneInRoom), nicht in propagate(). Besser: frühzeitig filtern.

## Nächste Session: Was als Erstes tun?

1. PROGRESS.md lesen → aktueller Stand
2. TODO.md lesen → nächste Aufgabe auswählen
3. TECHNICAL_DECISIONS.md für Architektur-Entscheidungen nachschauen
4. Code in MurdokuSolver.java oder BoardExtractor.java anpassen
5. mvn test + mvn compile ausführen

## Build-Kommandos

```bash
mvn clean compile    # Kompilieren
mvn test             # Tests (14/14 grün)
mvn package          # Fat-JAR bauen
mvn exec:java -Dexec.mainClass=com.murdoku.solver.Main -Dexec.args="check"  # CLI aufrufen
```

## LLM-Server Konfiguration (application.properties)

```properties
murdoku.llm.url=http://localhost:1235/v1
murdoku.llm.model=qwen3.8-35b-a3b-distill
murdoku.llm.apiKey=not-needed
murdoku.llm.timeoutMs=600000
murdoku.validation.maxRetries=3
```

CLI überschreibt alle Werte: --url, --model, --apiKey, --timeout
