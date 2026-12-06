package de.murdoku.solver;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.murdoku.solver.config.AppConfig;
import de.murdoku.solver.extraction.*;
import de.murdoku.solver.model.Board;
import de.murdoku.solver.model.Clue;
import de.murdoku.solver.model.Person;
import de.murdoku.solver.solver.Solution;
import de.murdoku.solver.output.ConsoleRenderer;
import de.murdoku.solver.solver.BacktrackingSolver;
import de.murdoku.solver.solver.ConstraintPropagation;
import de.murdoku.solver.validation.BoardValidator;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Murdoku Solver – CLI.
 * Befehle: check, extract, solve, run
 */
@Command(name = "murdoku-solver", mixinStandardHelpOptions = true, version = "1.0",
        description = "Löst Murdoku-Rätsel lokal mit LLM-Bildextraktion + Constraint-Propagation.")
public class Main implements Runnable {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Option(names = {"--url"}, description = "LLM Base-URL (default: http://localhost:1235)")
    String url;

    @Option(names = {"--model"}, description = "Modell-ID (default: qwen3.8-35b-a3b)")
    String model;

    @Option(names = {"--apiKey"}, description = "API-Key (default: not-needed)")
    String apiKey;

    @Option(names = {"--timeout"}, description = "Timeout in ms (default: 600000)")
    Long timeoutMs;

    @Parameters(index = "0", description = "Befehl: check | extract | solve | run")
    String command;

    // extract-Parameter
    @Option(names = {"--board"}, description = "Pfad zum Tatort-Bild (JSON-Ausgabe)")
    Path boardImage;

    @Option(names = {"--clues"}, description = "Pfad zum Hinweise-Bild (JSON-Ausgabe)")
    Path cluesImage;

    @Option(names = {"--out"}, description = "Ausgabeverzeichnis (default: work/)")
    Path outDir = Path.of("work");

    // solve-Parameter
    @Option(names = {"--dir"}, description = "Verzeichnis mit board.json + clues.json (default: work/)")
    Path solveDir = Path.of("work");

    public static void main(String[] args) {
        Main app = new Main();
        CommandLine cmd = new CommandLine(app);
        int exitCode = cmd.execute(args);
        System.exit(exitCode);
    }

    @Override
    public void run() {
        if (command == null || command.isEmpty()) {
            System.err.println("Fehler: Kein Befehl angegeben. Verwende: check | extract | solve | run");
            System.exit(1);
        }

        // Konfiguration laden
        AppConfig config = loadConfig();

        switch (command.toLowerCase()) {
            case "check" -> cmdCheck(config);
            case "extract" -> cmdExtract(config);
            case "solve" -> cmdSolve(config);
            case "run" -> cmdRun(config);
            default -> System.err.println("Unbekannter Befehl: " + command);
        }
    }

    private AppConfig loadConfig() {
        return new AppConfig(url, model, apiKey, timeoutMs);
    }

    // ==================== check ====================
    private void cmdCheck(AppConfig config) {
        System.out.println("🔍 Verbinde mit LLM-Server...");
        System.out.printf("  URL: %s%n", config.url());
        System.out.printf("  Modell: %s%n", config.model());

        LlmClient client = new LlmClient(config.url(), config.model(), config.apiKey(), config.timeoutMs());

        // 1. /v1/models prüfen
        if (!client.checkConnection()) {
            System.err.println("\n❌ Verbindung fehlgeschlagen!");
            System.err.println("   Starte den lokalen Server (Bionic) und versuche es erneut.");
            System.exit(1);
        }

        // 2. Vision-Test
        System.out.println("\n👁️  Prüfe Vision-Unterstützung...");
        try {
            if (!client.checkVisionSupport()) {
                System.err.println("\n⚠️  Das Modell unterstützt keine Bilder!");
                System.err.println("   Bitte ein Modell mit Vision-Fähigkeiten laden.");
                System.exit(1);
            }
            System.out.println("✅ Vision-Unterstützung bestätigt.");
        } catch (IOException e) {
            System.err.println("\n⚠️  Vision-Test fehlgeschlagen: " + e.getMessage());
            System.err.println("   Das Modell könnte Bilder nicht verarbeiten. Versuche es trotzdem...");
        }

        System.out.println("\n✅ Verbindung OK! Du kannst jetzt 'extract' oder 'run' ausführen.");
    }

    // ==================== extract ====================
    private void cmdExtract(AppConfig config) {
        if (boardImage == null || cluesImage == null) {
            System.err.println("Fehler: --board und --clues sind erforderlich für 'extract'.");
            System.exit(1);
        }

        LlmClient client = new LlmClient(config.url(), config.model(), config.apiKey(), config.timeoutMs());

        // 1. Board extrahieren
        System.out.println("\n📋 Extrahiere Raster (Tatort)...");
        BoardExtractor boardExt = new BoardExtractor(client);
        Board board;
        try {
            board = boardExt.extract(boardImage);
        } catch (IOException e) {
            System.err.println("❌ Board-Extraktion fehlgeschlagen: " + e.getMessage());
            System.exit(1);
            return;
        }

        // 2. Validieren
        System.out.println("\n🔍 Validiere Raster...");
        BoardValidator validator = new BoardValidator(client);
        try {
            board = validator.validate(board, boardImage);
        } catch (IOException e) {
            System.err.println("❌ Validierung fehlgeschlagen: " + e.getMessage());
            System.exit(1);
            return;
        }

        // 3. Hinweise extrahieren
        System.out.println("\n📋 Extrahiere Personen & Hinweise...");
        CluesExtractor cluesExt = new CluesExtractor(client);
        List<Person> persons;
        try {
            persons = cluesExt.extract(cluesImage, board);
        } catch (IOException e) {
            System.err.println("❌ Hinweis-Extraktion fehlgeschlagen: " + e.getMessage());
            System.exit(1);
            return;
        }

        // 4. Speichern
        try {
            Files.createDirectories(outDir);
            boardExt.save(board, outDir.resolve("board.json"));
            cluesExt.save(persons, outDir.resolve("clues.json"));
        } catch (IOException e) {
            System.err.println("❌ Speichern fehlgeschlagen: " + e.getMessage());
            System.exit(1);
            return;
        }

        // 5. Zur Kontrolle anzeigen
        ConsoleRenderer renderer = new ConsoleRenderer();
        renderer.renderExtracted(board, persons);

        System.out.println("\n✅ Extraktion abgeschlossen! Dateien in: " + outDir.toAbsolutePath());
        System.out.println("   board.json + clues.json");
    }

    // ==================== solve ====================
    private void cmdSolve(AppConfig config) {
        Path boardPath = solveDir.resolve("board.json");
        Path cluesPath = solveDir.resolve("clues.json");

        if (!Files.exists(boardPath)) {
            System.err.println("❌ " + boardPath + " nicht gefunden. Führe zuerst 'extract' aus.");
            System.exit(1);
        }
        if (!Files.exists(cluesPath)) {
            System.err.println("❌ " + cluesPath + " nicht gefunden. Führe zuerst 'extract' aus.");
            System.exit(1);
        }

        // Board laden
        Board board;
        try {
            board = MAPPER.readValue(boardPath.toFile(), Board.class);
        } catch (IOException e) {
            System.err.println("❌ board.json konnte nicht geladen werden: " + e.getMessage());
            System.exit(1);
            return;
        }

        // Hinweise laden
        List<Person> persons;
        try {
            persons = MAPPER.readValue(cluesPath.toFile(),
                    new TypeReference<List<Person>>() {});
        } catch (IOException e) {
            System.err.println("❌ clues.json konnte nicht geladen werden: " + e.getMessage());
            System.exit(1);
            return;
        }

        // Alle Clues sammeln
        List<Clue> allClues = new ArrayList<>();
        for (Person p : persons) {
            if (p.getClues() != null) {
                allClues.addAll(p.getClues());
            }
        }

        // Pre-Solve-Validierung: alle referenzierten Objekte/Räume müssen auf dem Board existieren
        Set<String> boardObjects = new HashSet<>();
        for (Map.Entry<String, String> e : board.getObjects().entrySet()) {
            if (e.getValue() != null) boardObjects.add(e.getValue());
        }
        Set<String> boardRooms = new HashSet<>(board.getRooms().values());
        List<String> errors = new ArrayList<>();

        // Auto-Korrektur: unbekannte Objekte/Räume auf Board-Daten mappen
        for (Person p : persons) {
            if (p.getClues() == null) continue;
            for (Clue c : p.getClues()) {
                if (c.getObject() != null && !boardObjects.stream().anyMatch(o -> o.equalsIgnoreCase(c.getObject()))) {
                    String corrected = findClosestObject(c.getObject(), boardObjects);
                    if (corrected != null) {
                        System.out.println("🔧 Auto-Korrektur: '" + c.getObject() + "' → '" + corrected + "'");
                        c.setObject(corrected);
                    } else {
                        errors.add("⚠️ Person '" + p.getName() + "': Objekt '" + c.getObject()
                                + "' existiert NICHT auf dem Board! (keine Näherung möglich)");
                    }
                }
                if (c.getRoom() != null && !boardRooms.stream().anyMatch(r -> r.equalsIgnoreCase(c.getRoom()))) {
                    String corrected = findClosestRoom(c.getRoom(), boardRooms);
                    if (corrected != null) {
                        System.out.println("🔧 Auto-Korrektur: Raum '" + c.getRoom() + "' → '" + corrected + "'");
                        c.setRoom(corrected);
                    } else {
                        errors.add("⚠️ Person '" + p.getName() + "': Raum '" + c.getRoom()
                                + "' existiert NICHT auf dem Board!");
                    }
                }
            }
        }

        if (!errors.isEmpty()) {
            System.out.println("\n❌ Pre-Solve-Validierung fehlgeschlagen:");
            for (String e : errors) System.out.println(e);
            System.out.println("\nBitte board.json und/oder clues.json manuell korrigieren.");
            System.exit(1);
        }

        // Constraint-Propagation
        System.out.println("\n🧠 Führe Constraint-Propagation durch...");
        ConstraintPropagation prop = new ConstraintPropagation(board, allClues);
        Map<String, Set<ConstraintPropagation.Position>> domains = prop.propagate();

        if (domains == null) {
            System.err.println("❌ Widerspruch in den Constraints! Keine Lösung möglich.");
            System.exit(1);
            return;
        }

        // Domänen anzeigen
        System.out.println("\n  Domänen nach Propagation:");
        for (Map.Entry<String, Set<ConstraintPropagation.Position>> e : domains.entrySet()) {
            System.out.printf("    %-10s → %d Positionen%n", e.getKey(), e.getValue().size());
        }

        // Backtracking-Solver
        System.out.println("\n🔍 Suche alle Lösungen (Backtracking)...");
        BacktrackingSolver solver = new BacktrackingSolver(board, allClues);
        List<Solution> solutions = solver.solve(domains);

        // Ausgabe
        ConsoleRenderer renderer = new ConsoleRenderer();
        if (solutions.isEmpty()) {
            System.err.println("\n❌ KEINE Lösung gefunden!");
            System.err.println("   Dies deutet auf einen Lesefehler in den Bildern hin.");
            System.err.println("   Bitte überprüfe board.json und clues.json manuell.");
            System.exit(1);
        }

        renderer.renderAll(solutions, board);
    }

    // ==================== run (beides) ====================
    private void cmdRun(AppConfig config) {
        System.out.println("╔══════════════════════════════════════════════════╗");
        System.out.println("║  MURDOKU SOLVER – VOLLSTÄNDIGER LAUF          ║");
        System.out.println("╚══════════════════════════════════════════════════╝");

        // Schritt 1: check
        cmdCheck(config);

        // Schritt 2: extract
        if (boardImage == null) boardImage = Path.of("tatort.png");
        if (cluesImage == null) cluesImage = Path.of("hinweise.png");

        System.out.println("\n⏸️  Pause zur Kontrolle. Drücke Enter zum Fortsetzen...");
        try {
            System.in.read();
        } catch (IOException ignored) {}

        cmdExtract(config);

        // Schritt 3: solve
        System.out.println("\n⏸️  Pause zur Kontrolle. Drücke Enter zum Lösen...");
        try {
            System.in.read();
        } catch (IOException ignored) {}

        cmdSolve(config);

        System.out.println("\n✅ Fertig!");
    }

    // ==================== Auto-Korrektur-Hilfsmethoden ====================

    private String findClosestObject(String unknown, Set<String> boardObjects) {
        // Bigram-Overlap für bessere Treffer bei Halluzinationen (z.B. "Teppich"→"Sofa")
        return findClosestBigram(unknown.toLowerCase(), boardObjects);
    }

    private String findClosestRoom(String unknown, Set<String> boardRooms) {
        List<String> normalized = new ArrayList<>();
        for (String r : boardRooms) normalized.add(r.toLowerCase());
        return findClosestBigram(unknown.toLowerCase(), new HashSet<>(normalized));
    }

    private String findClosestBigram(String target, Set<String> candidates) {
        if (candidates.isEmpty()) return null;
        java.util.Set<Character> targetChars = new java.util.HashSet<>();
        for (char c : target.toCharArray()) targetChars.add(c);

        String best = null;
        double bestScore = -1;
        for (String c : candidates) {
            java.util.Set<Character> candChars = new java.util.HashSet<>();
            for (char ch : c.toLowerCase().toCharArray()) candChars.add(ch);
            // Jaccard-Ähnlichkeit auf Zeichenebene
            int overlap = 0;
            for (Character ch : targetChars) {
                if (candChars.contains(ch)) overlap++;
            }
            double score = (double) overlap / Math.max(target.length(), c.length());
            if (score > bestScore) {
                bestScore = score;
                best = c;
            }
        }
        // Nur akzeptieren wenn Mindest-Overlap erreicht
        return bestScore >= 0.25 ? best : null;
    }

    private int levenshtein(String a, String b) {
        int m = a.length(), n = b.length();
        int[][] dp = new int[m + 1][n + 1];
        for (int i = 0; i <= m; i++) dp[i][0] = i;
        for (int j = 0; j <= n; j++) dp[0][j] = j;
        for (int i = 1; i <= m; i++) {
            for (int j = 1; j <= n; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                        dp[i - 1][j - 1] + cost);
            }
        }
        return dp[m][n];
    }
}
