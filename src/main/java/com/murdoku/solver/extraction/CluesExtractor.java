package com.murdoku.solver.extraction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.murdoku.solver.model.Clue;
import com.murdoku.solver.model.ClueType;
import com.murdoku.solver.model.Person;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Liest hinweise.png und extrahiert Personen + Hinweise via LLM.
 */
public class CluesExtractor {
    private final LlmClient llmClient;
    private static final String SYSTEM_PROMPT = """
        Du bist ein Murdoku-Raetsel-Analyst. Analysiere das Bild der Hinweistafel und gib \
        NUR ein JSON-Objekt zurueck - keine Erklaerungen, kein Markdown.

        Gib folgendes JSON zurueck:
        {
          "persons": [
            {
              "name": "<Name>",
              "isVictim": <true/false>,
              "clues": [
                {"type": "<ClueType>", "targetRoomId": "...", "targetObject": "...", "targetPerson": "...", "offset": 0, "direction": 0, "subClues": [], "originalText": "..."},
                ...
              ]
            },
            ...
          ]
        }

        ClueType-Werte: IN_ROOM, NOT_IN_ROOM, ON_OBJECT, BESIDE_OBJECT,
        SAME_ROOM_AS, ALONE_IN_ROOM, ROW_RELATION, COLUMN_RELATION,
        AND, OR, NOT, UNKNOWN
        - Die Person, zu der ein Hinweis gehoert, steht ausserhalb im "persons"-Knoten
          (Feld "name"). Hinweise selbst benoetigen KEIN eigenes Namensfeld;
          der Name des "persons"-Blocks ist immer verbindlich.

        Regeln:
        - name: Name der Person (aus dem Bild)
        - isVictim: true wenn es das Opfer ist (meist rot markiert oder als "Opfer" gekennzeichnet)
        - clues: alle Hinweise zu dieser Person. Jeder Hinweis hat einen Typ und Parameter.
        - ROW_RELATION/COLUMN_RELATION: offset = Anzahl Zeilen/Spalten, direction: 0=up, 1=down, 2=left, 3=right
        - AND/OR/NOT: subClues sind die UntercConstraints (rekursiv)
        - UNKNOWN: wenn ein Hinweis nicht eindeutig ist, setze type="UNKNOWN" und originalText auf den Originaltext
        - NIE Hinweise stillschweigend ignorieren!
        """;

    private static final String USER_PROMPT = """
        Analysiere dieses Bild der Murdoku-Hinweistafel. Es zeigt Personen mit ihren Hinweisen.
        Gib NUR das JSON-Objekt zurueck wie oben beschrieben. Keine Erklaerungen, kein Markdown.
        """;

    private final ObjectMapper mapper = new ObjectMapper();

    public CluesExtractor(LlmClient llmClient) {
        this.llmClient = llmClient;
    }

    /** Liest das Bild und extrahiert Personen + Hinweise via LLM (max 3 Versuche). */
    public List<Person> extract(Path imagePath, int maxRetries) throws IOException, InterruptedException {
        String json = null;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                System.out.println("Hinweise-Extraktion Versuch " + attempt + "...");
                json = llmClient.chat(SYSTEM_PROMPT, USER_PROMPT, imagePath);
                if (json == null || json.isBlank()) {
                    System.err.println("  Warnung: Leere Antwort vom LLM.");
                    continue;
                }
                List<Person> persons = parseCluesJson(json);
                if (!persons.isEmpty()) return persons;
            } catch (Exception e) {
                System.err.println("  Fehler bei Versuch " + attempt + ": " + e.getMessage());
            }

            if (attempt < maxRetries) {
                String errorFeedback = "Die vorherige Antwort war ungueltig. Bitte versuche es erneut und gib NUR das JSON-Objekt zurueck.";
                json = llmClient.chat(SYSTEM_PROMPT, USER_PROMPT + "\n\nFEHLER: " + errorFeedback, imagePath);
            }
        }

        throw new IOException("Hinweise-Extraktion nach " + maxRetries + " Versuchen fehlgeschlagen.");
    }

    /** Parst das JSON des LLM in Person-Objekte. */
    public List<Person> parseCluesJson(String json) {
        try {
            JsonNode root = mapper.readTree(json);
            JsonNode personsNode = root.path("persons");
            if (!personsNode.isArray()) return Collections.emptyList();

            List<Person> persons = new ArrayList<>();
            for (JsonNode personNode : personsNode) {
                String name = personNode.path("name").asText();
                boolean isVictim = personNode.path("isVictim").asBoolean(false);
                Person p = new Person(name, isVictim);

                JsonNode cluesNode = personNode.path("clues");
                if (cluesNode.isArray()) {
                    for (JsonNode clueNode : cluesNode) {
                        // BUGFIX: Clues enthalten kein eigenes Namensfeld; der Name
                        // wird von der umgebenden Person als Fallback geerbt.
                        Clue clue = parseClue(clueNode, name);
                        if (clue != null) p.addClue(clue);
                    }
                }
                persons.add(p);
            }
            return persons;
        } catch (Exception e) {
            System.err.println("  JSON-Parse-Fehler: " + e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Parst eine einzelne Clue.
     *
     * @param node                 der Clue-Knoten (ggf. mit "personName"/"name")
     * @param fallbackPersonName   Name der umgebenden Person; wird verwendet, wenn
     *                             der Clue-Knoten keinen eigenen Namen traegt
     */
    private Clue parseClue(JsonNode node, String fallbackPersonName) {
        // Der Name der umgebenden Person ist die autoritative Quelle: das
        // "persons"-Struct ist verbindlich, ein ggf. frei erfundener
        // personName-Wert innerhalb einer Clue nicht. Person.addClue() wuerde
        // sonst mit IllegalArgumentException die ganze Extraktion killen.
        String personName = fallbackPersonName == null ? "" : fallbackPersonName.trim();
        if (personName.isEmpty()) personName = node.path("personName").asText("");
        if (personName.isEmpty()) personName = node.path("name").asText("");
        if (personName.isEmpty()) return null;
        String typeStr = node.path("type").asText();
        try {
            ClueType type = ClueType.valueOf(typeStr);
            switch (type) {
                case IN_ROOM: return Clue.inRoom(personName, node.path("targetRoomId").asText());
                case NOT_IN_ROOM: return Clue.notInRoom(personName, node.path("targetRoomId").asText());
                case ON_OBJECT: return Clue.onObject(personName, node.path("targetObject").asText());
                case BESIDE_OBJECT: return Clue.besideObject(personName, node.path("targetObject").asText());
                case SAME_ROOM_AS: return Clue.sameRoomAs(personName, node.path("targetPerson").asText());
                case ALONE_IN_ROOM: return Clue.aloneInRoom(personName);
                case ROW_RELATION:
                    return Clue.rowRelation(personName,
                        node.path("targetPerson").asText(),
                        node.path("offset").asInt(0),
                        node.path("direction").asInt(-1));
                case COLUMN_RELATION:
                    return Clue.columnRelation(personName,
                        node.path("targetPerson").asText(),
                        node.path("offset").asInt(0),
                        node.path("direction").asInt(-1));
                case AND: return Clue.andClue(personName, parseSubClues(node, fallbackPersonName));
                case OR: return Clue.orClue(personName, parseSubClues(node, fallbackPersonName));
                case NOT: return Clue.notClue(personName, parseSubClues(node, fallbackPersonName));
                case UNKNOWN: return Clue.unknown(personName, node.path("originalText").asText());
                default: return Clue.unknown(personName, "Unbekannter Typ: " + typeStr);
            }
        } catch (IllegalArgumentException e) {
            return Clue.unknown(personName, "Unbekannter Typ: " + typeStr);
        }
    }

    /** Parst rekursive subClues (AND/OR/NOT); erbt den fallbackPersonName. */
    private List<Clue> parseSubClues(JsonNode node, String fallbackPersonName) {
        List<Clue> subs = new ArrayList<>();
        JsonNode subClues = node.path("subClues");
        if (subClues.isArray()) {
            for (JsonNode sc : subClues) {
                Clue c = parseClue(sc, fallbackPersonName);
                if (c != null) subs.add(c);
            }
        }
        return subs;
    }

    /** Speichert die Personen als JSON-Datei. */
    public void saveClues(List<Person> persons, Path outDir) throws IOException {
        Files.createDirectories(outDir);
        Path file = outDir.resolve("clues.json");
        String json = mapper.writeValueAsString(cluesToJsonNode(persons));
        Files.writeString(file, json);
        System.out.println("  Hinweise gespeichert: " + file);
    }

    private JsonNode cluesToJsonNode(List<Person> persons) {
        try {
            return mapper.valueToTree(persons);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
