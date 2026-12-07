package com.murdoku.solver.validation;

import com.murdoku.solver.model.Board;
import com.murdoku.solver.model.BoardObject;
import com.murdoku.solver.model.Clue;
import com.murdoku.solver.model.Person;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regressionstest fuer den Serialisierungs-Bug: ExtractCommand schrieb
 * board.json via valueToTree(Board) -> Jackson nutzte die Getter und
 * erzeugte eine INGLESE board.json (size/objectNames/roomIds) statt des
 * kanonischen Formats (rows/rooms/objects/canBeOccupied). Diese Tests
 * zwingen den Round-Trip: save* -> parse* muss identisch sein.
 */
class JsonRoundTripTest {

    private Board createTestBoard() {
        Board board = new Board(6);
        for (int r = 0; r < 6; r++)
            for (int c = 0; c < 6; c++)
                board.setRoomId(r, c, r < 2 ? "Bibliothek" : "Gespraechskreis");
        board.setObjectAt(0, 1, "Regal");
        board.setObjectAt(1, 2, "Teppich");
        board.setObjectAt(3, 0, "Stuhl");
        board.setObjectAt(5, 5, "Tisch");
        return board;
    }

    private List<Person> createTestPersons() {
        Person ada = new Person("Ada", false);
        ada.addClue(Clue.besideObject("Ada", "Pflanze"));
        Person edison = new Person("Edison", false);
        edison.addClue(Clue.inRoom("Edison", "Bibliothek"));
        Person vinita = new Person("Vinita", true);
        return List.of(ada, edison, vinita);
    }

    @Test
    void boardRoundTrip_writeThenParse_preservesContent(@TempDir Path dir) throws Exception {
        ValidationService service = new ValidationService();
        Board original = createTestBoard();

        service.saveBoard(original, dir);
        Board parsed = service.parseBoardFile(dir.resolve("board.json"));

        assertEquals(original.getSize(), parsed.getSize());
        for (int r = 0; r < 6; r++)
            for (int c = 0; c < 6; c++) {
                assertEquals(original.getRoomId(r, c), parsed.getRoomId(r, c),
                        "Raum (" + r + "," + c + ")");
                // board.json speichert kanonische Enum-Namen (REGAL); das Board
                // selbst kann Anzeigenamen (Regal) oder Enum-Namen enthalten -
                // verglichen wird ueber den normalisierten Enum-Namen.
                assertEquals(BoardObject.fromString(original.getObjectAt(r, c)).name(),
                        BoardObject.fromString(parsed.getObjectAt(r, c)).name(),
                        "Objekt (" + r + "," + c + ")");
                assertEquals(original.isBelegbar(r, c), parsed.isBelegbar(r, c),
                        "Belegbarkeit (" + r + "," + c + ")");
            }
    }

    @Test
    void cluesRoundTrip_writeThenParse_preservesPersonsAndClues(@TempDir Path dir) throws Exception {
        ValidationService service = new ValidationService();
        List<Person> original = createTestPersons();

        service.saveClues(original, dir);
        List<Person> parsed = service.parseCluesFile(dir.resolve("clues.json"));

        assertEquals(original.size(), parsed.size());
        for (int i = 0; i < original.size(); i++) {
            Person o = original.get(i), p = parsed.get(i);
            assertEquals(o.getName(), p.getName());
            assertEquals(o.isVictim(), p.isVictim());
            assertEquals(o.getClues().size(), p.getClues().size(),
                    "Clues von " + o.getName());
            assertEquals(o.getClues(), p.getClues(), "Clues von " + o.getName());
        }
    }

    @Test
    void boardJson_hasCanonicalFormat(@TempDir Path dir) throws Exception {
        ValidationService service = new ValidationService();
        service.saveBoard(createTestBoard(), dir);
        String json = java.nio.file.Files.readString(dir.resolve("board.json"));

        // Kanonische Keys muessen enthalten sein (nicht size/objectNames/roomIds!)
        assertTrue(json.contains("\"rows\""), "board.json muss 'rows' enthalten");
        assertTrue(json.contains("\"rooms\""), "board.json muss 'rooms' enthalten");
        assertTrue(json.contains("\"objects\""), "board.json muss 'objects' enthalten");
        assertTrue(json.contains("\"canBeOccupied\""), "board.json muss 'canBeOccupied' enthalten");
        assertFalse(json.contains("\"objectNames\""), "board.json darf nicht das Jackson-Getter-Format sein");
    }
}