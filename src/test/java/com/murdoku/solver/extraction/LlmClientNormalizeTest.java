package com.murdoku.solver.extraction;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests fuer die Antwort-Normalisierung in LlmClient: LLMs liefern JSON in
 * verschiedenen, oft kaputten Varianten zurueck (Markdown-Zaeune,
 * doppelt-kodierte JSON-Strings, escapte Quotes).
 */
class LlmClientNormalizeTest {

    @Test
    void normalizeLlmJson_plainJson_unchanged() {
        String json = "{\"rows\": 6, \"cols\": 6}";
        assertEquals(json, LlmClient.normalizeLlmJson(json));
    }

    /** Der tatsaechliche Fehler aus dem Nutzer-Lauf: "{\ -> unexpected '\'. */
    @Test
    void normalizeLlmJson_escapedBodyWithoutOuterQuotes_isDecoded() {
        String escaped = "{\\\"rows\\\": 6, \\\"cols\\\": 6}";
        String normalized = LlmClient.normalizeLlmJson(escaped);
        assertEquals("{\"rows\": 6, \"cols\": 6}", normalized);
        assertDoesNotThrow(() -> new com.fasterxml.jackson.databind.ObjectMapper().readTree(normalized));
    }

    @Test
    void normalizeLlmJson_doublyEncodedJsonString_isDecoded() {
        // LLM liefert den kompletten Inhalt als JSON-String-Literal:
        String doubled = "\"{\\\"rows\\\": 6, \\\"cols\\\": 6}\"";
        String normalized = LlmClient.normalizeLlmJson(doubled);
        assertEquals("{\"rows\": 6, \"cols\": 6}", normalized);
    }

    @Test
    void normalizeLlmJson_tripleEncoded_isFullyDecoded() {
        String plain = "{\"rows\": 6}";
        String doubled = jsonStringify(plain);
        String tripled = jsonStringify(doubled);
        assertEquals(plain, LlmClient.normalizeLlmJson(tripled));
    }

    /** Machte aus einem String ein JSON-String-Literal (Quotes + Escapes). */
    private static String jsonStringify(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"') sb.append("\\\"");
            else if (c == '\\') sb.append("\\\\");
            else sb.append(c);
        }
        return sb.append('"').toString();
    }

    @Test
    void normalizeLlmJson_markdownFence_isStripped() {
        String fenced = "```json\n{\"rows\": 6}\n```";
        assertEquals("{\"rows\": 6}", LlmClient.normalizeLlmJson(fenced));
    }

    @Test
    void normalizeLlmJson_fenceWithoutLanguage_isStripped() {
        String fenced = "```\n{\"rows\": 6}\n```";
        assertEquals("{\"rows\": 6}", LlmClient.normalizeLlmJson(fenced));
    }

    @Test
    void normalizeLlmJson_fenceCombinedWithEscapedBody_isHandled() {
        String combo = "```json\n{\\\"rows\\\": 6}\n```";
        assertEquals("{\"rows\": 6}", LlmClient.normalizeLlmJson(combo));
    }

    @Test
    void normalizeLlmJson_nullReturnsEmpty() {
        assertEquals("", LlmClient.normalizeLlmJson(null));
    }

    @Test
    void extractContent_handlesEscapedJsonContent() {
        // Simulierte OpenAI-Antwort, deren content-Wert doppelt-kodiertes JSON ist.
        String response = "{\"choices\": [{\"message\": {\"role\": \"assistant\", "
                + "\"content\": \"{\\\"rows\\\": 6, \\\"cols\\\": 6, \\\"rooms\\\": {\\\"0,0\\\": \\\"A\\\"}}\"}}]}";
        String content = LlmClient.extractContent(response);
        assertDoesNotThrow(() -> new com.fasterxml.jackson.databind.ObjectMapper().readTree(content));
        assertTrue(content.startsWith("{"));
        assertFalse(content.contains("\\\""));
    }

    @Test
    void extractContent_handlesThinkingBlock() {
        String response = "{\"choices\": [{\"message\": {"
                + "\"content\": \"<thinking>denke nach</thinking>{\\\"rows\\\": 4}\"}}]}";
        String content = LlmClient.extractContent(response);
        assertTrue(content.startsWith("{"));
    }
}