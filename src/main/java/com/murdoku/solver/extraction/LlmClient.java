package com.murdoku.solver.extraction;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared HTTP-Client fuer den lokalen OpenAI-kompatiblen Server. Nutzt explizit HTTP/1.1 (JDK 21 default = HTTP/2, haengt mit lokalen Servern). */
public class LlmClient {
    private final String baseUrl;
    private final String model;
    private final String apiKey;
    private final Duration timeout;

    public LlmClient(String baseUrl, String model, String apiKey, long timeoutMs) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.model = model;
        this.apiKey = apiKey;
        this.timeout = Duration.ofMillis(timeoutMs);
    }

    public static String imageToBase64(Path path) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes);
    }

    private String buildChatPayload(String systemPrompt, String userText, boolean withImage, String imageBase64) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"model\": \"" + model + "\",\n");
        sb.append("  \"messages\": [\n");
        sb.append("    {\"role\": \"system\", \"content\": " + escapeJson(systemPrompt) + "},\n");
        if (withImage) {
            sb.append("    {\"role\": \"user\", \"content\": [\n");
            sb.append("      {\"type\": \"text\", \"text\": " + escapeJson(userText) + "},\n");
            sb.append("      {\"type\": \"image_url\", \"image_url\": {\"url\": \"" + imageBase64 + "\"}}\n");
            sb.append("    ]}\n");
        } else {
            sb.append("    {\"role\": \"user\", \"content\": " + escapeJson(userText) + "}\n");
        }
        sb.append("  ],\n");
        sb.append("  \"temperature\": 0,\n");
        sb.append("  \"max_tokens\": 8192\n");
        sb.append("}");
        return sb.toString();
    }

    public String chat(String systemPrompt, String userText, Path imagePath) throws IOException, InterruptedException {
        String imageBase64 = imageToBase64(imagePath);
        String jsonPayload = buildChatPayload(systemPrompt, userText, true, imageBase64);
        return sendRequest(jsonPayload);
    }

    public String chatTextOnly(String systemPrompt, String userText) throws IOException, InterruptedException {
        String jsonPayload = buildChatPayload(systemPrompt, userText, false, null);
        return sendRequest(jsonPayload);
    }

    private String sendRequest(String jsonPayload) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout)
                .build();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/chat/completions"))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .timeout(timeout)
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("LLM-Anfrage fehlgeschlagen: HTTP " + response.statusCode()
                    + "\nResponse: " + response.body().substring(0, Math.min(500, response.body().length())));
        }

        return extractContent(response.body());
    }

    public String listModels() throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout)
                .build();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/models"))
                .header("Authorization", "Bearer " + apiKey)
                .timeout(timeout)
                .GET()
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("Modell-Liste konnte nicht abgerufen werden: HTTP " + response.statusCode());
        }

        return response.body();
    }

    public boolean visionTest(Path testImagePath) throws IOException, InterruptedException {
        String imageBase64 = imageToBase64(testImagePath);
        String jsonPayload = buildChatPayload("", "Was siehst du auf diesem Bild? Antworte nur mit der Farbe.", true, imageBase64);

        HttpClient client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout)
                .build();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/chat/completions"))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .timeout(timeout)
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) return false;
        String content = extractContent(response.body()).toLowerCase().trim();
        return content.contains("rot") || content.contains("red");
    }

    /** Extrahiert den Textinhalt aus einer OpenAI-kompatiblen Chat-Response. */
    private static String extractContent(String json) {
        try {
            int choicesStart = json.indexOf("\"choices\"");
            if (choicesStart == -1) return "";
            int contentStart = json.indexOf("\"content\"", choicesStart);
            if (contentStart == -1) return "";
            int colonPos = json.indexOf(":", contentStart + 9);
            if (colonPos == -1) return "";
            int stringStart = json.indexOf("\"", colonPos + 1);
            if (stringStart == -1) return "";

            // Finde das schliessende Anfuehrungszeichen, beachte Escapes
            int endQuote = findClosingQuote(json, stringStart + 1);
            if (endQuote == -1) return "";

            String rawContent = json.substring(stringStart + 1, endQuote);
            return removeThinkingBlocks(rawContent).trim();
        } catch (Exception e) {
            return "";
        }
    }

    /** Entfernt <thinking>...</thinking> oder ```xml...``` Bloecke aus dem Text. */
    private static String removeThinkingBlocks(String text) {
        // XML-style thinking blocks
        Pattern xmlPattern = Pattern.compile("<thinking>[\\s\\S]*?</thinking>", Pattern.CASE_INSENSITIVE);
        Matcher m = xmlPattern.matcher(text);
        if (m.find()) return m.replaceAll("").trim();

        // Code-block style thinking
        Pattern codeBlockPattern = Pattern.compile("```(?:xml|text)?[\\s\\S]*?```", Pattern.CASE_INSENSITIVE);
        m = codeBlockPattern.matcher(text);
        if (m.find()) return m.replaceAll("").trim();

        return text;
    }

    /** Findet das schliessende Anfuehrungszeichen unter Beruecksichtigung von Escapes. */
    private static int findClosingQuote(String json, int start) {
        for (int i = start; i < json.length(); i++) {
            if (json.charAt(i) == '\\' && i + 1 < json.length()) {
                i++; // skip escaped char
                continue;
            }
            if (json.charAt(i) == '"') return i;
        }
        return -1;
    }

    /** Fallback: extrahiert JSON aus einer Antwort, falls kein content-Feld gefunden wurde. */
    private static String fallbackExtract(String json) {
        // Suche nach dem ersten { und dem letzten }
        int firstBrace = json.indexOf('{');
        if (firstBrace == -1) return "";
        int lastBrace = json.lastIndexOf('}');
        if (lastBrace <= firstBrace) return "";
        String candidate = json.substring(firstBrace, lastBrace + 1);

        // Pruefe ob es gueltiges JSON ist (einfach: oeffnende und schliessende Klammern matchen)
        int openCount = 0;
        for (int i = 0; i < candidate.length(); i++) {
            char c = candidate.charAt(i);
            if (c == '{') openCount++;
            else if (c == '}') openCount--;
            if (openCount == 0) return candidate.substring(0, i + 1);
        }
        return "";
    }

    /** Escaptet einen String fuer JSON-Strings. */
    private static String escapeJson(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default: sb.append(c);
            }
        }
        sb.append("\"");
        return sb.toString();
    }

    public String getBaseUrl() { return baseUrl; }
    public String getModel() { return model; }
}
