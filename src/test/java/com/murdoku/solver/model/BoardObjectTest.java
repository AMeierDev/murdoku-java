package com.murdoku.solver.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BoardObjectTest {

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
}