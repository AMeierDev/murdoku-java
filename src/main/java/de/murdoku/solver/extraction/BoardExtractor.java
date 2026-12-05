package de.murdoku.solver.extraction;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.murdoku.solver.model.Board;
import de.murdoku.solver.util.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Extrahiert das Raster (Tatort-Bild) als JSON.
 * Das LLM liest nur – es löst NICHT.
 */
public class BoardExtractor {

    private static final Logger log = Logger.forClass(Logger.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final LlmClient llm;

    public BoardExtractor(LlmClient llm) {
        this.llm = llm;
    }

    /**
     * Extrahiert das Raster aus dem Tatort-Bild.
     */
    public Board extract(Path imagePath) throws IOException {
        log.info("Extrahiere Raster aus: {}", imagePath);

        String prompt = """
            Analysiere dieses Murdoku-Tatort-Bild und gib NUR ein JSON-Objekt zurück.
            Das Bild zeigt ein Raster mit Räumen, Objekten und belegbaren Feldern.

            Gib folgendes JSON zurück (keine Markdown-Blöcke, kein reasoning_content):
            {
              "rows": <Anzahl Zeilen>,
              "cols": <Anzahl Spalten>,
              "rooms": {"<row>,<col>": "<Raumname>", ...},
              "objects": {"<row>,<col>": "<Objektname>" | null, ...},
              "canBeOccupied": {"<row>,<col>": <true|false>, ...}
            }

            Regeln:
            - rows und cols sind die tatsächlichen Rastergrößen (z. B. 6, 7).
            - rooms: Jeder Feldname ist ein Raumname aus dem Bild (EMPFANG, WARTEBEREICH, LAGER, WERKSTATT, ...).
              Wenn ein Feld keinen Raumnamen hat, verwende "UNBEKANNT".
            - objects: Jedes Feld mit einem sichtbaren Objekt (Stuhl, Sofa, Regal, Auto, Ölfleck, Musik) → Name.
              Felder ohne Objekt → null.
            - canBeOccupied: true wenn eine Person dort stehen/sitzen kann, false wenn das Feld blockiert ist
              (z. B. durch ein festes Objekt wie ein Regal oder einen Ölfleck).
              Möbel die man betreten kann (Stuhl, Sofa, Auto) → true.
              Feste Objekte (Regal, Musik-Player, Ölfleck) → false.

            WICHTIG: Gib NUR das JSON zurück. Keine Erklärungen, keine Code-Fences.
            """;

        String response = llm.chatWithImage(imagePath, prompt);
        return parseResponse(response);
    }

    /**
     * Parst die LLM-Antwort in ein Board-Objekt.
     */
    private Board parseResponse(String response) throws IOException {
        // Entferne Markdown-Code-Fences falls vorhanden
        String cleaned = removeMarkdownFence(response);

        // Entferne reasoning_content / thinking blocks
        cleaned = stripThinkingBlocks(cleaned);

        log.info("LLM-Antwort (bereinigt): {}", cleaned.substring(0, Math.min(500, cleaned.length())) + "...");

        try {
            Board board = MAPPER.readValue(cleaned, Board.class);

            // Validiere Grundstruktur
            if (board.getRows() <= 0 || board.getCols() <= 0) {
                throw new IOException("Ungültige Rastergröße: " + board.getRows() + "x" + board.getCols());
            }

            log.info("Extrahiertes Raster: {}×{} mit {} Räumen, {} Objekten",
                    board.getRows(), board.getCols(),
                    board.getRooms() != null ? board.getRooms().size() : 0,
                    board.getObjects() != null ? board.getObjects().size() : 0);

            return board;
        } catch (Exception e) {
            log.error("JSON-Parsing fehlgeschlagen: {}", e.getMessage());
            throw new IOException("Konnte Raster-JSON nicht parsen. LLM-Antwort:\n" + cleaned, e);
        }
    }

    /**
     * Entfernt Markdown-Code-Fences (```json ... ```).
     */
    private String removeMarkdownFence(String text) {
        if (text == null) return "";
        // Suche nach ```json oder ``` am Anfang und Ende
        int start = 0;
        int end = text.length();

        // Finde ersten Code-Fence
        int firstFence = text.indexOf("```");
        if (firstFence >= 0) {
            // Überspringe "json" falls vorhanden
            int afterFirst = firstFence + 3;
            while (afterFirst < end && Character.isWhitespace(text.charAt(afterFirst))) afterFirst++;
            if (text.regionMatches(true, afterFirst, "json", 0, 4)) {
                afterFirst += 4;
            }
            start = afterFirst;

            // Finde letzten Code-Fence
            int lastFence = text.lastIndexOf("```");
            if (lastFence > start) {
                end = lastFence;
            }
        }

        return text.substring(start, end).trim();
    }

    /**
     * Entfernt <thinking>...</thinking> oder <reasoning_content>...</reasoning_content> Blöcke.
     */
    private String stripThinkingBlocks(String text) {
        if (text == null) return "";
        // Ersetze thinking/reasoning blocks durch leeren String
        text = text.replaceAll("(?s)<thinking>.*?</thinking>", "");
        text = text.replaceAll("(?s)<reasoning_content>.*?</reasoning_content>", "");
        text = text.replaceAll("(?s)\\[.*?\\]", ""); // Entferne [text] Blöcke
        return text.trim();
    }

    /**
     * Speichert das Board als JSON-Datei.
     */
    public void save(Board board, Path outputPath) throws IOException {
        Files.createDirectories(outputPath.getParent());
        String json = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(board);
        Files.writeString(outputPath, json);
        log.info("Board gespeichert: {}", outputPath);
    }
}
