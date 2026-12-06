package de.murdoku.solver.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Lädt Konfiguration aus application.properties und CLI-Optionen.
 * CLI-Parameter überschreiben die Datei-Einstellungen.
 */
public record AppConfig(String url, String model, String apiKey, long timeoutMs) {

    private static final String DEFAULT_URL = "http://localhost:1235";
    private static final String DEFAULT_MODEL = "qwen3.8-35b-a3b-distill";
    private static final String DEFAULT_API_KEY = "not-needed";
    private static final long DEFAULT_TIMEOUT_MS = 600_000; // 10 Minuten

    public AppConfig(String url, String model, String apiKey, Long timeoutMs) {
        this(
                resolve(url, DEFAULT_URL),
                resolve(model, DEFAULT_MODEL),
                resolve(apiKey, DEFAULT_API_KEY),
                timeoutMs != null ? timeoutMs : DEFAULT_TIMEOUT_MS
        );
    }

    private static String resolve(String cliValue, String defaultValue) {
        return (cliValue != null && !cliValue.isEmpty()) ? cliValue : defaultValue;
    }

    /**
     * Lädt application.properties aus src/main/resources.
     */
    public static AppConfig fromProperties() throws IOException {
        Properties props = new Properties();
        Path propsFile = Path.of("src/main/resources/application.properties");
        if (Files.exists(propsFile)) {
            try (var is = Files.newInputStream(propsFile)) {
                props.load(is);
            }
        }

        return new AppConfig(
                getProp(props, "llm.url"),
                getProp(props, "llm.model"),
                getProp(props, "llm.apiKey"),
                Long.parseLong(getProp(props, "llm.timeoutMs", String.valueOf(DEFAULT_TIMEOUT_MS)))
        );
    }

    private static String getProp(Properties props, String key) {
        return props.getProperty(key);
    }

    private static String getProp(Properties props, String key, String defaultValue) {
        return props.getProperty(key, defaultValue);
    }
}
