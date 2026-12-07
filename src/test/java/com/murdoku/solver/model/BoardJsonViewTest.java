package com.murdoku.solver.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.murdoku.solver.extraction.BoardExtractor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BoardJsonViewTest {

    private Board createSmallBoard() {
        Board board = new Board(3);
        board.setRoomId(0, 0, "Bibliothek");
        board.setRoomId(0, 1, "Bibliothek");
        board.setRoomId(1, 0, "Gespraechskreis");
        board.setObjectAt(0, 1, "Regal");
        board.setObjectAt(1, 0, "Stuhl");
        board.setObjectAt(2, 2, "Pflanze");
        board.setBelegbar(0, 1, false);
        return board;
    }

    @Test
    void toExampleJson_isValidJsonWithExpectedShape() throws Exception {
        Board board = createSmallBoard();
        String json = board.toExampleJson();

        ObjectMapper mapper = new ObjectMapper();
        JsonNode root = mapper.readTree(json);

        assertEquals(3, root.path("rows").asInt());
        assertEquals(3, root.path("cols").asInt());
        assertTrue(root.path("rooms").has("0,0"));
        assertTrue(root.path("objects").has("0,1"));
        assertTrue(root.path("canBeOccupied").has("0,1"));
    }

    @Test
    void toExampleJson_normalizesObjectsToEnumNames() throws Exception {
        Board board = createSmallBoard();
        String json = board.toExampleJson();

        ObjectMapper mapper = new ObjectMapper();
        JsonNode root = mapper.readTree(json);

        assertEquals("REGAL", root.path("objects").path("0,1").asText());
        assertEquals("STUHL", root.path("objects").path("1,0").asText());
        assertEquals("PFLANZE", root.path("objects").path("2,2").asText());
    }

    @Test
    void toExampleJson_canBeReadBackByBoardExtractorParser() throws Exception {
        // Round-Trip: die JSON-Ansicht muss vom BoardExtractor-Parser verstanden werden.
        Board original = createSmallBoard();
        String json = original.toExampleJson();

        // BoardExtractor.parseBoardJson ist oeffentlich; wir nutzen einen frischen Extraktor
        // ohne LLM-Client (Parser ist statisch nicht, aber oeffentlich).
        BoardExtractor extractor = new BoardExtractor(null);
        Board parsed = extractor.parseBoardJson(json);

        assertNotNull(parsed);
        assertEquals(original.getSize(), parsed.getSize());
        assertEquals(original.getRoomId(0, 0), parsed.getRoomId(0, 0));
        // Board speichert die Strings unveraendert (hier der Enum-Name REGAL).
        // Uebersetzung in Anzeigenamen erfolgt erst bei der Verwendung (z.B. im Solver).
        assertEquals("REGAL", parsed.getObjectAt(0, 1));
        assertEquals(original.isBelegbar(0, 1), parsed.isBelegbar(0, 1));
    }
}