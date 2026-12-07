package com.murdoku.solver.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BoardObjectTest {

    /** LLM-Varianten mit Schluesselwort-Treffer: fromString mappt via
     *  Fuzzy-Fallback, mehrdeutige Namen bleiben UNBEKANNT. */
    @Test
    void fromString_fuzzyFallbackForLlmVariants() {
        assertEquals(BoardObject.REGAL, BoardObject.fromString("Bücherregal"));
        assertEquals(BoardObject.REGAL, BoardObject.fromString("Buecherregal (klein)"));
        assertEquals(BoardObject.STUHL, BoardObject.fromString("Sessel"));
        assertEquals(BoardObject.UNBEKANNT, BoardObject.fromString("Fahne"));
    }

    @Test
    void fromString_matchesEnumNames() {
        assertEquals(BoardObject.REGAL, BoardObject.fromString("REGAL"));
        assertEquals(BoardObject.REGAL, BoardObject.fromString("Regal"));
        assertEquals(BoardObject.REGAL, BoardObject.fromString("regal"));
    }

    @Test
    void fromString_matchesGermanDisplayNames() {
        assertEquals(BoardObject.PFLANZE, BoardObject.fromString("Pflanze"));
        assertEquals(BoardObject.TEPPICH, BoardObject.fromString("Teppich"));
    }

    @Test
    void fromString_handlesUmlautsAndBlanks() {
        assertEquals(BoardObject.BLUMENTOPF, BoardObject.fromString("Blumentopf"));
        assertEquals(BoardObject.NONE, BoardObject.fromString(""));
        assertEquals(BoardObject.NONE, BoardObject.fromString(null));
    }

    @Test
    void fromString_unknownReturnsUnbekannt() {
        assertEquals(BoardObject.UNBEKANNT, BoardObject.fromString("Fahne"));
        assertEquals(BoardObject.UNBEKANNT, BoardObject.fromString("XYZ123"));
    }

    /** Nutzer-Regel: Diese Objekt-Typen sind Sperrfelder – niemand darf darauf stehen. */
    @Test
    void blockingObjects_areNotOccupiable() {
        String[] blocking = {"Regal", "Tisch", "Computer", "Pflanze", "Strauch",
                "Baum", "Tiere", "Feuer", "Stein"};
        for (String name : blocking) {
            assertFalse(BoardObject.fromString(name).isOccupiable(),
                    "Objekt " + name + " muss als nicht-belegbar markiert sein");
            assertTrue(BoardObject.blocksStanding(name),
                    "blocksStanding muss fuer " + name + " true liefern");
        }
    }

    /** Nutzer-Regel: Teppich und Stuhl sind belegbar (Nutzer hat beide bestaetigt). */
    @Test
    void occupiableObjects_areOccupiable() {
        String[] occupiable = {"Teppich", "Teppich (klein)", "Stuhl", "Kein Objekt"};
        for (String name : occupiable) {
            assertTrue(BoardObject.fromString(name).isOccupiable(),
                    "Objekt " + name + " muss als belegbar markiert sein");
            assertFalse(BoardObject.blocksStanding(name));
        }
    }

    /** Unbekannte Objekt-Typen blockieren nicht (Restriktion fuer neue Typen). */
    @Test
    void unknownObjects_doNotBlock() {
        assertTrue(BoardObject.fromString("Fahne").isOccupiable());
        assertFalse(BoardObject.blocksStanding("XYZ123"));
    }
}