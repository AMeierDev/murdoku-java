package com.murdoku.solver.cli;

import picocli.CommandLine.Command;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

/** CLI-Befehl: run - f\u00fchrt check + extract + solve nacheinander aus. */
@Command(name = "run", description = "Fhrt check -> extract -> solve mit Pausen zur Kontrolle.")
public class RunCommand implements Callable<Integer> {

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
        System.out.println("=== MURDOKU SOLVER ===");
        System.out.println();

        // Schritt 1: Check
        System.out.println("--- Schritt 1/3: Verbindung prfen ---");
        var check = new CheckCommand();
        check.url = url; check.model = model; check.apiKey = apiKey; check.timeoutMs = timeoutMs;
        int rc = check.call();
        if (rc != 0) return rc;

        System.out.println("\n[Dr\u00fccke Enter zum Fortsetzen...]");
        System.in.read();

        // Schritt 2: Extract
        System.out.println("\n--- Schritt 2/3: Bilder extrahieren ---");
        var extract = new ExtractCommand();
        extract.url = url; extract.model = model; extract.apiKey = apiKey; extract.timeoutMs = timeoutMs;
        extract.boardImage = boardImage; extract.cluesImage = cluesImage; extract.outDir = outDir;
        rc = extract.call();
        if (rc != 0) return rc;

        System.out.println("\n[Dr\u00fccke Enter zum Fortsetzen...]");
        System.in.read();

        // Schritt 3: Solve
        System.out.println("\n--- Schritt 3/3: Rtsel lsen ---");
        var solve = new SolveCommand();
        solve.workDir = outDir;
        rc = solve.call();

        return rc;
    }
}