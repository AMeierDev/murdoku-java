package de.murdoku.solver.solver;

import de.murdoku.solver.model.*;
import java.util.*;

/**
 * Reduziert die Domänen jeder Person durch Constraint-Propagation.
 * Gibt eine Map<PersonName -> Set<Position>> zurück oder null bei Widerspruch.
 */
public class ConstraintPropagation {

    private final Board board;
    private final List<Clue> allClues;

    public ConstraintPropagation(Board board, List<Clue> allClues) {
        this.board = board;
        this.allClues = allClues;
    }

    /**
     * Führt Constraint-Propagation durch.
     * @return Map von PersonName zu möglichen Positionen, oder null bei Widerspruch.
     */
    public Map<String, Set<Position>> propagate() {
        // Initialisiere Domänen: alle belegbaren Felder für jede Person
        Map<String, Set<Position>> domains = new LinkedHashMap<>();

        for (Clue clue : allClues) {
            if (clue.getPersonName() != null && !domains.containsKey(clue.getPersonName())) {
                domains.put(clue.getPersonName(), getAllOccupiablePositions());
            }
        }

        // Iteriere über alle Constraints und reduziere Domänen
        boolean changed = true;
        int iterations = 0;
        while (changed && iterations < 100) {
            changed = false;
            iterations++;
            for (Clue clue : allClues) {
                if (clue.getType() == ClueType.UNKNOWN || clue.getPersonName() == null) continue;

                Set<Position> domain = domains.get(clue.getPersonName());
                if (domain == null) continue;

                int before = domain.size();
                reduceDomain(domain, clue);
                changed |= domain.size() != before;
            }
        }

        // Debug: Zeige Domänen vor Rückgabe
        for (Map.Entry<String, Set<Position>> e : domains.entrySet()) {
            System.out.println("  " + e.getKey() + ": " + e.getValue().size() + " Positionen");
            if (e.getValue().isEmpty()) {
                System.err.println("⚠️ Widerspruch: " + e.getKey() + " hat keine gültigen Positionen mehr!");
                return null;
            }
        }

        return domains;
    }

    private void reduceDomain(Set<Position> domain, Clue clue) {
        switch (clue.getType()) {
            case IN_ROOM:
                filterByRoom(domain, clue.getRoom());
                break;
            case NOT_IN_ROOM:
                removeFromRoom(domain, clue.getRoom());
                break;
            case ON_OBJECT:
                filterByObject(domain, clue.getObject());
                break;
            case ALONE_IN_ROOM:
                // Wird später im Solver behandelt (keine Domänen-Reduktion hier)
                break;
            case SAME_ROOM_AS:
                // Wird später im Solver behandelt
                break;
            case BESIDE_OBJECT:
                filterByBesideObject(domain, clue.getObject(), clue.getDirection());
                break;
            case ROW_RELATION:
            case COLUMN_RELATION:
                // Werden später im Solver behandelt
                break;
            case AND:
            case OR:
            case NOT:
                // Logische Kombinationen werden im Solver evaluiert
                break;
            case UNKNOWN:
                // Nicht abbildbar – wird gemeldet, nicht ignoriert
                System.err.println("⚠️ Nicht abbildbarer Hinweis für " + clue.getPersonName() + ": " + clue.getOriginalText());
                break;
        }
    }

    private void filterByRoom(Set<Position> domain, String room) {
        if (room == null || room.isEmpty()) return;
        // Case-insensitive: Board kann "BIBLIOTHEK" haben, Clue sagt "Bibliothek"
        domain.removeIf(p -> !board.getRoom(p.row, p.col).equalsIgnoreCase(room));
    }

    private void removeFromRoom(Set<Position> domain, String room) {
        if (room == null || room.isEmpty()) return;
        domain.removeIf(p -> board.getRoom(p.row, p.col).equalsIgnoreCase(room));
    }

    private void filterByObject(Set<Position> domain, String object) {
        if (object == null || object.isEmpty()) return;
        // Zellen ohne Objekt (null) NICHT entfernen – sie könnten passen
        domain.removeIf(p -> {
            String obj = board.getObject(p.row, p.col);
            return obj != null && !obj.equalsIgnoreCase(object);
        });
    }

    private void filterByBesideObject(Set<Position> domain, String object, Direction direction) {
        // "neben" = direkt benachbart (4er-Nachbarschaft) UND im selben Raum wie das Objekt
        if (object == null || object.isEmpty()) return;

        Set<Position> besidePositions = new LinkedHashSet<>();
        for (int r = 0; r < board.getRows(); r++) {
            for (int c = 0; c < board.getCols(); c++) {
                if (board.getObject(r, c) != null &&
                    board.getObject(r, c).equalsIgnoreCase(object)) {
                    // Finde benachbarte Felder in gegebener Richtung
                    int[] dr;
                    int[] dc;
                    if (direction == Direction.UP) { dr = new int[]{0}; dc = new int[]{0}; }
                    else if (direction == Direction.DOWN) { dr = new int[]{1}; dc = new int[]{0}; }
                    else if (direction == Direction.LEFT) { dr = new int[]{-1, 1}; dc = new int[]{0}; }
                    else if (direction == Direction.RIGHT) { dr = new int[]{-1, 1}; dc = new int[]{0}; }
                    else { // direction=null: alle 4 Richtungen
                        dr = new int[]{-1, 1, 0, 0};
                        dc = new int[]{0, 0, -1, 1};
                    }

                    for (int i = 0; i < dr.length; i++) {
                        int nr = r + dr[i];
                        int nc = c + dc[i];
                        if (nr >= 0 && nr < board.getRows() && nc >= 0 && nc < board.getCols()) {
                            // Muss im selben Raum wie das Objekt sein UND begehbar
                            String objRoom = board.getRoom(r, c);
                            String neighborRoom = board.getRoom(nr, nc);
                            if (objRoom.equalsIgnoreCase(neighborRoom) && board.isOccupiable(nr, nc)) {
                                besidePositions.add(new Position(nr, nc, neighborRoom));
                            }
                        }
                    }
                }
            }
        }

        domain.retainAll(besidePositions);
    }

    private Set<Position> getAllOccupiablePositions() {
        Set<Position> positions = new LinkedHashSet<>();
        for (int r = 0; r < board.getRows(); r++) {
            for (int c = 0; c < board.getCols(); c++) {
                if (board.isOccupiable(r, c)) {
                    positions.add(new Position(r, c, board.getRoom(r, c)));
                }
            }
        }
        return positions;
    }

    public static class Position {
        public final int row, col;
        public final String room;

        public Position(int row, int col, String room) {
            this.row = row;
            this.col = col;
            this.room = room;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Position)) return false;
            Position p = (Position) o;
            return row == p.row && col == p.col;
        }

        @Override
        public int hashCode() {
            return Objects.hash(row, col);
        }

        @Override
        public String toString() {
            return "(" + row + "," + col + ") [" + room + "]";
        }
    }
}
