# Murdoku Solver – TODO / Aufgabenliste

## P0: Sofort (bevor das Rätsel gelöst werden kann)
- [ ] LLM-Server starten (Bionic oder OpenAI-kompatibel)
- [ ] Vision-fähiges Modell laden (qwen3.8-35b-a3b-distill oder ähnlich)
- [ ] `java -jar target/murdoku-solver-1.0-SNAPSHOT.jar check` ausführen
- [ ] `extract --board tatort.png --clues hinweise.png --out work/` ausführen
- [ ] work/board.json und work/clues.json manuell prüfen (Lesefehler?)
- [ ] Bei Fehlern: Bilder + Fehlermeldung an LLM senden → Retry

## P1: Solver verbessern
- [ ] AND/OR/NOT Constraints im MurdokuSolver.checkConstraintAll() implementieren
  - Aktuell: parseClue() parst sie, aber checkConstraintAll() hat keine Logik dafür!
  - AND: alle Sub-Constraints müssen erfüllt sein
  - OR: mindestens einer muss erfüllt sein
  - NOT: Constraint darf NICHT gelten
- [ ] Solver-Debug-Ausgabe optional machen (--verbose Flag)
  - Aktuell printet jeder BACKTRACK-Schritt auf stdout → bei 6x6+ Rastern sehr laut
- [ ] ALONE_IN_ROOM als propagate()-Constraint implementieren (nicht nur checkAloneInRoom())
  - Besser: frühzeitig filtern statt erst am Ende prüfen

## P2: Robustheit
- [ ] BoardExtractor/CluesExtractor Unit-Tests schreiben
  - parseBoardJson() mit verschiedenen JSON-Eingaben testen
  - parseCluesJson() mit verschiedenen JSON-Eingaben testen
- [ ] Fehlerbehandlung für fehlende Bilder verbessern (klare Meldung)
- [ ] Timeout-Fehler abfangen und verständlich melden
- [ ] LLM-Antwort ohne JSON: klare Fehlermeldung + Vorschlag

## P3: UX / Features
- [ ] `--verbose` Flag für Solver-Debug-Ausgabe
- [ ] `--quiet` Flag für reduzierte Ausgabe
- [ ] JSON-Schema als System-Prompt (falls Server es unterstützt)
- [ ] Bilder als URLs statt Base64 senden (wenn Server URL unterstützt)
- [ ] Konfiguration per YAML statt properties
- [ ] GUI (JavaFX?) für nicht-Kommandozeilen-Nutzer

## P4: Performance
- [ ] Solver mit Bitmask-Domänen implementieren (statt Set<int[]>)
  - Bei 6x6 = 36 Felder → 36 Bits pro Person
  - AC-3 wird deutlich schneller
- [ ] Constraint-Propagation parallelisieren (wenn mehrere Personen gleichzeitig filterbar)

## P5: Dokumentation
- [ ] README.md um "Troubleshooting" erweitern
- [ ] Beispiel-Rätsel mit Lösung dokumentieren
- [ ] API-Dokumentation für BoardExtractor/CluesExtractor (Javadoc)
