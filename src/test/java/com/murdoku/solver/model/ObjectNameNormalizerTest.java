package com.murdoku.solver.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests fuer ObjectNameNormalizer: mappt LLM-Objektnamen ("Bücherregal",
 * "Sessel" ...) auf kanonische Enum-Namen ("REGAL", "STUHL" ...).
 * Unbekannte Namen bleiben UNBEKANNT (blockieren nicht).
 */
class ObjectNameNormalizerTest {

    @Test
    void normalize_exactEnumNamesAndDisplays() {
        assertEquals("REGAL", ObjectNameNormalizer.normalize("REGAL"));
        assertEquals("REGAL", ObjectNameNormalizer.normalize("Regal"));
        assertEquals("PFLANZE", ObjectNameNormalizer.normalize("Pflanze"));
        assertEquals("TEPPICH", ObjectNameNormalizer.normalize("Teppich"));
    }

    /** Der reale Fall aus dem Nutzer-Lauf: LLM nennt das Regal "Bücherregal". */
    @Test
    void normalize_llmVarianten() {
        assertEquals("REGAL", ObjectNameNormalizer.normalize("Bücherregal"));
        assertEquals("REGAL", ObjectNameNormalizer.normalize("Buecherregal"));
        assertEquals("REGAL", ObjectNameNormalizer.normalize("Bücherregal (klein)"));
        assertEquals("STUHL", ObjectNameNormalizer.normalize("Sessel"));
        assertEquals("TEPPICH_KLEIN", ObjectNameNormalizer.normalize("Teppich (klein)"));
    }

    @Test
    void normalize_synonyms() {
        assertEquals("COMPUTER", ObjectNameNormalizer.normalize("Laptop"));
        assertEquals("COMPUTER", ObjectNameNormalizer.normalize("Monitor"));
        assertEquals("SOFA", ObjectNameNormalizer.normalize("Couch"));
        assertEquals("TIERE", ObjectNameNormalizer.normalize("Katze"));
        assertEquals("STRAUCH", ObjectNameNormalizer.normalize("Hecke"));
        assertEquals("BAUM", ObjectNameNormalizer.normalize("Baum"));
    }

    @Test
    void normalize_unknownStaysUnknown() {
        // Ein wirklich unbekanntes Objekt bleibt UNBEKANNT (und blockiert nicht).
        assertEquals("UNBEKANNT", ObjectNameNormalizer.normalize("Fahne"));
        assertEquals("UNBEKANNT", ObjectNameNormalizer.normalize("XYZ123"));
    }

    @Test
    void normalize_nullAndBlankReturnNone() {
        assertEquals("NONE", ObjectNameNormalizer.normalize(null));
        assertEquals("NONE", ObjectNameNormalizer.normalize(""));
        assertEquals("NONE", ObjectNameNormalizer.normalize("   "));
    }

    /** End-to-End: eine aus der Extraktion stammende board.json mit
     *  LLM-Namen wird beim Parsen auf kanonische Objekte gemappt. */
    @Test
    void normalize_feedsBoardParsing() throws Exception {
        String json = """
            {
              "rows": 2, "cols": 2,
              "rooms": {"0,0": "Bibliothek", "0,1": "Bibliothek", "1,0": "Bibliothek", "1,1": "Bibliothek"},
              "objects": {"0,0": "Bücherregal", "0,1": "Sessel", "1,0": "Teppich", "1,1": null},
              "canBeOccupied": {}
            }""";
        java.nio.file.Path file = java.nio.file.Files.createTempFile("board", ".json");
        try {
            java.nio.file.Files.writeString(file, json);
            Board board = new com.murdoku.solver.validation.ValidationService().parseBoardFile(file);
            assertEquals("REGAL", board.getObjectAt(0, 0));
            assertEquals("STUHL", board.getObjectAt(0, 1));
            assertEquals("TEPPICH", board.getObjectAt(1, 0));
            assertNull(board.getObjectAt(1, 1));
            assertTrue(board.getObjectNames().contains("REGAL"));
        } finally {
            java.nio.file.Files.deleteIfExists(file);
        }
    }
}