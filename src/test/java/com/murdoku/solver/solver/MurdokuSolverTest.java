package com.murdoku.solver.solver;

import com.murdoku.solver.model.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests fuer MurdokuSolver mit einem selbst erfundenen 4x4-Beispiel.
 * 
 * Grid:
 *   Raum "A": (0,0),(0,1),(1,0) - L-shape top-left
 *   Raum "B": (0,2),(0,3),(1,2),(1,3) - 2x2 top-right
 *   Raum "C": (2,0),(2,1),(3,0),(3,1) - 2x2 bottom-left
 *   Raum "D": (2,2),(2,3),(3,2),(3,3) - 2x2 bottom-right
 * 
 * Erwartete Loesung: Alice(1,3), Bob(2,2), Charlie(0,0), David(3,1)
 */
class MurdokuSolverTest {

    private Board createTestBoard() {
        Board board = new Board(4);
        // Raum A: top-left 2x2
        board.setRoomId(0, 0, "A"); board.setRoomId(0, 1, "A");
        board.setRoomId(1, 0, "A"); board.setRoomId(1, 1, "A");
        // Raum B: top-right 2x2
        board.setRoomId(0, 2, "B"); board.setRoomId(0, 3, "B");
        board.setRoomId(1, 2, "B"); board.setRoomId(1, 3, "B");
        // Raum C: bottom-left 2x2
        board.setRoomId(2, 0, "C"); board.setRoomId(2, 1, "C");
        board.setRoomId(3, 0, "C"); board.setRoomId(3, 1, "C");
        // Raum D: bottom-right 2x2
        board.setRoomId(2, 2, "D"); board.setRoomId(2, 3, "D");
        board.setRoomId(3, 2, "D"); board.setRoomId(3, 3, "D");
        return board;
    }

    private List<Person> createTestPersons() {
        Person alice = new Person("Alice", true); // Opfer
        Person bob = new Person("Bob", false);
        Person charlie = new Person("Charlie", false);
        Person david = new Person("David", false);

        alice.addClue(Clue.inRoom("Alice", "B"));

        bob.addClue(Clue.inRoom("Bob", "D"));
        bob.addClue(Clue.rowRelation("Bob", "Alice", 1, 1)); // 1 row below Alice
        bob.addClue(Clue.columnRelation("Bob", "David", 1, 3)); // 1 col right of David

        charlie.addClue(Clue.inRoom("Charlie", "A"));

        david.addClue(Clue.inRoom("David", "C"));
        david.addClue(Clue.columnRelation("David", "Charlie", 1, 3)); // 1 col right of Charlie

        return List.of(alice, bob, charlie, david);
    }

    @Test
    void solve_shouldFindExactlyOneSolution() {
        Board board = createTestBoard();
        List<Person> persons = createTestPersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);

        List<Solution> solutions = solver.solve();
        assertEquals(1, solutions.size(), "Sollte genau eine Loesung finden");
    }

    @Test
    void solve_shouldPlaceAliceAtRow1Col3() {
        Board board = createTestBoard();
        List<Person> persons = createTestPersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);

        List<Solution> solutions = solver.solve();
        Solution sol = solutions.get(0);

        Optional<int[]> alicePos = sol.findPosition("Alice");
        assertTrue(alicePos.isPresent());
        assertEquals(1, alicePos.get()[0], "Alice row");
        assertEquals(3, alicePos.get()[1], "Alice col");
    }

    @Test
    void solve_shouldPlaceBobAtRow2Col2() {
        Board board = createTestBoard();
        List<Person> persons = createTestPersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);

        List<Solution> solutions = solver.solve();
        Solution sol = solutions.get(0);

        Optional<int[]> bobPos = sol.findPosition("Bob");
        assertTrue(bobPos.isPresent());
        assertEquals(2, bobPos.get()[0], "Bob row");
        assertEquals(2, bobPos.get()[1], "Bob col");
    }

    @Test
    void solve_shouldPlaceCharlieAtRow0Col0() {
        Board board = createTestBoard();
        List<Person> persons = createTestPersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);

        List<Solution> solutions = solver.solve();
        Solution sol = solutions.get(0);

        Optional<int[]> charliePos = sol.findPosition("Charlie");
        assertTrue(charliePos.isPresent());
        assertEquals(0, charliePos.get()[0], "Charlie row");
        assertEquals(0, charliePos.get()[1], "Charlie col");
    }

    @Test
    void solve_shouldPlaceDavidAtRow3Col1() {
        Board board = createTestBoard();
        List<Person> persons = createTestPersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);

        List<Solution> solutions = solver.solve();
        Solution sol = solutions.get(0);

        Optional<int[]> davidPos = sol.findPosition("David");
        assertTrue(davidPos.isPresent());
        assertEquals(3, davidPos.get()[0], "David row");
        assertEquals(1, davidPos.get()[1], "David col");
    }

    @Test
    void solve_shouldIdentifyMurderer() {
        Board board = createTestBoard();
        List<Person> persons = createTestPersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);

        List<Solution> solutions = solver.solve();
        Solution sol = solutions.get(0);

        List<String> checks = solver.checkAloneInRoom(sol);
        // Das Test-Puzzle hat keine Person im Opfer-Raum → kein eindeutiger Moerder.
        assertTrue(checks.stream().anyMatch(s -> s.contains("Kein eindeutiger Moerder!")),
                "Sollte melden, dass kein eindeutiger Moerder existiert");
    }

    @Test
    void solve_noSolution_whenContradictoryConstraints() {
        Board board = createTestBoard();
        Person alice = new Person("Alice", true);
        Person bob = new Person("Bob", false);
        Person charlie = new Person("Charlie", false);
        Person david = new Person("David", false);

        // Contradictory: Alice and Bob both must be in Raum A, but only 1 can be there
        alice.addClue(Clue.inRoom("Alice", "A"));
        bob.addClue(Clue.inRoom("Bob", "A"));
        charlie.addClue(Clue.inRoom("Charlie", "B"));
        david.addClue(Clue.inRoom("David", "C"));

        List<Person> persons = List.of(alice, bob, charlie, david);
        MurdokuSolver solver = new MurdokuSolver(board, persons);

        List<Solution> solutions = solver.solve();
        assertEquals(0, solutions.size(), "Keine Loesung bei widerspruechlichen Constraints");
    }

    @Test
    void board_validate_shouldReturnTrueForValidBoard() {
        Board board = createTestBoard();
        assertTrue(board.validate());
    }

    @Test
    void board_getCellsInRoom_shouldReturnCorrectCells() {
        Board board = createTestBoard();
        List<int[]> cells = board.getCellsInRoom("A");
        assertEquals(4, cells.size()); // 2x2 Raum A: (0,0),(0,1),(1,0),(1,1)
        assertTrue(cells.stream().anyMatch(c -> c[0] == 0 && c[1] == 0));
    }

    @Test
    void clue_toString_shouldNotThrow() {
        Clue clue = Clue.inRoom("Alice", "B");
        assertDoesNotThrow(() -> clue.toString());
    }

    @Test
    void person_addClue_shouldRejectMismatchedPerson() {
        Person alice = new Person("Alice", true);
        Clue bobClue = Clue.inRoom("Bob", "A");
        assertThrows(IllegalArgumentException.class, () -> alice.addClue(bobClue));
    }

    @Test
    void solution_findMurderer_shouldReturnNoUniqueMurderer() {
        Board board = createTestBoard();
        List<Person> persons = createTestPersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);

        List<Solution> solutions = solver.solve();
        Solution sol = solutions.get(0);

        String murderer = sol.findMurderer(persons);
        assertEquals("Kein eindeutiger Moerder!", murderer,
                "Keine Person teilt den Opfer-Raum → kein eindeutiger Moerder");
    }

    /** Testet findMurderer direkt: Alice im Opfer-Raum, Bob teilt diesen Raum. */
    @Test
    void solution_findMurderer_withSharedRoom_shouldReturnBob() {
        Board board = createTestBoard(); // 4x4, vier 2x2 Raeume
        Person alice = new Person("Alice", true);
        Person bob = new Person("Bob", false);
        Person charlie = new Person("Charlie", false);
        Person david = new Person("David", false);

        List<Person> persons = List.of(alice, bob, charlie, david);

        // Manuell eine Loesung konstruieren: Alice(0,2) und Bob(1,3) teilen Raum B
        Solution sol = new Solution(board, 1);
        sol.set(0, 2, "Alice");
        sol.set(1, 3, "Bob");
        sol.set(2, 0, "Charlie");
        sol.set(3, 1, "David");

        String murderer = sol.findMurderer(persons);
        assertEquals("Bob", murderer,
                "Bob teilt den Opfer-Raum B mit Alice → Bob ist der Moerder");
    }

    @Test
    void debug_solve() {
        Board board = createTestBoard();
        List<Person> persons = createTestPersons();
        MurdokuSolver solver = new MurdokuSolver(board, persons);
        List<Solution> solutions = solver.solve();
        System.out.println("Solutions: " + solutions.size());
        for (Solution sol : solutions) {
            System.out.println(sol);
        }
    }
}
