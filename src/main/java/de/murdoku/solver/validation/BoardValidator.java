package de.murdoku.solver.validation;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.murdoku.solver.extraction.LlmClient;
import de.murdoku.solver.model.Board;
import de.murdoku.solver.util.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Validiert das extrahierte Raster. Bei Fehlern wird das LLM mit Fehlermeldung
 * und Bild erneut befragt (maximal 3 Versuche).
 */
public class BoardValidator {

    private static final Logger log = Logger.forClass(Logger.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_RETRIES = 3;

    private final LlmClient llm;

    public BoardValidator(LlmClient llm) {
        this.llm = llm;
    }

    /**
     * Validiert das Raster. Gibt ein korrigiertes Board zurück oder wirft bei Fehlern.
     */
    public Board validate(Board board, Path imagePath) throws IOException {
        List<String> errors = new ArrayList<>();

        // 1. Grundvalidierung
        if (board.getRows() <= 0 || board.getCols() <= 0) {
            errors.add("Ungültige Rastergröße: " + board.getRows() + "x" + board.getCols());
        }

        int totalCells = board.getRows() * board.getCols();
        if (board.getRooms() != null && board.getRooms().size() != totalCells) {
            errors.add("rooms hat " + board.getRooms().size() + " Einträge, aber Raster hat " + totalCells + " Felder.");
        }

        if (board.getObjects() != null && board.getObjects().size() > totalCells) {
            errors.add("objects hat mehr Einträge als das Raster Felder hat.");
        }

        // 2. Konsistenz: alle rooms/objects/canBeOccupied müssen gleiche Größe haben
        int roomSize = board.getRooms() != null ? board.getRooms().size() : 0;
        int objSize = board.getObjects() != null ? board.getObjects().size() : 0;
        int occSize = board.getCanBeOccupied() != null ? board.getCanBeOccupied().size() : 0;

        if (roomSize != totalCells) {
            errors.add("rooms: " + roomSize + " Einträge, erwartet " + totalCells);
        }
        if (objSize > totalCells) {
            errors.add("objects: " + objSize + " Einträge, max. " + totalCells);
        }

        // 3. Prüfe auf leere Räume oder Objekte
        if (board.getRooms() != null) {
            for (Map.Entry<String, String> e : board.getRooms().entrySet()) {
                if (e.getValue() == null || e.getValue().isEmpty()) {
                    errors.add("Leerer Raumname bei Feld " + e.getKey());
                }
            }
        }

        // 4. Prüfe auf doppelte Räume (jeder Raum sollte mindestens ein Feld haben)
        Set<String> roomNames = new HashSet<>();
        if (board.getRooms() != null) {
            for (String name : board.getRooms().values()) {
                if (!name.equals("UNBEKANNT")) {
                    if (roomNames.contains(name)) {
                        // OK, Räume können mehrere Felder haben
                    }
                    roomNames.add(name);
                }
            }
        }

        if (!errors.isEmpty()) {
            log.warn("Validierungsfehler: {}", errors);
            return retryWithLlm(board, imagePath, errors);
        }

        log.info("✅ Raster validiert: {}×{} mit {} Räumen", board.getRows(), board.getCols(), roomNames.size());
        return board;
    }

    /**
     * Fragt das LLM bei Fehlern erneut (max 3 Versuche).
     */
    private Board retryWithLlm(Board originalBoard, Path imagePath, List<String> errors) throws IOException {
        String prompt = """
            Das extrahierte Raster hat folgende Validierungsfehler:

            %s

            Bitte korrigiere das JSON und gib NUR das korrigierte JSON zurück.
            Keine Erklärungen, keine Code-Fences.

            Original-Raster (zur Referenz):
            rows=%d, cols=%d
            rooms=%s
            objects=%s
            canBeOccupied=%s
            """;

        String fullPrompt = String.format(prompt,
                String.join("\n", errors),
                originalBoard.getRows(), originalBoard.getCols(),
                originalBoard.getRooms() != null ? MAPPER.writeValueAsString(originalBoard.getRooms()) : "null",
                originalBoard.getObjects() != null ? MAPPER.writeValueAsString(originalBoard.getObjects()) : "null",
                originalBoard.getCanBeOccupied() != null ? MAPPER.writeValueAsString(originalBoard.getCanBeOccupied()) : "null");

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            log.info("Retry {} von {}: LLM wird erneut befragt...", attempt, MAX_RETRIES);

            String response = llm.chatWithImage(imagePath, fullPrompt);
            String cleaned = removeMarkdownFence(response);
            cleaned = stripThinkingBlocks(cleaned);

            try {
                Board corrected = MAPPER.readValue(cleaned, Board.class);
                List<String> newErrors = validateSingle(corrected);
                if (newErrors.isEmpty()) {
                    log.info("✅ Retry {} erfolgreich!", attempt);
                    return corrected;
                } else {
                    log.warn("Retry {} fehgeschlagen: {}", attempt, newErrors);
                }
            } catch (Exception e) {
                log.error("Retry {} JSON-Parsing fehlgeschlagen: {}", attempt, e.getMessage());
            }
        }

        throw new IOException("Validierung nach " + MAX_RETRIES + " Versuchen fehlgeschlagen. Fehler:\n" + String.join("\n", errors));
    }

    private List<String> validateSingle(Board board) {
        List<String> errors = new ArrayList<>();
        int totalCells = board.getRows() * board.getCols();

        if (board.getRooms() != null && board.getRooms().size() != totalCells) {
            errors.add("rooms: " + board.getRooms().size() + " Einträge, erwartet " + totalCells);
        }
        return errors;
    }

    private String removeMarkdownFence(String text) {
        if (text == null) return "";
        int start = 0, end = text.length();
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
        return text.trim();
    }
}
