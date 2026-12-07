package com.murdoku.solver.cli;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Testet, dass die CLI-Befehle die Beispieler-Bilder als Defaults vorbelegen. */
class CliDefaultsTest {

    private final String[] requiredProperties = {"murdoku.llm.url", "murdoku.llm.model",
            "murdoku.llm.apiKey", "murdoku.llm.timeoutMs"};

    @AfterEach
    void clearProperties() {
        for (String key : requiredProperties) {
            System.clearProperty(key);
        }
    }

    @Test
    void extractCommandUsesExampleImagesAsDefaults() {
        setRequiredProperties();
        var cmd = new ExtractCommand();
        new CommandLine(cmd).parseArgs();

        assertEquals(Path.of("cases/example/board.png"), cmd.boardImage);
        assertEquals(Path.of("cases/example/clues.png"), cmd.cluesImage);
    }

    @Test
    void runCommandUsesExampleImagesAsDefaults() {
        setRequiredProperties();
        var cmd = new RunCommand();
        new CommandLine(cmd).parseArgs();

        assertEquals(Path.of("cases/example/board.png"), cmd.boardImage);
        assertEquals(Path.of("cases/example/clues.png"), cmd.cluesImage);
    }

    @Test
    void extractCommandAllowsOverridingImageOptions() {
        setRequiredProperties();
        var cmd = new ExtractCommand();
        new CommandLine(cmd).parseArgs("--board", "other/board.png", "--clues", "other/clues.png");

        assertEquals(Path.of("other/board.png"), cmd.boardImage);
        assertEquals(Path.of("other/clues.png"), cmd.cluesImage);
    }

    private void setRequiredProperties() {
        System.setProperty("murdoku.llm.url", "http://localhost:11434/v1/chat/completions");
        System.setProperty("murdoku.llm.model", "test-model");
        System.setProperty("murdoku.llm.apiKey", "test");
        System.setProperty("murdoku.llm.timeoutMs", "1000");
    }
}