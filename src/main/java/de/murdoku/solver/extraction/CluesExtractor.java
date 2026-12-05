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

            WICHTIG: Gib NUR das JSON zurück. Keine Erklärungen, keine Code-Fences.
            """;

        String response = llm.chatWithImage(imagePath, prompt);
        return parseResponse(response, board);
    }

    /**
     * Parst die LLM-Antwort in Person-Objekte.
     */
    private List<Person> parseResponse(String response, Board board) throws IOException {
        String cleaned = removeMarkdownFence(response);
        cleaned = stripThinkingBlocks(cleaned);

        log.info("LLM-Antwort (bereinigt): {}", cleaned.substring(0, Math.min(500, cleaned.length())) + "...");

        try {
            List<Person> persons = MAPPER.readValue(cleaned,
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
            log.error("JSON-Parsing fehlgeschlagen: {}", e.getMessage());
            throw new IOException("Konnte Hinweise-JSON nicht parsen. LLM-Antwort:\n" + cleaned, e);
        }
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
        }
        return text.substring(start, end).trim();
    }

    private String stripThinkingBlocks(String text) {
        if (text == null) return "";
        text = text.replaceAll("(?s)<thinking>.*?</thinking>", "");
        text = text.replaceAll("(?s)<reasoning_content>.*?</reasoning_content>", "");
        text = text.replaceAll("(?s)\\[.*?\\]", "");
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
