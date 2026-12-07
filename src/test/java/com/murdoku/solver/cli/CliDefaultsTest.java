package com.murdoku.solver.cli;

import com.murdoku.solver.Main;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Testet, dass die CLI-Befehle Defaults aus application.properties und fuer Bilder vorbelegen. */
class CliDefaultsTest {

    private static final String[] CONFIG_KEYS = {"murdoku.llm.url", "murdoku.llm.model",
            "murdoku.llm.apiKey", "murdoku.llm.timeoutMs"};

    @AfterEach
    void clearProperties() {
        for (String key : CONFIG_KEYS) {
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

    @Test
    void applicationPropertiesProvideLlmDefaults() throws Exception {
        Properties props = loadApplicationProperties();
        assertNotNull(props, "application.properties sollte im Classpath liegen");
        Main.applyConfig(props);

        var check = new CheckCommand();
        new CommandLine(check).parseArgs();
        assertEquals("http://localhost:1235/v1", check.url);
        assertEquals("qwen/qwen4-35b-a3b", check.model);
        assertEquals("not-needed", check.apiKey);
        assertEquals(600000L, check.timeoutMs);

        var extract = new ExtractCommand();
        new CommandLine(extract).parseArgs();
        assertEquals("http://localhost:1235/v1", extract.url);
        assertEquals("qwen/qwen4-35b-a3b", extract.model);
        assertEquals("not-needed", extract.apiKey);
        assertEquals(600000L, extract.timeoutMs);

        var run = new RunCommand();
        new CommandLine(run).parseArgs();
        assertEquals("http://localhost:1235/v1", run.url);
        assertEquals("qwen/qwen4-35b-a3b", run.model);
        assertEquals("not-needed", run.apiKey);
        assertEquals(600000L, run.timeoutMs);
    }

    private Properties loadApplicationProperties() throws Exception {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("application.properties")) {
            if (is == null) return null;
            Properties props = new Properties();
            props.load(is);
            return props;
        }
    }

    private void setRequiredProperties() {
        System.setProperty("murdoku.llm.url", "http://localhost:11434/v1/chat/completions");
        System.setProperty("murdoku.llm.model", "test-model");
        System.setProperty("murdoku.llm.apiKey", "test");
        System.setProperty("murdoku.llm.timeoutMs", "1000");
    }
}