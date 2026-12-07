package com.murdoku.solver.cli;

import picocli.CommandLine.Command;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import com.murdoku.solver.model.Person;
import com.murdoku.solver.model.Solution;
import java.util.List;
import java.util.concurrent.Callable;

/** CLI-Befehl: solve - lst das Murdoku-Rtsel aus JSON-Daten. */
@Command(name = "solve", description = "Lst ein Murdoku-Rtsel aus board.json und clues.json.")
public class SolveCommand implements Callable<Integer> {

    @picocli.CommandLine.Option(names = {"--dir"}, required = true)
    Path workDir;

    @Override
    public Integer call() throws Exception {
        if (!Files.exists(workDir)) {
            System.err.println("FEHLER: Verzeichnis nicht gefunden: " + workDir);
            return 1;
        }

        var validation = new com.murdoku.solver.validation.ValidationService();
        var board = validation.parseBoardFile(workDir.resolve("board.json"));
        List<Person> persons = validation.parseCluesFile(workDir.resolve("clues.json"));

        // Validierung
        List<String> errors = validation.validateClues(persons, board);
        if (!errors.isEmpty()) {
            System.err.println("\nWARNUNG - Hinweise-Validierung:");
            for (String err : errors) System.err.println("  " + err);
        }

        // Solver starten
        var solver = new com.murdoku.solver.solver.MurdokuSolver(board, persons);
        List<Solution> solutions = solver.solve();

        // Ergebnis anzeigen
        if (solutions.isEmpty()) {
            System.err.println("\nFEHLER: Keine Lsung gefunden!");
            System.err.println("Dies deutet auf einen Lesefehler hin.");
            return 1;
        }

        com.murdoku.solver.rendering.BoardRenderer.render(solutions, persons);

        if (solutions.size() > 1) {
            System.err.println("\n!! Mehr als eine Lsung gefunden (" + solutions.size() + ")!");
            System.err.println("   Dies deutet auf einen Lesefehler hin.");
        }

        return 0;
    }
}