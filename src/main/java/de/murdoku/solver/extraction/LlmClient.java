package de.murdoku.solver.extraction;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.murdoku.solver.util.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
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
     * Prüft, ob das Modell Vision unterstützt.
     * Zuerst wird die capability aus /v1/models geprüft; falls nicht verfügbar,
     * wird ein Testbild gesendet (größer als 1x1 Pixel).
     */
    public boolean checkVisionSupport() throws IOException {
        // 1. Capability aus /api/v1/models prüfen (dort sind capabilities enthalten)
        try {
            java.net.http.HttpRequest modelsReq = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(baseUrl + "/api/v1/models"))
                    .GET()
                    .header("Authorization", "Bearer " + apiKey)
                    .timeout(timeout)
                    .build();
            java.net.http.HttpResponse<String> modelsResp = httpClient.send(modelsReq, java.net.http.HttpResponse.BodyHandlers.ofString());

            if (modelsResp.statusCode() == 200) {
                Map<String, Object> modelsData = JSON_MAPPER.readValue(modelsResp.body(), Map.class);
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> modelsList = (List<Map<String, Object>>) modelsData.get("data");
                if (modelsList == null) {
                    // LM Studio gibt {"models": [...]} zurück
                    modelsList = (List<Map<String, Object>>) modelsData.get("models");
                }
                if (modelsList != null) {
                    for (Map<String, Object> m : modelsList) {
                        String key = (String) m.get("key");
                        if (model.equals(key)) {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> caps = (Map<String, Object>) m.get("capabilities");
                            if (caps != null && Boolean.TRUE.equals(caps.get("vision"))) {
                                log.info("Vision-Unterstützung bestätigt (aus /v1/models).");
                                return true;
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Konnte capabilities nicht aus /v1/models lesen: {}", e.getMessage());
        }

        // 2. Fallback: Testbild senden (größer als 1x1 Pixel)
        byte[] testImage = createTestImage(64, 64); // 64x64 Pixel rot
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
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            List<Map<String, Object>> messages = new ArrayList<>();
            Map<String, Object> sysMsg = new LinkedHashMap<>();
            sysMsg.put("role", "system");
            sysMsg.put("content", systemPrompt);
            messages.add(sysMsg);
            Map<String, Object> userMsg = new LinkedHashMap<>();
            userMsg.put("role", "user");
            userMsg.put("content", userPrompt);
            messages.add(userMsg);
            body.put("messages", messages);
            body.put("temperature", 0);
            body.put("max_tokens", 4096);
            return JSON_MAPPER.writeValueAsString(body);
        } catch (IOException e) {
            throw new RuntimeException("Fehler beim Erzeugen des Request-Body: " + e.getMessage(), e);
        }
    }

    /**
     * Baut den JSON-Body für eine Multi-modal Anfrage (Text + Bild).
     */
    private String multiModalBody(String systemPrompt, String userPrompt, String base64Image) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            List<Map<String, Object>> messages = new ArrayList<>();
            Map<String, Object> sysMsg = new LinkedHashMap<>();
            sysMsg.put("role", "system");
            sysMsg.put("content", systemPrompt);
            messages.add(sysMsg);
            Map<String, Object> userMsg = new LinkedHashMap<>();
            userMsg.put("role", "user");
            List<Map<String, Object>> contentParts = new ArrayList<>();
            Map<String, Object> textPart = new LinkedHashMap<>();
            textPart.put("type", "text");
            textPart.put("text", userPrompt);
            contentParts.add(textPart);
            Map<String, Object> imagePart = new LinkedHashMap<>();
            imagePart.put("type", "image_url");
            Map<String, Object> imageUrl = new LinkedHashMap<>();
            imageUrl.put("url", "data:image/png;base64," + base64Image);
            imagePart.put("image_url", imageUrl);
            contentParts.add(imagePart);
            userMsg.put("content", contentParts);
            messages.add(userMsg);
            body.put("messages", messages);
            body.put("temperature", 0);
            body.put("max_tokens", 4096);
            return JSON_MAPPER.writeValueAsString(body);
        } catch (IOException e) {
            throw new RuntimeException("Fehler beim Erzeugen des Request-Body: " + e.getMessage(), e);
        }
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
     * Erstellt ein Testbild (breit x hoch Pixel, rot).
     */
    private byte[] createTestImage(int width, int height) throws IOException {
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        try (java.util.zip.DeflaterOutputStream dos = new java.util.zip.DeflaterOutputStream(baos)) {
            // IHDR: width(4), height(4), bitDepth=8, colorType=2(RGB), compression=0, filter=0, interlace=0
            writeChunk(baos, "IHDR", new byte[]{
                (byte)(width >> 24), (byte)(width >> 16), (byte)(width >> 8), (byte)width,
                (byte)(height >> 24), (byte)(height >> 16), (byte)(height >> 8), (byte)height,
                8, 2, 0, 0, 0
            });
            // Bildzeilen: jede Zeile beginnt mit Filter-Byte 0, dann RGB-Pixel
            for (int y = 0; y < height; y++) {
                dos.write(0); // filter byte
                for (int x = 0; x < width; x++) {
                    dos.write((byte) 255); // R
                    dos.write(0);          // G
                    dos.write(0);          // B
                }
            }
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
