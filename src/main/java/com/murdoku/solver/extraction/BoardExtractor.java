package com.murdoku.solver.extraction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.murdoku.solver.model.Board;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Liest tatort.png und extrahiert das Spielfeld (Raster, Raeume, Objekte) via LLM.
 */
public class BoardExtractor {
    private final LlmClient llmClient;
    private static final String SYSTEM_PROMPT = """
        Du bist ein Murdoku-Raetsel-Analyst. Analysiere das Bild des Tatorts und gib \
        NUR ein JSON-Objekt zurueck – keine Erklaerungen, kein Markdown, kein Text drumherum.

        Das Raster hat dicke schwarze Linien als Raumgrenzen. Zaehle Zeilen und Spalten.

        Gib folgendes JSON zurueck:
        {
          "rows": <int>,
          "cols": <int>,
          "rooms": {
            "<row>,<col>": "<raumName>",
            ...
          },
          "objects": {
            "<row>,<col>": "<objektName>" oder null,
            ...
          },
          "canBeOccupied": {
            "<row>,<col>": <true/false>,
            ...
          }
        }

        Regeln:
        - rows und cols sind die Anzahl der Zeilen/Spalten (z.B. 6x6 = rows:6, cols:6)
        - rooms: jedes Feld bekommt seinen Raumnamen (aus der Legende oder visuell erkennbar)
        - objects: wenn ein Feld ein Objekt hat (Schluessel, Messer etc.), nenne es; sonst null
        - canBeOccupied: true = Person kann dort stehen; false = leer/Sperrfeld (z.B. durch dicke schwarze Linien getrennt oder als "nicht belegt" markiert)
        - Raumnamen aus der Legende uebernehmen, falls vorhanden
        - Wenn ein Feld nicht eindeutig ist, setze canBeOccupied auf true und den Raumnamen so gut wie moeglich
        """;

    private static final String USER_PROMPT = """
        Analysiere dieses Bild des Murdoku-Tatorts. Es zeigt ein Raster mit Raeumen (durch dicke schwarze Linien getrennt) und Objekten.
        Gib NUR das JSON-Objekt zurueck wie oben beschrieben. Keine Erklaerungen, kein Markdown.
        """;

    private final ObjectMapper mapper = new ObjectMapper();

    public BoardExtractor(LlmClient llmClient) {
        this.llmClient = llmClient;
    }

    /** Liest das Bild und extrahiert das Board via LLM (max 3 Versuche). */
    public Board extract(Path imagePath, int maxRetries) throws IOException, InterruptedException {
        String json = null;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                System.out.println("Board-Extraktion Versuch " + attempt + "...");
                json = llmClient.chat(SYSTEM_PROMPT, USER_PROMPT, imagePath);
                if (json == null || json.isBlank()) {
                    System.err.println("  Warnung: Leere Antwort vom LLM.");
                    continue;
                }
                Board board = parseBoardJson(json);
                if (board != null) return board;
            } catch (Exception e) {
                System.err.println("  Fehler bei Versuch " + attempt + ": " + e.getMessage());
            }

            if (attempt < maxRetries) {
                String errorFeedback = "Die vorherige Antwort war ungueltig. Bitte versuche es erneut und gib NUR das JSON-Objekt zurueck.";
                json = llmClient.chat(SYSTEM_PROMPT, USER_PROMPT + "\n\nFEHLER: " + errorFeedback, imagePath);
            }
        }

        throw new IOException("Board-Extraktion nach " + maxRetries + " Versuchen fehlgeschlagen.");
    }

    /** Parst das JSON des LLM in ein Board-Objekt. */
    public Board parseBoardJson(String json) {
        try {
            JsonNode root = mapper.readTree(json);

            int rows = root.path("rows").asInt(0);
            int cols = root.path("cols").asInt(0);
            if (rows == 0 || cols == 0) return null;

            Board board = new Board(rows);
            JsonNode rooms = root.path("rooms");
            JsonNode objects = root.path("objects");
            JsonNode canBeOccupied = root.path("canBeOccupied");

            for (JsonNode roomEntry : rooms) {
                String key = roomEntry.get(0).asText(); // "row,col"
                int[] pos = parseRowCol(key);
                if (pos != null && pos.length == 2) {
                    board.setRoomId(pos[0], pos[1], roomEntry.get(1).asText());
                }
            }

            for (JsonNode objEntry : objects) {
                String key = objEntry.get(0).asText();
                int[] pos = parseRowCol(key);
                if (pos != null && pos.length == 2) {
                    JsonNode val = objEntry.get(1);
                    board.setObjectAt(pos[0], pos[1], val.isNull() ? null : val.asText());
                }
            }

            for (JsonNode occEntry : canBeOccupied) {
                String key = occEntry.get(0).asText();
                int[] pos = parseRowCol(key);
                if (pos != null && pos.length == 2) {
                    board.setBelegbar(pos[0], pos[1], occEntry.get(1).asBoolean(true));
                }
            }

            return board;
        } catch (Exception e) {
            System.err.println("  JSON-Parse-Fehler: " + e.getMessage());
            return null;
        }
    }

    private int[] parseRowCol(String key) {
        String[] parts = key.split(",");
        if (parts.length != 2) return null;
        try {
            return new int[]{Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim())};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Speichert das Board als JSON-Datei. */
    public void saveBoard(Board board, Path outDir) throws IOException {
        Files.createDirectories(outDir);
        Path file = outDir.resolve("board.json");
        String json = mapper.writeValueAsString(boardToJsonNode(board));
        Files.writeString(file, json);
        System.out.println("  Board gespeichert: " + file);
    }

    private JsonNode boardToJsonNode(Board board) {
        try {
            return mapper.valueToTree(board);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}