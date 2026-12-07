package com.murdoku.solver.solver;

import com.murdoku.solver.model.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Ende-zu-Ende-Test mit dem Beispiel-Raetsel aus cases/example/board.png + clues.png.
 *
 * Das Board-Layout wurde per Pixel-Analyse von cases/example/board.png ermittelt:
 * Rasterlinien bei y=[60,180,304,430,555,680,800], x=[156,275,400,525,650,775,894].
 * Objekte wurden ueber ihre Grundfarbe klassifiziert:
 *   Regal   = dunkles Violett (0,1),(0,4),(0,5),(1,0),(2,3),(2,4)
 *   Pflanze = Gruen (0,2),(5,3)
 *   Stuhl   = Weiss/Weisses Sitzmoebel (2,1),(3,0),(4,0),(5,2)
 *   Teppich = Rosa (1,1)-(1,5),(3,2),(4,1),(4,2),(4,4)
 *   Sofa    = Violett (4,5),(5,0),(5,4),(5,5)  (Raum Erfrischungen)
 *
 * Raeume (Farbzonen): Bibliothek = Zeile 0 (blauer Boden),
 *   Gespraechskreis = Zeilen 2-5 Spalten 0-3 (gruen kariert),
 *   Erfrischungen = Zeilen 2-5 Spalten 4-5 (lavendel/violett).
 *
 * Hinweise (aus cases/example/clues.png, "Der Buchclub 6x6"):
 *   Ada:      neben einer Pflanze          -> BESIDE_OBJECT Pflanze
 *   Brigitte: suedlich von Cameron          -> ROW_RELATION +1
 *   Cameron:  auf einem Teppich             -> ON_OBJECT Teppich
 *   Darlene:  die einzige Person auf Stuhl -> ON_OBJECT Stuhl
 *   Edison:   Bibliothek, NICHT neben Regal-> IN_ROOM + NOT(BESIDE Regal)
 *   Vinita:   Opfer (allein mit Moerder)  -> Opfer-Markierung, keine Position
 *
 * Wichtige Semantik (durch dieses Beispiel erzwungen): Personen duerfen AUF Objekt-
 * Feldern stehen. Edisons einzige Moeglichkeit, "Bibliothek aber nicht neben Regal"
 * zu erfuellen, ist das Feld (0,1) - direkt auf dem Regal-Feld selbst.
 */
class ExampleCaseSolverTest {

    private Board createExampleBoard() {
        Board board = new Board(6);
        // Raeume: Zeile 0 = Bibliothek, Mitte = Gespraechskreis, rechts-unten = Erfrischungen
        for (int c = 0; c < 6; c++) board.setRoomId(0, c, "Bibliothek");
        for (int r = 0; r < 6; r++) for (int c = 0; c < 6; c++)
            if (board.getRoomId(r, c) == null) board.setRoomId(r, c, "Gespraechskreis");
        for (int r = 2; r <= 5; r++) { board.setRoomId(r, 4, "Erfrischungen"); board.setRoomId(r, 5, "Erfrischungen"); }

        // Objekte aus der Bildanalyse
        board.setObjectAt(0, 1, "Regal");
        board.setObjectAt(0, 2, "Pflanze");
        board.setObjectAt(0, 4, "Regal");
        board.setObjectAt(0, 5, "Regal");
        board.setObjectAt(1, 0, "Regal");
        // Teppich (rosa Bodenflaeche): Zeile 1 Spalten 1-5 + vereinzelte Felder
        for (int c = 1; c < 6; c++) board.setObjectAt(1, c, "Teppich");
        board.setObjectAt(2, 1, "Stuhl");
        board.setObjectAt(2, 3, "Regal");
        board.setObjectAt(2, 4, "Regal");
        board.setObjectAt(3, 0, "Stuhl");
        board.setObjectAt(3, 2, "Teppich");
        board.setObjectAt(4, 0, "Stuhl");
        board.setObjectAt(4, 1, "Teppich");
        board.setObjectAt(4, 2, "Teppich");
        board.setObjectAt(4, 4, "Teppich");
        // Sofa (violett) im Bereich Erfrischungen
        board.setObjectAt(4, 5, "Sofa");
        board.setObjectAt(5, 0, "Sofa");
        board.setObjectAt(5, 4, "Sofa");
        board.setObjectAt(5, 5, "Sofa");
        board.setObjectAt(5, 2, "Stuhl");
        board.setObjectAt(5, 3, "Pflanze");
        return board;
    }

    private List<Person> createExamplePersons() {
        Person ada = new Person("Ada", false);
        Person brigitte = new Person("Brigitte", false);
        Person cameron = new Person("Cameron", false);
        Person darlene = new Person("Darlene", false);
        Person edison = new Person("Edison", false);
        Person vinita = new Person("Vinita", true); // Opfer

        // Ada: neben einer Pflanze
        ada.addClue(Clue.besideObject("Ada", "Pflanze"));
        // Brigitte: suedlich von Cameron (1 Zeile darunter, gleiche Spalte)
        brigitte.addClue(Clue.rowRelation("Brigitte", "Cameron", 1, 1));
        // Cameron: auf einem Teppich
        cameron.addClue(Clue.onObject("Cameron", "Teppich"));
        // Darlene: auf einem Stuhl
        darlene.addClue(Clue.onObject("Darlene", "Stuhl"));
        // Edison: Bibliothek UND nicht neben einem Regal
        edison.addClue(Clue.inRoom("Edison", "Bibliothek"));
        edison.addClue(Clue.notClue("Edison", List.of(Clue.besideObject("Edison", "Regal"))));
        // Vinita: Opfer, keine Positionsvorgabe

        return List.of(ada, brigitte, cameron, darlene, edison, vinita);
    }

    @Test
    void solveExampleCase_findsAtLeastOneSolution() {
        Board board = createExampleBoard();
        List<Person> persons = createExamplePersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);

        List<Solution> solutions = solver.solve();
        assertFalse(solutions.isEmpty(),
                "Der Beispiel-Fall (cases/example) sollte mindestens eine Loesung haben");
    }

    @Test
    void solveExampleCase_allSolutionsSatisfyClues() {
        Board board = createExampleBoard();
        List<Person> persons = createExamplePersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);

        List<Solution> solutions = solver.solve();
        assertFalse(solutions.isEmpty());

        for (Solution sol : solutions) {
            // Ada muss neben einer Pflanze sein
            assertTrue(satisfiesBesideObject(board, sol, "Ada", "Pflanze"));
            // Cameron auf Teppich, Darlene auf Stuhl
            assertTrue(satisfiesOnObject(board, sol, "Cameron", "Teppich"));
            assertTrue(satisfiesOnObject(board, sol, "Darlene", "Stuhl"));
            // Brigitte suedlich von Cameron
            assertTrue(satisfiesRowRelationBelow(sol, "Brigitte", "Cameron", 1));
            // Edison in Bibliothek, nicht neben Regal
            assertTrue(satisfiesInRoom(board, sol, "Edison", "Bibliothek"));
            assertFalse(satisfiesBesideObject(board, sol, "Edison", "Regal"),
                    "Edison darf nicht neben einem Regal stehen");
        }
    }

    @Test
    void solveExampleCase_edisonMustStandOnRegalField() {
        // Edisons Clues: "Bibliothek" UND "nicht neben einem Regal".
        // Die einzigen Bibliotheks-Felder (Zeile 0) sind (0,0),(0,1),(0,2),(0,3),(0,4),(0,5).
        // (0,0),(0,3) grenzen an Regale; (0,2),(0,4),(0,5) sind selbst Regal/Pflanze-Felder
        // mit Regal-Nachbarschaft. Nur (0,1) erfuellt beide Constraints -> der Solver
        // muss Edison zwingend dort platzieren. Das ist eine aus dem Beispielbild
        // abgeleitete, mathematisch belegbare Solver-Eigenschaft.
        Board board = createExampleBoard();
        List<Person> persons = createExamplePersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);

        List<Solution> solutions = solver.solve();
        assertFalse(solutions.isEmpty());

        for (Solution sol : solutions) {
            Optional<int[]> pos = findPos(sol, "Edison");
            assertTrue(pos.isPresent());
            assertEquals(0, pos.get()[0], "Edison muss in Zeile 0 (Bibliothek) stehen");
            assertEquals(1, pos.get()[1], "Edisons einzige gueltige Position ist (0,1)");
        }
    }

    // --- Test-Helfer: pruefen direkt die Assignment-Matrix ---

    private Optional<int[]> findPos(Solution sol, String person) {
        int size = sol.getBoard().getSize();
        for (int r = 0; r < size; r++)
            for (int c = 0; c < size; c++)
                if (person.equals(sol.get(r, c))) return Optional.of(new int[]{r, c});
        return Optional.empty();
    }

    private boolean satisfiesOnObject(Board board, Solution sol, String person, String obj) {
        Optional<int[]> pos = findPos(sol, person);
        assertTrue(pos.isPresent(), person + " sollte platziert sein");
        return obj.equals(board.getObjectAt(pos.get()[0], pos.get()[1]));
    }

    private boolean satisfiesInRoom(Board board, Solution sol, String person, String room) {
        Optional<int[]> pos = findPos(sol, person);
        assertTrue(pos.isPresent());
        return room.equals(board.getRoomId(pos.get()[0], pos.get()[1]));
    }

    private boolean satisfiesBesideObject(Board board, Solution sol, String person, String obj) {
        Optional<int[]> pos = findPos(sol, person);
        assertTrue(pos.isPresent());
        int r = pos.get()[0], c = pos.get()[1];
        int[] dr = {-1, 1, 0, 0}, dc = {0, 0, -1, 1};
        for (int d = 0; d < 4; d++) {
            if (r + dr[d] < 0 || r + dr[d] >= 6 || c + dc[d] < 0 || c + dc[d] >= 6) continue;
            if (obj.equals(board.getObjectAt(r + dr[d], c + dc[d]))) return true;
        }
        return false;
    }

    private boolean satisfiesRowRelationBelow(Solution sol, String person, String reference, int offset) {
        Optional<int[]> pos = findPos(sol, person);
        Optional<int[]> ref = findPos(sol, reference);
        assertTrue(pos.isPresent() && ref.isPresent());
        return pos.get()[0] == ref.get()[0] + offset;
    }
}