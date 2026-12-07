package com.murdoku.solver.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Nutzer-Regel (allgemeine Spielregel): Auf Regal, Tisch, Computer, Pflanze,
 * Strauch, Baum, Tiere, Feuer und Stein kann NIE eine Person stehen.
 * Board.isBelegbar() muss diese Regel erzwingen – unabhaengig davon, was
 * setBelegbar() / board.json vorgibt.
 */
class BoardOccupancyTest {

    private Board createBoardWithBlockingObjects() {
        Board board = new Board(3);
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++)
            board.setRoomId(r, c, "Testraum");
        board.setObjectAt(0, 0, "Regal");
        board.setObjectAt(0, 1, "Tisch");
        board.setObjectAt(0, 2, "Computer");
        board.setObjectAt(1, 0, "Pflanze");
        board.setObjectAt(1, 1, "Strauch");
        board.setObjectAt(1, 2, "Baum");
        board.setObjectAt(2, 0, "Tiere");
        board.setObjectAt(2, 1, "Feuer");
        board.setObjectAt(2, 2, "Stein");
        return board;
    }

    @Test
    void isBelegbar_isFalseForAllBlockingObjects() {
        Board board = createBoardWithBlockingObjects();
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 3; c++)
                assertFalse(board.isBelegbar(r, c),
                        "Feld (" + r + "," + c + ") mit blockierendem Objekt muss unbelegbar sein");
    }

    @Test
    void isBelegbar_isFalseForBlockingObjects_evenIfExplicitlyMarkedOccupiable() {
        // Auch wenn board.json canBeOccupied:true meldet: die Objekt-Regel gewinnt.
        Board board = createBoardWithBlockingObjects();
        board.setBelegbar(0, 0, true);
        assertFalse(board.isBelegbar(0, 0), "Regal-Feld darf nicht durch setBelegbar(true) belegbar werden");
    }

    @Test
    void isBelegbar_remainsTrueForOccupiableObjects() {
        Board board = new Board(3);
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++)
            board.setRoomId(r, c, "Testraum");
        board.setObjectAt(0, 0, "Teppich");
        board.setObjectAt(0, 1, "Stuhl");
        assertTrue(board.isBelegbar(0, 0), "Teppich-Feld muss belegbar sein");
        assertTrue(board.isBelegbar(0, 1), "Stuhl-Feld muss belegbar sein");
        assertTrue(board.isBelegbar(2, 2), "Leeres Feld muss belegbar sein");
    }

    @Test
    void isBelegbar_respectsExplicitlyBlockedEmptyFields() {
        Board board = new Board(3);
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++)
            board.setRoomId(r, c, "Testraum");
        board.setBelegbar(1, 1, false);
        assertFalse(board.isBelegbar(1, 1), "explizit gesperrtes leeres Feld muss unbelegbar bleiben");
    }

    @Test
    void isBelegbar_outOfBounds_isFalse() {
        Board board = new Board(3);
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++)
            board.setRoomId(r, c, "Testraum");
        assertFalse(board.isBelegbar(-1, 0));
        assertFalse(board.isBelegbar(0, 3));
        assertFalse(board.isBelegbar(3, 0));
    }

    @Test
    void toExampleJson_canBeOccupiedReflectsObjectRule() throws Exception {
        Board board = createBoardWithBlockingObjects();
        board.setObjectAt(0, 0, null); // leeres Feld
        String json = board.toExampleJson();
        com.fasterxml.jackson.databind.JsonNode root =
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(json);
        assertEquals("false", root.path("canBeOccupied").path("0,1").asText(), "Tisch-Feld");
        assertEquals("true", root.path("canBeOccupied").path("0,0").asText(), "leeres Feld");
    }
}