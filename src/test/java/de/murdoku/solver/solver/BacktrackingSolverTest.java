package de.murdoku.solver.solver;

import de.murdoku.solver.model.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testet den Backtracking-Solver mit einem selbst erfundenen 4×4-Rätsel.
 *
 * Rätsel:
 *   Room A (rows 0-1, cols 0-1): P1 + Victim(P4) → Mörder = P1
 *   Room B (row 2, col 3): P2
 *   Room C (row 3, cols 2-3): P3
 *
 * Einzigartige Lösung:
 *   P1=(0,0), P4=(1,1), P2=(2,3), P3=(3,2)
 */
class BacktrackingSolverTest {

    @Test
    void testUniqueSolutionMurderer() {
        // --- Board erstellen (4×4) ---
        Board board = new Board();
        board.setRows(4);
        board.setCols(4);

        Map<String, String> rooms = new LinkedHashMap<>();
        // Room A: rows 0-1, cols 0-1
        for (int r = 0; r < 2; r++) for (int c = 0; c < 2; c++) rooms.put(r + "," + c, "A");
        // Room B: row 2, col 3
        rooms.put("2,3", "B");
        // Room C: row 3, cols 2-3
        for (int c = 2; c < 4; c++) rooms.put("3," + c, "C");

        board.setRooms(rooms);

        Map<String, String> objects = new LinkedHashMap<>();
        objects.put("0,0", "Stuhl");   // P1 sits here
        objects.put("2,3", "Ölfleck");  // P2 stands here
        objects.put("3,2", "Auto");     // P3 is in car

        board.setObjects(objects);

        Map<String, Boolean> canBeOccupied = new LinkedHashMap<>();
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                canBeOccupied.put(r + "," + c, true);
            }
        }
        board.setCanBeOccupied(canBeOccupied);

        // --- Clues erstellen ---
        List<Clue> clues = new ArrayList<>();

        // P1: ON_OBJECT(Stuhl)
        Clue p1Clue = new Clue();
        p1Clue.setType(ClueType.ON_OBJECT);
        p1Clue.setPersonName("P1");
        p1Clue.setObject("Stuhl");
        p1Clue.setOriginalText("Er saß auf einem Stuhl.");
        clues.add(p1Clue);

        // P4 (Opfer): ALONE_IN_ROOM(A) + IN_ROOM(A)
        Clue p4Alone = new Clue();
        p4Alone.setType(ClueType.ALONE_IN_ROOM);
        p4Alone.setPersonName("P4");
        p4Alone.setRoom("A");
        p4Alone.setOriginalText("Sie war das Opfer und allein in Raum A.");
        clues.add(p4Alone);

        Clue p4InRoom = new Clue();
        p4InRoom.setType(ClueType.IN_ROOM);
        p4InRoom.setPersonName("P4");
        p4InRoom.setRoom("A");
        p4InRoom.setOriginalText("Sie ist in Raum A.");
        clues.add(p4InRoom);

        // P2: ON_OBJECT(Ölfleck)
        Clue p2Clue = new Clue();
        p2Clue.setType(ClueType.ON_OBJECT);
        p2Clue.setPersonName("P2");
        p2Clue.setObject("Ölfleck");
        p2Clue.setOriginalText("Er war auf einem Ölfleck.");
        clues.add(p2Clue);

        // P3: ON_OBJECT(Auto)
        Clue p3Clue = new Clue();
        p3Clue.setType(ClueType.ON_OBJECT);
        p3Clue.setPersonName("P3");
        p3Clue.setObject("Auto");
        p3Clue.setOriginalText("Er war in einem Auto.");
        clues.add(p3Clue);

        // --- Solver ausführen ---
        BacktrackingSolver solver = new BacktrackingSolver(board, clues);
        Map<String, Set<ConstraintPropagation.Position>> domains = new LinkedHashMap<>();
        for (String person : List.of("P1", "P2", "P3", "P4")) {
            domains.put(person, getAllPositions(board));
        }

        List<Solution> solutions = solver.solve(domains);

        // --- Assertions ---
        assertNotNull(solutions, "Solver sollte mindestens eine Lösung finden.");
        assertFalse(solutions.isEmpty(), "Lösungsmenge darf nicht leer sein.");

        for (Solution sol : solutions) {
            assertEquals("P1", sol.getMurderer(),
                    "Mörder muss P1 sein (allein mit Opfer P4 in Raum A).");

            Solution.Position p1Pos = sol.getPositions().get("P1");
            assertNotNull(p1Pos);
            assertEquals(0, p1Pos.getRow());
            assertEquals(0, p1Pos.getCol());

            Solution.Position p4Pos = sol.getPositions().get("P4");
            assertNotNull(p4Pos);
            assertTrue(board.getRoom(p4Pos.getRow(), p4Pos.getCol()).equals("A"));

            Solution.Position p2Pos = sol.getPositions().get("P2");
            assertNotNull(p2Pos);
            assertEquals(2, p2Pos.getRow());
            assertEquals(3, p2Pos.getCol());

            Solution.Position p3Pos = sol.getPositions().get("P3");
            assertNotNull(p3Pos);
            assertEquals(3, p3Pos.getRow());
            assertEquals(2, p3Pos.getCol());

            // Keine zwei Personen in derselben Zeile oder Spalte
            Set<Integer> rows = new HashSet<>();
            Set<Integer> cols = new HashSet<>();
            for (Solution.Position p : sol.getPositions().values()) {
                assertTrue(rows.add(p.getRow()), "Keine zwei Personen in derselben Zeile.");
                assertTrue(cols.add(p.getCol()), "Keine zwei Personen in derselben Spalte.");
            }

            int countInA = 0;
            for (Solution.Position p : sol.getPositions().values()) {
                if (board.getRoom(p.getRow(), p.getCol()).equals("A")) countInA++;
            }
            assertEquals(2, countInA, "Genau zwei Personen in Raum A: P1 und P4.");
        }

        System.out.println("\n=== Test-Ergebnis ===");
        System.out.println("Gefundene Lösungen: " + solutions.size());
        for (Solution sol : solutions) {
            System.out.println(sol);
        }
    }

    @Test
    void testNoSolutionWhenContradictory() {
        Board board = new Board();
        board.setRows(2);
        board.setCols(2);

        Map<String, String> rooms = new LinkedHashMap<>();
        for (int r = 0; r < 2; r++) for (int c = 0; c < 2; c++) rooms.put(r + "," + c, "A");
        board.setRooms(rooms);

        Map<String, String> objects = new LinkedHashMap<>();
        objects.put("0,0", "Stuhl");
        board.setObjects(objects);

        Map<String, Boolean> canBeOccupied = new LinkedHashMap<>();
        for (int r = 0; r < 2; r++) for (int c = 0; c < 2; c++) canBeOccupied.put(r + "," + c, true);
        board.setCanBeOccupied(canBeOccupied);

        List<Clue> clues = new ArrayList<>();

        Clue p1 = new Clue();
        p1.setType(ClueType.ON_OBJECT);
        p1.setPersonName("P1");
        p1.setObject("Stuhl");
        p1.setOriginalText("Er saß auf einem Stuhl.");
        clues.add(p1);

        Clue p2 = new Clue();
        p2.setType(ClueType.ON_OBJECT);
        p2.setPersonName("P2");
        p2.setObject("Stuhl");
        p2.setOriginalText("Er saß auf einem Stuhl.");
        clues.add(p2);

        BacktrackingSolver solver = new BacktrackingSolver(board, clues);
        Map<String, Set<ConstraintPropagation.Position>> domains = new LinkedHashMap<>();
        for (String person : List.of("P1", "P2")) {
            domains.put(person, getAllPositions(board));
        }

        List<Solution> solutions = solver.solve(domains);
        assertTrue(solutions.isEmpty(),
                "Bei widersprüchlichen Constraints sollte keine Lösung gefunden werden.");
    }

    private Set<ConstraintPropagation.Position> getAllPositions(Board board) {
        Set<ConstraintPropagation.Position> positions = new LinkedHashSet<>();
        for (int r = 0; r < board.getRows(); r++) {
            for (int c = 0; c < board.getCols(); c++) {
                if (board.isOccupiable(r, c)) {
                    positions.add(new ConstraintPropagation.Position(r, c, board.getRoom(r, c)));
                }
            }
        }
        return positions;
    }
}
