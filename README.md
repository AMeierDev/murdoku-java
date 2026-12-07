# Murdoku Solver

Löst Murdoku-Rätsel **komplett lokal** – ohne Cloud-APIs.

## Architektur

```
┌─────────────┐     ┌──────────────┐     ┌──────────────┐     ┌──────────┐
│  Bild 1     │────▶│ BoardExtractor│────▶│ Validation    │────▶│ board.json│
│  (Tatort)   │     └──────────────┘     └──────────────┘     └──────────┘
└─────────────┘
┌─────────────┐     ┌──────────────┐     ┌──────────────┐     ┌──────────┐
│  Bild 2     │────▶│ CluesExtractor│────▶│ Validation    │────▶│ clues.json│
│  (Hinweise) │     └──────────────┘     └──────────────┘     └──────────┘
└─────────────┘

board.json + clues.json
        │
        ▼
┌──────────────────────────────────────────────────────────────────┐
│  Constraint-Propagation (reines Java)                             │
│  → Reduziert Domänen jeder Person durch logische Constraints     │
└──────────────────────────────────────────────────────────────────┘
        │
        ▼
┌──────────────────────────────────────────────────────────────────┐
│  Backtracking-Solver (reines Java, MRV-Heuristik)               │
│  → Findet ALLE Lösungen. 0 oder >1 Lösung = Lesefehler melden   │
└──────────────────────────────────────────────────────────────────┘
        │
        ▼
┌──────────────────────────────────────────────────────────────────┐
│  BoardRenderer                                                  │
│  → Zeigt Raster, Positionen, Mörder und Begründung              │
└──────────────────────────────────────────────────────────────────┘
```

## Installation

### Voraussetzungen

1. **Java 21** (JDK) – [adoptium.net](https://adoptium.net/)
2. **Maven 3.9+** – [maven.apache.org](https://maven.apache.org/)
3. **Lokaler LLM-Server** (Bionic oder OpenAI-kompatibel):
   - Base-URL: `http://localhost:1235/v1`
   - Modell laden: `qwen3.8-35b-a3b-distill` (oder ein anderes Vision-fähiges Modell)

### Projekt bauen

```bash
cd murdoku-solver
mvn clean package -DskipTests
```

Die JAR liegt in `target/murdoku-solver-1.0-SNAPSHOT.jar`.

## Verwendung

### 1. Verbindung prüfen (`check`)

```bash
java -jar target/murdoku-solver-1.0-SNAPSHOT.jar check
```

Prüft:
- `/v1/models` existiert und das Modell ist verfügbar
- Das Modell kann Bilder verarbeiten (Vision-Test mit Testbild)

### 2. Bilder extrahieren (`extract`)

```bash
java -jar target/murdoku-solver-1.0-SNAPSHOT.jar extract \
    --board tatort.png \
    --clues hinweise.png \
    --out work/
```

Ergebnis: `work/board.json` und `work/clues.json`.

Die Daten werden in der Konsole angezeigt – **überprüfe sie vor dem Lösen!**

### 3. Rätsel lösen (`solve`)

```bash
java -jar target/murdoku-solver-1.0-SNAPSHOT.jar solve --dir work/
```

Zeigt alle Lösungen, den Mörder und die Begründung je Person.

### 4. Alles auf einmal (`run`)

```bash
java -jar target/murdoku-solver-1.0-SNAPSHOT.jar run \
    --board tatort.png \
    --clues hinweise.png
```

Führt check → extract → solve nacheinander aus mit Pausen zur Kontrolle.

### Konfiguration überschreiben (CLI)

```bash
java -jar target/murdoku-solver-1.0-SNAPSHOT.jar extract \
    --url http://localhost:1235/v1 \
    --model qwen3.8-35b-a3b-distill \
    --apiKey dein-key \
    --timeout 600000 \
    --board tatort.png --clues hinweise.png
```

## Datenmodell

### Board (Raster)

| Feld | Typ | Beschreibung |
|------|-----|-------------|
| `rows`, `cols` | int | Rastergröße |
| `rooms` | Map\<String, String\> | `"row,col"` → Raumname |
| `objects` | Map\<String, String\> | `"row,col"` → Objektname oder null |
| `canBeOccupied` | Map\<String, Boolean\> | Feld darf belegt werden? |

### Clue (Constraint)

```java
enum ClueType {
    IN_ROOM, NOT_IN_ROOM, ON_OBJECT, BESIDE_OBJECT,
    SAME_ROOM_AS, ALONE_IN_ROOM, ROW_RELATION, COLUMN_RELATION,
    AND, OR, NOT, UNKNOWN  // ← niemals stillschweigend ignorieren!
}
```

### "neben" = adjacent + gleicher Raum

`BESIDE_OBJECT` bedeutet: direkt benachbart (4er-Nachbarschaft) **UND** im selben Raum wie das Objekt. Keine Diagonalen!

## Solver-Details

1. **Constraint-Propagation**: Alle `IN_ROOM`, `NOT_IN_ROOM`, `ON_OBJECT` werden auf Domänen angewendet. Iterativ bis Fixpunkt.
2. **Backtracking**: MRV-Heuristik (Minimum Remaining Values) + Forward Checking. Sucht ALLE Lösungen.
3. **Mörder-Erkennung**: Wer als Einziger mit dem Opfer im selben Raum ist.

## Tests

```bash
mvn test
```

Testet den Solver mit einem selbst erfundenen 4×4-Rätsel (einzigartige Lösung, Mörder-Identifikation).

## Lizenz

MIT