package com.murdoku.solver.solver;

import com.murdoku.solver.model.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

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
 *   Tisch   = Violett (4,5),(5,0),(5,4),(5,5)  (Nutzer-bestatigt)
 *
 * Raeume: vom Nutzer bestaetigt:
 *   Bibliothek = Zeile 0 komplett + (1,0)-(1,5) + (2,3),(2,4)
 *   Erfrischungen = (2,5), (3,4),(3,5), (4,4),(4,5), (5,4),(5,5)
 *   Gespraechskreis = der Rest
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
 * Feldern stehen (Stuhl, Teppich, ...), ABER Regal-Felder sind Sperrfelder:
 * auf ein Regal kann NIE eine Person stehen (board.belegbar = false).
 * Edisons einzige gueltige Position fuer "Bibliothek aber nicht neben Regal" ist
 * daher (1,2): die Regal-Felder (0,1),(0,4),(0,5),(1,0),(2,3),(2,4) sind
 * unbelegbar, alle anderen Bibliotheks-Felder stehen mindestens orthogonal
 * neben einem Regal.
 */
class ExampleCaseSolverTest {

    /** Das vom Nutzer bestaetigte Beispiel-Board (cases/example/board.png). */
    private Board createExampleBoard() {
        Board board = new Board(6);
        // Raeume defaults
        for (int r = 0; r < 6; r++) for (int c = 0; c < 6; c++)
            board.setRoomId(r, c, "Gespraechskreis");
        // Bibliothek: Zeile 0 komplett, Zeile 1 komplett, (2,3),(2,4)
        for (int c = 0; c < 6; c++) { board.setRoomId(0, c, "Bibliothek"); board.setRoomId(1, c, "Bibliothek"); }
        board.setRoomId(2, 3, "Bibliothek");
        board.setRoomId(2, 4, "Bibliothek");
        // Erfrischungen
        board.setRoomId(2, 5, "Erfrischungen");
        for (int c = 4; c <= 5; c++) { board.setRoomId(3, c, "Erfrischungen"); board.setRoomId(4, c, "Erfrischungen"); board.setRoomId(5, c, "Erfrischungen"); }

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
        // Tisch (violett, Nutzer-bestätigt)
        board.setObjectAt(4, 5, "Tisch");
        board.setObjectAt(5, 0, "Tisch");
        board.setObjectAt(5, 4, "Tisch");
        board.setObjectAt(5, 5, "Tisch");
        board.setObjectAt(5, 2, "Stuhl");
        board.setObjectAt(5, 3, "Pflanze");
        // Nutzer-Regel: Regal-Felder sind Sperrfelder – Board.isBelegbar() erzwingt
        // das bereits (keine manuelle setBelegbar noetig). Deshalb ist (1,2) Edisons
        // einzige gueltige Bibliotheks-Position: alle anderen Bibliotheks-Felder
        // stehen orthogonal neben einem Regal bzw. sind selbst Regal-Felder.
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
    void solveExampleCase_teppichFieldsAreOccupiable() {
        // Nutzer-Regel: Teppich-Felder duerfen besetzt werden.
        // Belegbarkeit haengt NUR von board.belegbar (default: true), nicht vom Objekt.
        // Camerons ON_OBJECT-Teppich-Clue ist der praktische Beweis:
        // Er muss in jeder Loesung auf einem Teppich-Feld stehen.
        Board board = createExampleBoard();
        for (int r = 0; r < 6; r++)
            for (int c = 0; c < 6; c++)
                if ("Teppich".equals(board.getObjectAt(r, c)))
                    assertTrue(board.isBelegbar(r, c), "Teppich-Feld (" + r + "," + c + ") muss belegbar sein");

        List<Person> persons = createExamplePersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);
        List<Solution> solutions = solver.solve();
        assertFalse(solutions.isEmpty());
        for (Solution sol : solutions) {
            Optional<int[]> cam = findPos(sol, "Cameron");
            assertTrue(cam.isPresent());
            assertEquals("Teppich", board.getObjectAt(cam.get()[0], cam.get()[1]),
                    "Cameron muss auf einem Teppich-Feld stehen");
        }
    }

    @Test
    void solveExampleCase_edisonPositionIsConstrained() {
        // Edisons Clues: "Bibliothek" UND "nicht neben einem Regal".
        // Einzige gueltige Position: (1,2). Regal-Felder sind Sperrfelder
        // (allgemeine Nutzer-Regel, vom Board erzwungen), und jedes andere
        // Bibliotheks-Feld steht orthogonal neben einem Regal. Der Solver darf
        // Edison NIE ausserhalb dieser Menge platzieren.
        Board board = createExampleBoard();
        List<Person> persons = createExamplePersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);

        List<Solution> solutions = solver.solve();
        assertFalse(solutions.isEmpty());

        Set<String> allowed = Set.of("1,2");
        for (Solution sol : solutions) {
            Optional<int[]> pos = findPos(sol, "Edison");
            assertTrue(pos.isPresent());
            assertTrue(allowed.contains(pos.get()[0] + "," + pos.get()[1]),
                    "Edison muss in " + allowed + " stehen, war aber (" + pos.get()[0] + "," + pos.get()[1] + ")");
        }
    }

    @Test
    void solveExampleCase_regalAndBlockedFieldsAreUnbelegbar() {
        // Nutzer-Regel (allgemein): Auf Regal/Tisch/Pflanze kann niemand stehen.
        // Board.isBelegbar() muss das erzwingen – auch wenn belegbar default true ist.
        Board board = createExampleBoard();
        for (String blocking : new String[]{"Regal", "Tisch", "Pflanze"}) {
            for (int[] pos : board.getCellsWithObject(blocking))
                assertFalse(board.isBelegbar(pos[0], pos[1]),
                        blocking + "-Feld (" + pos[0] + "," + pos[1] + ") muss unbelegbar sein");
        }
        // Teppich bleibt belegbar (Nutzer-Regel, separater Test oben).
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