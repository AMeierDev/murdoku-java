package com.murdoku.solver.cli;

import picocli.CommandLine.Command;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;

/** CLI-Befehl: check - prft Verbindung zum lokalen LLM-Server. */
@Command(name = "check", description = "Prft die Verbindung zum lokalen LLM-Server.")
public class CheckCommand implements Callable<Integer> {

    @picocli.CommandLine.Option(names = {"--url"}, defaultValue = "${murdoku.llm.url}")
    String url;

    @picocli.CommandLine.Option(names = {"--model"}, defaultValue = "${murdoku.llm.model}")
    String model;

    @picocli.CommandLine.Option(names = {"--apiKey"}, defaultValue = "${murdoku.llm.apiKey}")
    String apiKey;

    @picocli.CommandLine.Option(names = {"--timeout"}, defaultValue = "${murdoku.llm.timeoutMs}")
    long timeoutMs;

    @Override
    public Integer call() throws Exception {
        System.out.println("Prfe Verbindung zu " + url);
        System.out.println("Modell: " + model);

        // 1. Modelle auflisten
        try {
            String modelsJson = new com.murdoku.solver.extraction.LlmClient(url, model, apiKey, timeoutMs).listModels();
            System.out.println("\nVerfgbare Modelle:");
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var root = mapper.readTree(modelsJson);
            if (root.has("data")) {
                for (var m : root.path("data")) {
                    String id = m.path("id").asText("");
                    System.out.println("  - " + id);
                    if (id.equals(model)) {
                        System.out.println("    ^^^ GEWHLTES MODELL");
                    }
                }
            } else {
                System.out.println("  (keine Daten im Response)");
            }

            // 2. Vision-Test mit einem selbst erzeugten Testbild
            Path testImg = createTestImage();
            boolean visionOk = new com.murdoku.solver.extraction.LlmClient(url, model, apiKey, timeoutMs).visionTest(testImg);
            Files.deleteIfExists(testImg);

            if (visionOk) {
                System.out.println("\nVision-Test: OK - das Modell kann Bilder sehen.");
            } else {
                System.err.println("\n!! Vision-Test FEHLGESCHLAGEN!");
                System.err.println("   Das Modell sieht keine Bilder. Bitte ein visuell-fhiges Modell laden.");
                return 1;
            }

            System.out.println("\nOK - alles bereit zum Lsen von Murdoku-Rtseln.");
            return 0;

        } catch (IOException e) {
            System.err.println("FEHLER: " + e.getMessage());
            System.err.println("Prfe ob der lokale Server unter " + url + " luft.");
            return 1;
        }
    }

    /** Erzeugt ein einfaches Testbild (rotes Quadrat) f\u00fcr den Vision-Test. */
    private Path createTestImage() throws IOException {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setColor(java.awt.Color.RED);
        g.fillRect(0, 0, 64, 64);
        g.dispose();

        Path tmp = Files.createTempFile("murdoku-test", ".png");
        javax.imageio.ImageIO.write(img, "PNG", tmp.toFile());
        return tmp;
    }
}