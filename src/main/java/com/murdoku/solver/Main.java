package com.murdoku.solver;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Properties;

/**
 * Haupteinstiegspunkt fuer das Murdoku Solver CLI.
 * Unterstuetzt die Befehle: check, extract, solve, run
 */
@Command(name = "murdoku-solver", subcommands = {
    com.murdoku.solver.cli.CheckCommand.class,
    com.murdoku.solver.cli.ExtractCommand.class,
    com.murdoku.solver.cli.SolveCommand.class,
    com.murdoku.solver.cli.RunCommand.class
}, description = "Lst Murdoku-Rtsel aus Bildern oder JSON-Daten.")
public class Main implements Runnable {

    @Option(names = {"-h", "--help"}, usageHelp = true)
    boolean helpRequested;

    public static void main(String[] args) throws Exception {
        // Konfiguration laden (application.properties ueberschreibbar per CLI)
        applyConfig(loadConfig());

        int rc = new CommandLine(new Main())
            .setCaseInsensitiveEnumValuesAllowed(true)
            .execute(args);
        System.exit(rc);
    }

    @Override
    public void run() {
        // Kein Standard-Command - muss einen Subcommand aufrufen
        System.out.println("Murdoku Solver v1.0");
        System.out.println("Verfuegbare Befehle: check, extract, solve, run");
        System.out.println();
        System.out.println("Beispiele:");
        System.out.println("  murdoku-solver check");
        System.out.println("  murdoku-solver extract --board tatort.png --clues hinweise.png --out work/");
        System.out.println("  murdoku-solver solve --dir work/");
        System.out.println("  murdoku-solver run --board tatort.png --clues hinweise.png");
    }

    private static Properties loadConfig() throws IOException {
        Properties props = new Properties();
        // Versuche application.properties zu laden
        try (var is = Main.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (is != null) props.load(is);
        }
        return props;
    }

    /**uebernimmt Konfiguration in System-Properties, damit picocli ${...}-Defaults greifen.*/
    public static void applyConfig(Properties props) {
        for (String name : props.stringPropertyNames()) {
            System.setProperty(name, props.getProperty(name));
        }
    }
}