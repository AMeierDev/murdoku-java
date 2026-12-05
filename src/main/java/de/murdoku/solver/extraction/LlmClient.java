package de.murdoku.solver.extraction;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.murdoku.solver.util.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * OpenAI-kompatibler LLM-Client für lokale Server (Bionic).
 * Verwendet direkte HTTP/1.1-Calls – keine Abhängigkeit von einer spezifischen
 * LangChain4j-API-Version.
 */
public class LlmClient {

    private static final Logger log = Logger.forClass(Logger.class);
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    private final String baseUrl;
    private final String model;
    private final Duration timeout;
    private final String apiKey;
    private final java.net.http.HttpClient httpClient;

    public LlmClient(String baseUrl, String model, String apiKey, long timeoutMs) {
        this.baseUrl = baseUrl;
        this.model = model;
        this.timeout = Duration.ofMillis(timeoutMs);
        this.apiKey = apiKey;

        // HTTP/1.1 explizit – vermeidet Probleme mit JDK-HTTP/2-Upgrade
        this.httpClient = java.net.http.HttpClient.newBuilder()
                .version(java.net.http.HttpClient.Version.HTTP_1_1)
                .connectTimeout(this.timeout)
                .build();

        log.info("LLM-Client initialisiert: URL={}, Modell={}, Timeout={}ms", baseUrl, model, timeoutMs);
    }

    /**
     * Sendet eine Anfrage mit Bild und Text-Prompt an das LLM.
     */
    public String chatWithImage(Path imagePath, String prompt) throws IOException {
        byte[] imageBytes = Files.readAllBytes(imagePath);
        String base64Image = Base64.getEncoder().encodeToString(imageBytes);

        String systemPrompt = """
            Du bist ein präziser Analytiker von Murdoku-Rätseln.
            Antworte NUR mit gültigem JSON. Keine Erklärungen, keine Markdown-Blöcke.
            Falls du kein JSON ausgeben kannst, gib reines JSON ohne Code-Fence zurück.
            """;

        String userPrompt = prompt + "\n\n" + buildSchema();

        // Multi-modal: Text + Bild als image_url
        String body = multiModalBody(systemPrompt, userPrompt, base64Image);

        log.info("Sende Anfrage an LLM (Modell: {})...", model);

        java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create(baseUrl + "/v1/chat/completions"))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body))
                .timeout(timeout)
                .build();

        java.net.http.HttpResponse<String> response;
        try {
            response = httpClient.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("LLM-Anfrage unterbrochen", e);
        }

        if (response.statusCode() != 200) {
            throw new IOException("LLM-Anfrage fehlgeschlagen (Status " + response.statusCode() + "): " + response.body());
        }

        String answer = extractAnswer(response.body());
        log.info("LLM-Antwort erhalten ({} Zeichen)", answer != null ? answer.length() : 0);
        return answer;
    }

    /**
     * Sendet eine Text-only Anfrage an das LLM.
     */
    public String chat(String prompt) {
        log.info("Sende Text-Anfrage an LLM (Modell: {})...", model);

        try {
            String body = """
                {"model":"%s","messages":[{"role":"system","content":"Du bist ein präziser Analytiker von Murdoku-Rätseln. Antworte NUR mit gültigem JSON."},{"role":"user","content":"%s"}],"temperature":0,"max_tokens":4096}
                """.formatted(model, prompt.replace("\"", "\\\""));

            java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(baseUrl + "/v1/chat/completions"))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body))
                    .timeout(timeout)
                    .build();

            java.net.http.HttpResponse<String> response;
            try {
                response = httpClient.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("LLM-Anfrage unterbrochen", e);
            }

            if (response.statusCode() != 200) {
                throw new IOException("LLM-Anfrage fehlgeschlagen (Status " + response.statusCode() + "): " + response.body());
            }

            String answer = extractAnswer(response.body());
            log.info("LLM-Antwort erhalten ({} Zeichen)", answer != null ? answer.length() : 0);
            return answer;
        } catch (IOException e) {
            log.error("Fehler bei LLM-Anfrage: {}", e.getMessage());
            throw new RuntimeException("LLM-Anfrage fehlgeschlagen", e);
        }
    }

    /**
     * Prüft die Verbindung zum lokalen Server.
     */
    public boolean checkConnection() {
        try {
            java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(baseUrl + "/v1/models"))
                    .GET()
                    .header("Authorization", "Bearer " + apiKey)
                    .timeout(timeout)
                    .build();

            java.net.http.HttpResponse<String> response = httpClient.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                log.info("Verbindung erfolgreich! Server antwortet.");
                return true;
            } else {
                log.warn("Server antwortet mit Status {}: {}", response.statusCode(), response.body());
                return false;
            }
        } catch (Exception e) {
            log.error("Verbindungsprüfung fehlgeschlagen: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Prüft, ob das Modell Vision unterstützt (Testbild senden).
     */
    public boolean checkVisionSupport() throws IOException {
        byte[] testImage = createTestImage();
        String base64Image = Base64.getEncoder().encodeToString(testImage);

        String prompt = "Was siehst du auf diesem Bild? Antworte mit 'rot' wenn es rot ist.";

        java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create(baseUrl + "/v1/chat/completions"))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .timeout(timeout)
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(
                        """
                        {"model":"%s","messages":[
                            {"role":"system","content":"Du bist ein präziser Analytiker. Antworte nur mit dem Wort 'rot' wenn das Bild rot ist."},
                            {"role":"user","content":[{"type":"text","text":"%s"},{"type":"image_url","image_url":{"url":"data:image/png;base64,%s"}}]}
                        ],"temperature":0,"max_tokens":10}
                        """.formatted(model, prompt.replace("\"", "\\\""), base64Image)))
                .build();

        java.net.http.HttpResponse<String> response;
        try {
            response = httpClient.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Vision-Test unterbrochen", e);
        }

        if (response.statusCode() == 200) {
            String answer = extractAnswer(response.body());
            log.info("Vision-Test: Antwort = '{}'", answer);
            return answer.toLowerCase().contains("rot");
        } else {
            log.warn("Vision-Test fehlgeschlagen (Status {}): {}", response.statusCode(), response.body());
            return false;
        }
    }

    /**
     * Baut den JSON-Body für eine Text-only Anfrage.
     */
    private String textOnlyBody(String systemPrompt, String userPrompt) {
        return """
            {"model":"%s","messages":[
                {"role":"system","content":"%s"},
                {"role":"user","content":"%s"}
            ],"temperature":0,"max_tokens":4096}
            """.formatted(model, systemPrompt.replace("\"", "\\\""), userPrompt.replace("\"", "\\\""));
    }

    /**
     * Baut den JSON-Body für eine Multi-modal Anfrage (Text + Bild).
     */
    private String multiModalBody(String systemPrompt, String userPrompt, String base64Image) {
        return """
            {"model":"%s","messages":[
                {"role":"system","content":"%s"},
                {"role":"user","content":[{"type":"text","text":"%s"},{"type":"image_url","image_url":{"url":"data:image/png;base64,%s"}}]}
            ],"temperature":0,"max_tokens":4096}
            """.formatted(model, systemPrompt.replace("\"", "\\\""), userPrompt.replace("\"", "\\\""), base64Image);
    }

    /**
     * Extrahiert die Antwort aus der LLM-Antwort.
     */
    private String extractAnswer(String responseBody) {
        try {
            Map<String, Object> json = JSON_MAPPER.readValue(responseBody, Map.class);
            List<Map<String, Object>> choices = (List<Map<String, Object>>) json.get("choices");
            if (choices != null && !choices.isEmpty()) {
                Map<String, Object> choice = choices.get(0);
                Map<String, Object> message = (Map<String, Object>) choice.get("message");
                return (String) message.get("content");
            }
        } catch (Exception e) {
            log.warn("Konnte Antwort nicht parsen: {}", e.getMessage());
        }
        return "";
    }

    /**
     * Erstellt ein kleines Testbild (1x1 Pixel, rot).
     */
    private byte[] createTestImage() throws IOException {
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        try (java.util.zip.DeflaterOutputStream dos = new java.util.zip.DeflaterOutputStream(baos)) {
            writeChunk(baos, "IHDR", new byte[]{0, 1, 0, 1, 8, 2, 0, 0, 0});
            dos.write(new byte[]{(byte) 0x78, (byte) 0x9C, (byte) 0x03, (byte) 0x00, (byte) 0x01, (byte) 0x00, (byte) 0x01});
            dos.flush();
        }
        writeChunk(baos, "IEND", new byte[0]);
        return baos.toByteArray();
    }

    private void writeChunk(java.io.OutputStream out, String type, byte[] data) throws IOException {
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        buf.write(type.getBytes("ASCII"));
        buf.write(data);
        int crc = crc32(buf.toByteArray());
        out.write(new byte[]{(byte)(crc >> 24), (byte)(crc >> 16), (byte)(crc >> 8), (byte)crc});
    }

    private int crc32(byte[] data) {
        int crc = 0xFFFFFFFF;
        for (byte b : data) {
            crc ^= (b & 0xFF);
            for (int i = 0; i < 8; i++) {
                if ((crc & 1) != 0) crc = (crc >>> 1) ^ 0xEDB88320;
                else crc = crc >>> 1;
            }
        }
        return crc ^ 0xFFFFFFFF;
    }

    /**
     * Baut ein JSON-Schema für die Antwort.
     */
    private String buildSchema() {
        // Wird dynamisch je nach Extraktor gesetzt
        return "";
    }

    public String getModel() {
        return model;
    }

    public Duration getTimeout() {
        return timeout;
    }
}
