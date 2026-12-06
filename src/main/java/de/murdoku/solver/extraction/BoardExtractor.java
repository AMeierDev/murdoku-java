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

            WICHTIG: Zähle zuerst Zeilen und Spalten ZUSÄTZLICH zum JSON. Gib die Anzahl als erste Zeile aus:
            "GRID_SIZE: <rows>x<cols>"
            Dann gib das JSON-Objekt.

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
            - rooms: JEDES Feld muss einen Eintrag haben! Auch wenn der Raumname unbekannt ist, verwende "UNBEKANNT".
              Gehe systematisch durch ALLE Zeilen (0 bis rows-1) und ALLE Spalten (0 bis cols-1).
              Vergiss KEIN Feld – auch nicht am rechten oder unteren Rand!
            - objects: Jedes Feld mit einem sichtbaren Objekt (Stuhl, Sofa, Regal, Auto, Ölfleck, Musik) → Name.
              Felder ohne Objekt → null.
            - canBeOccupied: true wenn eine Person dort stehen/sitzen kann, false wenn das Feld blockiert ist
              (z. B. durch ein festes Objekt wie ein Regal oder einen Ölfleck).
              Möbel die man betreten kann (Stuhl, Sofa, Auto) → true.
              Feste Objekte (Regal, Musik-Player, Ölfleck) → false.
            - Die Gesamtzahl der Einträge in "rooms" MUSS genau rows * cols sein.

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

            int totalCells = board.getRows() * board.getCols();
            int roomCount = board.getRooms() != null ? board.getRooms().size() : 0;
            int objCount = board.getObjects() != null ? board.getObjects().size() : 0;

            // Falls das Modell weniger Einträge als rows*cols liefert (z.B. weil der rechte Rand nicht erkannt wurde),
            // ergänze fehlende Felder mit "UNBEKANNT".
            if (roomCount < totalCells) {
                log.warn("rooms hat {} Einträge, erwartet {}. Ergänze fehlende Felder...", roomCount, totalCells);
                fillMissingRooms(board);
                roomCount = board.getRooms().size();
            }

            // Post-Processing: versuche UNBEKANNT-Räume aus Nachbarn zu inferieren
            int inferred = inferUnbekanntRooms(board);
            if (inferred > 0) {
                log.info("Inferierte {} UNBEKANNT-Räume aus Nachbarschaft", inferred);
            }

            // Gleiche Logik für objects und canBeOccupied
            if (board.getObjects() != null && objCount < totalCells) {
                log.warn("objects hat {} Einträge, erwartet {}. Ergänze fehlende Felder...", objCount, totalCells);
                fillMissingObjects(board);
                objCount = board.getObjects().size();
            }

            if (board.getCanBeOccupied() != null && board.getCanBeOccupied().size() < totalCells) {
                log.warn("canBeOccupied hat {} Einträge, erwartet {}. Ergänze fehlende Felder...", board.getCanBeOccupied().size(), totalCells);
                fillMissingCanBeOccupied(board);
            }

            log.info("Extrahiertes Raster: {}×{} mit {} Räumen, {} Objekten",
                    board.getRows(), board.getCols(),
                    roomCount, objCount);

            return board;
        } catch (Exception e) {
            log.error("JSON-Parsing fehlgeschlagen: {}", e.getMessage());
            throw new IOException("Konnte Raster-JSON nicht parsen. LLM-Antwort:\n" + cleaned, e);
        }
    }

    /**
     * Entfernt Markdown-Code-Fences (```json ... ```), GRID_SIZE-Zeilen und andere Präfixe.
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
        } else {
            // Kein Code-Fence: suche nach GRID_SIZE-Zeile oder anderen Präfixen
            String[] lines = text.split("\n", 2);
            if (lines.length >= 2 && lines[0].trim().startsWith("GRID_SIZE:")) {
                start = lines[1].indexOf('{');
                end = lines[1].lastIndexOf('}') + 1;
                return lines[1].substring(start, end).trim();
            }
        }

        String result = text.substring(start, end).trim();
        // Falls immer noch GRID_SIZE-Zeile davor (kein Code-Fence gefunden)
        if (!result.startsWith("{")) {
            int braceIdx = result.indexOf('{');
            if (braceIdx >= 0) {
                return result.substring(braceIdx);
            }
        }
        return result;
    }

    /**
     * Entfernt <thinking>...</thinking> oder <reasoning_content>...</reasoning_content> Blöcke.
     */
    private String stripThinkingBlocks(String text) {
        if (text == null) return "";
        // Nur XML-Blöcke entfernen – NICHT JSON-Arrays!
        text = text.replaceAll("(?s)<thinking>.*?</thinking>", "");
        text = text.replaceAll("(?s)<reasoning_content>.*?</reasoning_content>", "");
        return text.trim();
    }

    /**
     * Ergänzt fehlende rooms-Einträge mit "UNBEKANNT" für alle Felder (row,col).
     */
    private void fillMissingRooms(Board board) {
        if (board.getRooms() == null) return;
        for (int r = 0; r < board.getRows(); r++) {
            for (int c = 0; c < board.getCols(); c++) {
                String key = r + "," + c;
                board.getRooms().putIfAbsent(key, "UNBEKANNT");
            }
        }
    }

    /**
     * Ergänzt fehlende objects-Einträge mit null für alle Felder (row,col).
     */
    private void fillMissingObjects(Board board) {
        if (board.getObjects() == null) return;
        for (int r = 0; r < board.getRows(); r++) {
            for (int c = 0; c < board.getCols(); c++) {
                String key = r + "," + c;
                board.getObjects().putIfAbsent(key, null);
            }
        }
    }

    /**
     * Ergänzt fehlende canBeOccupied-Einträge mit true für alle Felder (row,col).
     */
    private void fillMissingCanBeOccupied(Board board) {
        if (board.getCanBeOccupied() == null) return;
        for (int r = 0; r < board.getRows(); r++) {
            for (int c = 0; c < board.getCols(); c++) {
                String key = r + "," + c;
                board.getCanBeOccupied().putIfAbsent(key, true);
            }
        }
    }

    /**
     * Versucht UNBEKANNT-Räume aus Nachbarschaft zu inferieren:
     * Wenn alle nicht-null Nachbarn denselben Raumnamen haben → diesen Namen verwenden.
     */
    private int inferUnbekanntRooms(Board board) {
        if (board.getRooms() == null || board.getRows() <= 0 || board.getCols() <= 0) return 0;
        int count = 0;
        for (int r = 0; r < board.getRows(); r++) {
            for (int c = 0; c < board.getCols(); c++) {
                String key = r + "," + c;
                if (!"UNBEKANNT".equals(board.getRooms().get(key))) continue;

                // Finde den dominanten Nachbarn-Raumnamen
                Map<String, Integer> neighborCounts = new HashMap<>();
                int[] dr = {-1, 1, 0, 0};
                int[] dc = {0, 0, -1, 1};
                for (int d = 0; d < 4; d++) {
                    int nr = r + dr[d], nc = c + dc[d];
                    if (nr >= 0 && nr < board.getRows() && nc >= 0 && nc < board.getCols()) {
                        String neighborRoom = board.getRooms().get(nr + "," + nc);
                        if (neighborRoom != null && !"UNBEKANNT".equals(neighborRoom)) {
                            neighborCounts.merge(neighborRoom, 1, Integer::sum);
                        }
                    }
                }

                // Wenn alle Nachbarn denselben Raum haben → inferieren
                if (neighborCounts.size() == 1) {
                    String inferred = neighborCounts.keySet().iterator().next();
                    board.getRooms().put(key, inferred);
                    count++;
                } else if (!neighborCounts.isEmpty()) {
                    // Mehrere Nachbarn: nimm den häufigsten
                    int maxCount = 0;
                    String best = null;
                    for (Map.Entry<String, Integer> e : neighborCounts.entrySet()) {
                        if (e.getValue() > maxCount) {
                            maxCount = e.getValue();
                            best = e.getKey();
                        }
                    }
                    // Randzellen brauchen nur 1 übereinstimmenden Nachbarn
                    int minNeighbors = (r == 0 || r == board.getRows()-1 || c == 0 || c == board.getCols()-1) ? 1 : 2;
                    if (maxCount >= minNeighbors && best != null) {
                        board.getRooms().put(key, best);
                        count++;
                    }
                }
            }
        }
        return count;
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
