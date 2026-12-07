# Murdoku Solver – Technische Entscheidungen & Design-Dokumente

## 1. Constraint-Propagation vs. Backtracking

### Warum AC-3 + Backtracking?
- **AC-3** reduziert Domänen iterativ bis Fixpunkt (keine unnötigen Suchäste)
- **Backtracking mit MRV** wählt die Person mit kleinster Domain zuerst → frühe Fehlererkennung
- **Forward Checking**: Nach jeder Zuweisung werden Domänen der verbleibenden Personen gefiltert
- Findet ALLE Lösungen (nicht nur eine) – wichtig für Lesefehler-Erkennung (>1 Lösung = Problem!)

### Warum nicht nur Backtracking?
AC-3 reduziert die Suchraumgröße drastisch. Bei einem 6x6-Raster mit 7 Personen:
- Ohne AC-3: ~7^36 ≈ 5×10^30 Möglichkeiten (theoretisch)
- Mit AC-3 + MRV: oft < 1000 Knoten

### Warum ALLE Lösungen?
Ein Murdoku-Rätsel hat genau eine Lösung. Wenn der Solver >1 findet, ist ein Hinweis falsch gelesen worden. Das muss dem Benutzer gemeldet werden.

## 2. "neben" = adjacent + gleicher Raum (4er-Nachbarschaft)

Die Regeln-Bilder regeln:
- "neben X" bedeutet: direkt benachbart (oben/unten/links/rechts) UND im selben Raum wie X
- Keine Diagonalen!
- Wenn ein Feld am Rand eines Raums liegt, kann es nur in Richtung des Raums "neben" sein

Implementierung in Board.getCellsWithObject():
```java
// Prüfe 4er-Nachbarschaft + gleicher Raum
int[] dr = {-1, 1, 0, 0}, dc = {0, 0, -1, 1};
for (int d = 0; d < 4; d++) {
    int nr = r + dr[d], nc = c + dc[d];
    if (nr >= 0 && nr < size && nc >= 0 && nc < size)
        if (objectAt[nr*size+nc] == objName && roomId(nr,nc).equals(roomId(r,c)))
            return true;
}
```

## 2b. Belegbarkeit: blockierende Objekt-Typen (Nutzer-Regel)

**Regel:** Auf folgenden Objekt-Typen kann NIE eine Person stehen:
Regal, Tisch, Computer, Pflanze, Strauch, Baum, Tiere, Feuer, Stein.
(Belegbar u.a.: Teppich, Stuhl, leere Felder – Teppich vom Nutzer bestätigt.)

**Implementierung:** `BoardObject` trägt ein `occupiable`-Flag; `Board.isBelegbar()`
erzwingt die Regel zentral. Dadurch kann auch eine falsche `canBeOccupied`-Angabe
der LLM-Extraktion in board.json das Rätsel nicht verfälschen – die Regel gilt
immer, unabhängig von extrahierten Daten. Unbekannte Objekt-Typen (UNBEKANNT)
blockieren nicht, damit neue Objekt-Typen das Rätsel nicht falsche unlösbar machen.
Offene Frage: Sofa, Buch, Kerze, Blumentopf, Uhr, Gemälde, Teppich (klein) –
aktuell belegbar; Nutzer soll die Liste ggf. ergänzen ("es gibt bestimmt noch
weitere").

## 3. LLM-Extraktion: Board vs. Clues getrennt

### Warum zwei separate Anfragen?
1. **Board** (tatort.png): Rasterstruktur, Räume, Objekte – visuell komplex
2. **Clues** (hinweise.png): Text-basierte Hinweise zu Personen – semantisch komplex

Getrennte Anfragen:
- Bessere Prompt-Qualität pro Aufgabe
- Fehler in einem Teil können isoliert werden
- Retry-Logik pro Teil unabhängig

### Prompt-Design für BoardExtractor:
- Explizit JSON-Format vorgeben (keine Markdown-Codeblöcke)
- "NUR ein JSON-Objekt zurück" – keine Erklärungen
- Regeln für canBeOccupied, Raumnamen, Objekte explizit auflisten

### Prompt-Design für CluesExtractor:
- Personennamen aus dem Bild übernehmen (nicht erfinden!)
- isVictim: true wenn rot markiert oder als "Opfer" gekennzeichnet
- UNKNOWN-Typ für nicht eindeutige Hinweise – NIE stillschweigend ignorieren!

## 4. JSON-Parsing im LLM-Fallback

### Primärer Weg: extractContent()
Sucht nach `"choices"` → `"content"` im OpenAI-kompatiblen Response. Entfernt Denk-Blöcke (`<thinking>...</thinking>` oder ```xml...```).

### Fallback: fallbackExtract()
Wenn kein content-Feld gefunden wird, sucht es das erste `{` und letzte `}` im Response und prüft auf gültiges JSON (balanced braces).

### Warum nicht Jackson direkt?
Der LLM-Server kann die Antwort in verschiedenen Formaten zurückgeben:
- OpenAI-kompatibel: `{"choices":[{"message":{"content":"..."}}]}`
- Reines JSON: `{...}`
- Text mit JSON eingebettet: "Hier ist das Ergebnis:\n{...}"

## 5. HTTP/1.1 statt HTTP/2

JDK 21 default für HttpClient ist HTTP/2. Lokale Server (Bionic, Ollama etc.) unterstützen oft kein HTTP/2 korrekt → Verbindungen hängen.

```java
HttpClient.newBuilder()
    .version(HttpClient.Version.HTTP_1_1)
    ...
```

## 6. Timeout: 600s (10 Minuten)

Lokale LLMs mit großen Modellen brauchen lange für Bildanalyse + JSON-Generierung. 600s ist ein guter Kompromiss zwischen Geduld und Frustration.

## 7. MurdokuSolver.checkAloneInRoom() vs. propagate()

ALONE_IN_ROOM wird NICHT in propagate() geprüft, sondern erst am Ende (in checkAloneInRoom()).

**Begründung**: ALONE_IN_ROOM ist eine globale Bedingung ("Person X darf nicht mit jemandem im selben Raum sein"). Sie kann nicht als lokale Constraint formuliert werden, weil die Zuweisung der anderen Person noch unbekannt ist.

## 8. Mörder-Erkennung: findMurderer() in Solution

```java
// Wer teilt den Opfer-Raum?
List<String> inSameRoom = ...;
if (inSameRoom.size() == 1) return inSameRoom.get(0);  // eindeutiger Mörder
if (inSameRoom.isEmpty()) return "Kein eindeutiger Mörder!";
return "Mehrere Personen im Opfer-Raum: " + inSameRoom;
```

## 9. BoardRenderer: Console-Ausgabe

- Zeigt Raumnamen als Zeilenlabels (nur bei Raumwechsel)
- Objekte werden überlagert (Personennamen nur auf leeren Feldern)
- Mörder wird fett markiert
- Jeder Person werden ihre Constraints angezeigt
- ALONE_IN_ROOM-Verletzungen als WARNUNG

## 10. CLI: Picocli mit @Command und Subcommands

```java
@Command(name = "murdoku-solver", subcommands = {CheckCommand.class, ...})
public class Main implements Runnable { ... }
```

Konfiguration wird per `${murdoku.llm.url}` aus application.properties geladen, CLI-Optionen überschreiben.

## 11. Test-Puzzle (MurdokuSolverTest)

4x4-Raster mit vier 2x2-Räumen:
- Alice(1,3), Bob(2,2), Charlie(0,0), David(3,1)
- Keine Person teilt den Opfer-Raum → "Kein eindeutiger Mörder!"
- Zusätzlich: Test mit manuellem shared-room für findMurderer()

## 12. Fehlerbehandlung

| Szenario | Behandlung |
|----------|-----------|
| LLM antwortet leer | Retry (max 3x) + Fehlermeldung |
| JSON-Parse-Fehler | Retry + Fehlermeldung |
| Board-Validierung fehlschlägt | Warnung, aber weiter |
| Clue-Validierung fehlschlägt | WARNUNG mit Hinweis auf Lesefehler |
| Solver findet 0 Lösungen | FEHLER: "Lesefehler!" |
| Solver findet >1 Lösung | WARNUNG: "Mehrere Lösungen = Lesefehler!" |
| ALONE_IN_ROOM verletzt | WARNUNG in Ausgabe |

## Offene Fragen / Zu klären:
- [ ] Was bedeutet "neben" gena
- [ ] Was bedeutet "neben" genau? (4er-Nachbarschaft + gleicher Raum?) → per regeln1.png/regeln2.png bestätigt
- [ ] Kann ein Feld mehrere Objekte haben? (aktuell: nur eines)
- [ ] Was ist mit "nicht belegt"-Feldern? (canBeOccupied=false)
- [ ] Sollen AND/OR/NOT Constraints im Solver unterstützt werden? (aktuell: parseClue(), aber MurdokuSolver.checkConstraintAll() hat keine AND/OR/NOT-Logik!)

## Nächste Schritte (Priorität):
1. LLM-Server starten, Vision-Modell laden
2. `check` ausführen → Verbindung testen
3. `extract --board tatort.png --clues hinweise.png` → JSON prüfen
4. Bei Lesefehlern manuell korrigieren
5. `solve --dir work/` → Rätsel lösen
6. Solver-Debug-Ausgabe optional machen (--verbose Flag)
7. AND/OR/NOT im Solver implementieren (aktuell nur parseClue, aber checkConstraintAll ignoriert sie!)
8. Unit-Tests für BoardExtractor/CluesExtractor schreiben
