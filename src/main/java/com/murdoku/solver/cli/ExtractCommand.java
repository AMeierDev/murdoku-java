package com.murdoku.solver.cli;

import picocli.CommandLine.Command;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import com.murdoku.solver.model.Person;
import java.util.List;
import java.util.concurrent.Callable;

/** CLI-Befehl: extract - extrahiert Board und Hinweise aus Bildern via LLM. */
@Command(name = "extract", description = "Extrahiert Spielfeld und Hinweise aus Bildern.")
public class ExtractCommand implements Callable<Integer> {

    @picocli.CommandLine.Option(names = {"--url"}, defaultValue = "${murdoku.llm.url}")
    String url;

    @picocli.CommandLine.Option(names = {"--model"}, defaultValue = "${murdoku.llm.model}")
    String model;

    @picocli.CommandLine.Option(names = {"--apiKey"}, defaultValue = "${murdoku.llm.apiKey}")
    String apiKey;

    @picocli.CommandLine.Option(names = {"--timeout"}, defaultValue = "${murdoku.llm.timeoutMs}")
    long timeoutMs;

    @picocli.CommandLine.Option(names = {"--board"}, defaultValue = "cases/example/board.png")
    Path boardImage;

    @picocli.CommandLine.Option(names = {"--clues"}, defaultValue = "cases/example/clues.png")
    Path cluesImage;

    @picocli.CommandLine.Option(names = {"--out"}, defaultValue = "work")
    Path outDir;

    @Override
    public Integer call() throws Exception {
        if (!Files.exists(boardImage)) {
            System.err.println("FEHLER: Board-Bild nicht gefunden: " + boardImage);
            return 1;
        }
        if (!Files.exists(cluesImage)) {
            System.err.println("FEHLER: Hinweise-Bild nicht gefunden: " + cluesImage);
            return 1;
        }

        var llmClient = new com.murdoku.solver.extraction.LlmClient(url, model, apiKey, timeoutMs);
        int maxRetries = Integer.parseInt(System.getProperty("murdoku.validation.maxRetries", "3"));

        // 1. Board extrahieren
        System.out.println("\n=== Schritt 1: Spielfeld extrahieren ===");
        var boardExtractor = new com.murdoku.solver.extraction.BoardExtractor(llmClient);
        var board = boardExtractor.extract(boardImage, maxRetries);

        // Validierung
        var validation = new com.murdoku.solver.validation.ValidationService();
        List<String> boardErrors = validation.validateBoard(board);
        if (!boardErrors.isEmpty()) {
            System.err.println("\nWARNUNG - Board-Validierung:");
            for (String err : boardErrors) System.err.println("  " + err);
        }

        // Speichern
        Files.createDirectories(outDir);
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        Files.writeString(outDir.resolve("board.json"), mapper.writeValueAsString(boardToJsonNode(board)));
        System.out.println("\nBoard gespeichert: " + outDir.resolve("board.json"));

        // 2. Hinweise extrahieren
        System.out.println("\n=== Schritt 2: Hinweise extrahieren ===");
        var cluesExtractor = new com.murdoku.solver.extraction.CluesExtractor(llmClient);
        List<Person> persons = cluesExtractor.extract(cluesImage, maxRetries);

        // Validierung
        List<String> clueErrors = validation.validateClues(persons, board);
        if (!clueErrors.isEmpty()) {
            System.err.println("\nWARNUNG - Hinweise-Validierung:");
            for (String err : clueErrors) System.err.println("  " + err);
        }

        // Speichern
        Files.writeString(outDir.resolve("clues.json"), mapper.writeValueAsString(cluesToJsonNode(persons)));
        System.out.println("\nHinweise gespeichert: " + outDir.resolve("clues.json"));

        // Zusammenfassung anzeigen
        System.out.println("\n=== Zusammenfassung ===");
        System.out.println("  Raster: " + board.getSize() + "x" + board.getSize());
        System.out.println("  Personen: " + persons.size());
        for (Person p : persons) {
            String victim = p.isVictim() ? " [OPFER]" : "";
            System.out.println("    - " + p.getName() + victim + " (" + p.getClues().size() + " Hinweise)");
            for (var clue : p.getClues()) {
                if (clue.getType() == com.murdoku.solver.model.ClueType.UNKNOWN) {
                    System.err.println("      !! UNKNOWN: " + clue.getOriginalText());
                }
            }
        }

        System.out.println("\nPrfe die Daten in work/board.json und work/clues.json!");
        return 0;
    }

    private com.fasterxml.jackson.databind.JsonNode boardToJsonNode(com.murdoku.solver.model.Board board) {
        try { return new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(board); } catch (Exception e) { throw new RuntimeException(e); }
    }

    private com.fasterxml.jackson.databind.JsonNode cluesToJsonNode(List<Person> persons) {
        try { return new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(persons); } catch (Exception e) { throw new RuntimeException(e); }
    }
}