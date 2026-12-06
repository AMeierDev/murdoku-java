package de.murdoku.solver.extraction;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.murdoku.solver.model.*;
import de.murdoku.solver.util.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Extrahiert Personen und Hinweise (Hinweise-Bild) als JSON.
 * Das LLM liest nur – es löst NICHT.
 */
public class CluesExtractor {

    private static final Logger log = Logger.forClass(Logger.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final LlmClient llm;

    public CluesExtractor(LlmClient llm) {
        this.llm = llm;
    }

    /**
     * Extrahiert Personen und Hinweise aus dem Bild.
     */
    public List<Person> extract(Path imagePath, Board board) throws IOException {
        log.info("Extrahiere Personen/Hinweise aus: {}", imagePath);

        String prompt = """
            Analysiere dieses Murdoku-Hinweise-Bild und gib NUR ein JSON-Array zurück.
            Das Bild zeigt Verdächtige mit ihren Positionshinweisen.

            Gib folgendes JSON zurück (keine Markdown-Blöcke, kein reasoning_content):
            [
              {
                "name": "<Name>",
                "role": "VERDÄCHTIG" oder "OPFER",
                "clues": [
                  {
                    "type": "<ClueType>",
                    "personName": "<Name>",
                    "targetPerson": "<Ziel-Name>" | null,
                    "room": "<Raumname>" | null,
                    "object": "<Objektname>" | null,
                    "direction": "LEFT"|"RIGHT"|"UP"|"DOWN" | null,
                    "children": [...] | null,
                    "originalText": "<Originaltext aus dem Bild>"
                  }
                ]
              }
            ]

            ClueType-Werte: IN_ROOM, NOT_IN_ROOM, ON_OBJECT, BESIDE_OBJECT, SAME_ROOM_AS, ALONE_IN_ROOM, ROW_RELATION, COLUMN_RELATION, AND, OR, NOT, UNKNOWN.

            Regeln für die Übersetzung:
            - "in einem Auto" → type=ON_OBJECT, object="Auto"
            - "auf einem Ölfleck" → type=ON_OBJECT, object="Ölfleck"
            - "saß auf einem Stuhl" → type=ON_OBJECT, object="Stuhl"
            - "allein im Wartebereich" → type=ALONE_IN_ROOM, room="Wartebereich"
            - "neben einem Regal" → type=BESIDE_OBJECT, object="Regal", direction=null (alle Richtungen)
            - "allein mit dem Mörder" → type=SAME_ROOM_AS + ALONE_IN_ROOM für das Opfer
            - "Das Opfer" → role=OPFER

            WICHTIG: Gib NUR das JSON-Array zurück. Keine Erklärungen, keine Code-Fences.
            - Kein Text VOR dem ersten [ oder NACH dem letzten ].
            - Keine Trailing Commas (kein Komma nach dem letzten Element in Arrays/Objekten).
            - Alle Objekte müssen vollständig sein (alle Klammern geschlossen).
            """;

        // Retry-Mechanismus: falls das JSON ungültig ist, Fehler an LLM senden und erneut fragen
        String lastError = "";
        for (int attempt = 0; attempt < 3; attempt++) {
            String response;
            if (attempt == 0) {
                response = llm.chatWithImage(imagePath, prompt);
            } else {
                // Fehlermeldung als Teil des Prompts
                String retryPrompt = """
                    Dein vorheriges JSON war ungültig. Korrigiere es und gib NUR das korrigierte JSON-Array zurück.
                    Keine Erklärungen, keine Code-Fences.
                    Fehler: %s
                    """;
                response = llm.chatWithImage(imagePath, String.format(retryPrompt, lastError));
            }
            try {
                return parseResponse(response, board);
            } catch (IOException e) {
                lastError = e.getMessage();
                log.warn("Hinweis-Extraktion Versuch {} fehlgeschlagen: {}", attempt + 1, lastError);
            }
        }
        throw new IOException("Hinweise nach 3 Versuchen nicht extrahierbar. Letzter Fehler:\n" + lastError);
    }

    /**
     * Parst die LLM-Antwort in Person-Objekte.
     */
    private List<Person> parseResponse(String response, Board board) throws IOException {
        String cleaned = removeMarkdownFence(response);
        System.out.println("\n=== AFTER removeMarkdownFence: " + cleaned.length() + " chars ===");
        System.out.println(cleaned.substring(0, Math.min(400, cleaned.length())) + (cleaned.length() > 400 ? "..." : ""));
        if (cleaned.length() > 200) {
            System.out.println("...ENDE: ..." + cleaned.substring(cleaned.length() - 200));
        }
        System.out.println("=== END ===\n");
        cleaned = stripThinkingBlocks(cleaned);
        cleaned = repairJson(cleaned);

        log.info("LLM-Antwort (bereinigt): {}", cleaned.substring(0, Math.min(500, cleaned.length())) + "...");

        // Versuche mit Jackson lenient (Trailing Commas + unbekannte Properties erlaubt)
        com.fasterxml.jackson.databind.json.JsonMapper lenientMapper =
                com.fasterxml.jackson.databind.json.JsonMapper.builder()
                        .enable(com.fasterxml.jackson.core.JsonParser.Feature.ALLOW_TRAILING_COMMA)
                        .disable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                        .build();

        try {
            List<Person> persons = lenientMapper.readValue(cleaned,
                    MAPPER.getTypeFactory().constructCollectionType(List.class, Person.class));

            // Validiere: jede Person muss einen Namen und mindestens einen Hinweis haben
            for (Person p : persons) {
                if (p.getName() == null || p.getName().isEmpty()) {
                    throw new IOException("Person ohne Name gefunden!");
                }
                if (p.getClues() == null || p.getClues().isEmpty()) {
                    log.warn("⚠️ Person '{}' hat keine Hinweise!", p.getName());
                }
            }

            // Prüfe auf UNKNOWN-Hinweise
            for (Person p : persons) {
                for (Clue c : p.getClues()) {
                    if (c.getType() == ClueType.UNKNOWN) {
                        log.warn("⚠️ Nicht abbildbarer Hinweis für '{}': {}", p.getName(), c.getOriginalText());
                    }
                }
            }

            // Prüfe auf unbekannte Räume/Objekte
            for (Person p : persons) {
                for (Clue c : p.getClues()) {
                    if (c.getRoom() != null && !board.getRooms().containsValue(c.getRoom())) {
                        log.warn("⚠️ Unbekannter Raum '{}' für '{}': {}", c.getRoom(), p.getName(), c.getOriginalText());
                    }
                    if (c.getObject() != null) {
                        boolean found = false;
                        for (String obj : board.getObjects().values()) {
                            if (obj != null && obj.equalsIgnoreCase(c.getObject())) {
                                found = true;
                                break;
                            }
                        }
                        if (!found) {
                            log.warn("⚠️ Unbekanntes Objekt '{}' für '{}': {}", c.getObject(), p.getName(), c.getOriginalText());
                        }
                    }
                }
            }

            log.info("Extrahiert {} Personen mit insgesamt {} Hinweisen", persons.size(),
                    persons.stream().mapToInt(p -> p.getClues() != null ? p.getClues().size() : 0).sum());

            return persons;
        } catch (Exception e) {
            System.out.println("\n=== JACKSON ERROR ===");
            System.out.println(e.getClass().getName() + ": " + e.getMessage());
            if (e.getCause() != null) {
                System.out.println("Cause: " + e.getCause().getClass().getName() + ": " + e.getCause().getMessage());
            }
            System.out.println("=== END ERROR ===\n");
            log.error("JSON-Parsing fehlgeschlagen: {}", e.getMessage());
            throw new IOException("Konnte Hinweise-JSON nicht parsen. LLM-Antwort:\n" + cleaned, e);
        }
    }

    /**
     * Repariert häufige JSON-Fehler im LLM-Ausgang.
     * Reparieren nur außerhalb von Strings!
     */
    private String repairJson(String json) {
        if (json == null || !json.contains("{")) return json;

        // 1. Führende }, oder , entfernen (vom vorherigen Objekt)
        while (json.startsWith("},") || json.startsWith(",")) {
            if (json.startsWith("},")) json = json.substring(2);
            else json = json.substring(1);
        }

        // 2. Fehlende Werte nach Doppelpunkt reparieren: ":," → ": null,"
        // Nur außerhalb von Strings!
        StringBuilder repaired = new StringBuilder();
        boolean inString = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"' && (i == 0 || json.charAt(i - 1) != '\\')) {
                inString = !inString;
                repaired.append(c);
            } else if (!inString && c == ':' && i + 1 < json.length() && json.charAt(i + 1) == ',') {
                // ":," → ": null,"
                repaired.append(": null,");
                i++; // skip the comma
            } else if (!inString && c == ',' && i + 1 < json.length()) {
                char next = json.charAt(i + 1);
                if (next == '}' || next == ']') {
                    // Trailing Comma vor } oder ] entfernen
                    repaired.append(c); // keep the comma, it will be handled by lenient parser
                } else {
                    repaired.append(c);
                }
            } else {
                repaired.append(c);
            }
        }

        return repaired.toString();
    }

    private String removeMarkdownFence(String text) {
        if (text == null) return "";
        int start = 0;
        int end = text.length();
        int firstFence = text.indexOf("```");
        if (firstFence >= 0) {
            int afterFirst = firstFence + 3;
            while (afterFirst < end && Character.isWhitespace(text.charAt(afterFirst))) afterFirst++;
            if (text.regionMatches(true, afterFirst, "json", 0, 4)) afterFirst += 4;
            start = afterFirst;
            int lastFence = text.lastIndexOf("```");
            if (lastFence > start) end = lastFence;
        } else {
            // Kein Code-Fence: finde alle [ und versuche das längste als Array
            String best = null;
            int idx = 0;
            while ((idx = text.indexOf('[', idx)) >= 0) {
                int closeIdx = findMatchingBracket(text, idx, '[', ']');
                if (closeIdx > idx) {
                    String candidate = text.substring(idx, closeIdx + 1);
                    // Nimm das längste Kandidat (höchste Wahrscheinlichkeit für Top-Level-Array)
                    if (best == null || candidate.length() > best.length()) {
                        best = candidate;
                    }
                }
                idx++;
            }
            if (best != null) return best.trim();

            // Kein [ gefunden: extrahiere alle top-level Objekte { ... } bei depth=0
            java.util.List<String> objects = new ArrayList<>();
            int depth = 0;
            StringBuilder current = new StringBuilder();
            boolean inString = false;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == '"' && (i == 0 || text.charAt(i - 1) != '\\')) {
                    inString = !inString;
                } else if (!inString) {
                    if (c == '{') { depth++; current.append(c); }
                    else if (c == '}') {
                        depth--;
                        current.append(c);
                        // Speichere Objekt wenn Tiefe 0 wird (und wir mindestens ein { gesehen haben)
                        if (depth <= 0 && current.length() > 2) {
                            objects.add(current.toString().trim());
                            current = new StringBuilder();
                            depth = 0; // Reset für nächsten Block
                        }
                    } else {
                        current.append(c);
                    }
                } else {
                    current.append(c);
                }
            }
            System.out.println("\n=== EXTRACTED OBJECTS ===");
            for (int i = 0; i < objects.size(); i++) {
                System.out.println("Objekt " + (i+1) + ": " + objects.get(i).substring(0, Math.min(80, objects.get(i).length())) + "...");
            }
            System.out.println("=== END ===\n");
            if (objects.size() > 1) {
                return "[" + String.join(", ", objects) + "]";
            }

            // Fallback: erstes { bis letztes } oder ]
            int firstObj = text.indexOf('{');
            if (firstObj >= 0) {
                start = firstObj;
                end = findMatchingBracket(text, firstObj, '{', '}');
                if (end > firstObj) {
                    String inner = text.substring(start + 1, end).trim();
                    return "[" + inner + "]";
                }
            }
        }
        String result = text.substring(start, Math.min(end + 1, text.length())).trim();
        // LLM wrappt manchmal das JSON in Anführungszeichen: "..."
        if (result.startsWith("\"") && result.endsWith("\"")) {
            result = result.substring(1, result.length() - 1);
        }
        return result;
    }

    /**
     * Findet den Index des matching closing bracket.
     */
    private int findMatchingBracket(String s, int openIdx, char open, char close) {
        int depth = 0;
        boolean inString = false;
        for (int i = openIdx; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' && (i == 0 || s.charAt(i - 1) != '\\')) {
                inString = !inString;
            } else if (!inString) {
                if (c == open) depth++;
                else if (c == close) {
                    depth--;
                    if (depth == 0) return i;
                }
            }
        }
        return s.length() - 1;
    }

    private String stripThinkingBlocks(String text) {
        if (text == null) return "";
        // Nur XML-Blöcke entfernen – NICHT JSON-Arrays! (die würden clues zerstören)
        text = text.replaceAll("(?s)<thinking>.*?</thinking>", "");
        text = text.replaceAll("(?s)<reasoning_content>.*?</reasoning_content>", "");
        return text.trim();
    }

    /**
     * Speichert die Personen als JSON-Datei.
     */
    public void save(List<Person> persons, Path outputPath) throws IOException {
        Files.createDirectories(outputPath.getParent());
        String json = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(persons);
        Files.writeString(outputPath, json);
        log.info("Hinweise gespeichert: {}", outputPath);
    }
}
