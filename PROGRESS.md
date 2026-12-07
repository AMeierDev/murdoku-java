# Murdoku Solver – Fortschrittsdokumentation

## Projektstatus: BAU ABSCHLIEßEN (2026-12-07)

### Was fertig ist:
- [x] Maven-Projektstruktur mit pom.xml (LangChain4j 1.24.1, Jackson, picocli, JUnit 5)
- [x] Domain-Modelle: Board, Clue, Person, Solution, ClueType
- [x] MurdokuSolver.java – AC-3 Constraint-Propagation + Backtracking mit MRV-Heuristik
- [x] MurdokuSolverTest.java – 14 Tests (alle grün)
- [x] LlmClient.java – HTTP/1.1 Client, Base64-Bilder, JSON-Parsing, Thinking-Block-Entfernung
- [x] BoardExtractor.java – liest tatort.png → LLM → board.json
- [x] CluesExtractor.java – liest hinweise.png → LLM → clues.json
- [x] ValidationService.java – Validierung + JSON-Parser (board/clues)
- [x] BoardRenderer.java – Console-Ausgabe mit Mörder-Erkennung
- [x] CLI: check, extract, solve, run (Picocli @Command)
- [x] Main.java – Picocli Router
- [x] application.properties – Konfiguration (url, model, apiKey, timeout)
- [x] README.md – Installation + Beispiele
- [x] mvn compile: SUCCESS
- [x] mvn test: 14/14 Tests bestanden
- [x] mvn package: Fat-JAR gebaut

### Was noch fehlt (Priorität):
- [ ] LLM-Verbindung testen (check-Befehl) – erfordert laufenden lokalen Server
- [ ] Bilder extrahieren (extract-Befehl) – erfordert LLM mit Vision-Support
- [ ] Rätsel lösen (solve-Befehl) – erfordert board.json + clues.json
- [ ] Debug-Ausgabe im Solver reduzieren (zu viel stdout bei großen Rastern)
- [ ] Fehlerbehandlung für fehlende Bilder/Dateien verbessern
- [ ] Unit-Tests für BoardExtractor, CluesExtractor, ValidationService schreiben

### Bekannte Probleme / Offene Fragen:
1. **Solver-Debug-Ausgabe**: MurdokuSolver.printet BACKTRACK-Tiefe, pickMrv, propagate iter... – bei 6x6+ Rastern sehr laut. Sollte optional sein (z.B. --verbose Flag).
2. **LlmClient.chat()**: Sendet immer mit Bild (image_url). Für text-only Anfragen gibt es chatTextOnly(). BoardExtractor nutzt chat(), CluesExtractor nutzt chat().
3. **JSON-Parsing im LLM-Fallback**: extractContent() sucht "choices" → "content". Falls der Server JSON-Schema-Antworten zurückgibt, muss fallbackExtract() greifen.
4. **"neben"-Definition**: 4er-Nachbarschaft + gleicher Raum (keine Diagonalen). In BoardExtractor/CluesExtractor als Hinweis an LLM formuliert.
5. **ALONE_IN_ROOM-Logik**: Wird im Solver in checkAloneInRoom() geprüft, nicht in propagate(). Das ist korrekt – es ist eine globale Bedingung, keine lokale Constraint.

### Technische Entscheidungen:
- HTTP/1.1 explizit (JDK 21 default = HTTP/2, hängt mit lokalen Servern)
- Timeout: 600s (10 Min.) per application.properties, CLI überschreibbar
- JSON-Ausgabe: Prompting + regex extraction (kein JSON-Schema, da lokaler Server es ablehnen kann)
- Denk-Blöcke entfernen: <thinking>...</thinking> und ```xml...``` patterns
- Bilder als Base64 mit MIME-Typ senden (nicht URL)
- temperature = 0 für deterministische Ausgabe
- Max 3 Wiederholungsversuche bei ungültiger Extraktion

### Dateistruktur:
src/main/java/com/murdoku/solver/
├── Main.java                    (Picocli Router)
├── cli/
│   ├── CheckCommand.java        (--check)
│   ├── ExtractCommand.java      (--extract --board/--clues)
│   ├── SolveCommand.java        (--solve --dir)
│   └── RunCommand.java          (--run --board/--clues)
├── extraction/
│   ├── LlmClient.java           (HTTP-Client, JSON-Parsing)
│   ├── BoardExtractor.java      (tatort.png → board.json)
│   └── CluesExtractor.java      (hinweise.png → clues.json)
├── model/
│   ├── Board.java               (NxN-Raster mit Räumen/Objekten)
│   ├── Clue.java                (Constraint: IN_ROOM, BESIDE_OBJECT etc.)
│   ├── ClueType.java            (enum)
│   ├── Person.java              (Name + Hinweise)
│   └── Solution.java            (Zuweisung + findMurderer())
├── rendering/
│   └── BoardRenderer.java       (Console-Ausgabe)
├── solver/
│   └── MurdokuSolver.java       (AC-3 + Backtracking, ALLE Lösungen)
└── validation/
    └── ValidationService.java   (Validierung + JSON-Parser)

src/main/resources/application.properties
src/test/java/com/murdoku/solver/solver/MurdokuSolverTest.java
pom.xml
README.md
hinweise.png / tatort.png / regeln1.png / regeln2.png (Bilder im Root)
