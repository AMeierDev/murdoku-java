package com.murdoku.solver.model;

import java.util.*;

/**
 * Ergebnis des Solvers: eine vollstaendige Zuordnung von Personen zu Feldern.
 */
public class Solution {
    private final Board board;
    private final String[][] assignment;
    private final int solutionIndex;

    public Solution(Board board, int solutionIndex) {
        this.board = Objects.requireNonNull(board);
        this.solutionIndex = solutionIndex;
        this.assignment = new String[board.getSize()][board.getSize()];
    }

    public void set(int row, int col, String personName) { assignment[row][col] = personName; }
    public String get(int row, int col) { return assignment[row][col]; }

    public Optional<int[]> findPosition(String personName) {
        // Personen koennen AUCH auf Objekt-Feldern stehen (Stuhl, Teppich, Pflanze, Regal, Sofa),
        // daher wird hier NICHT nach board.getObjectAt() gefiltert.
        for (int r = 0; r < board.getSize(); r++)
            for (int c = 0; c < board.getSize(); c++)
                if (assignment[r][c] != null && assignment[r][c].equals(personName))
                    return Optional.of(new int[]{r, c});
        return Optional.empty();
    }

    public Board getBoard() { return board; }
    public int getSolutionIndex() { return solutionIndex; }

    public String findMurderer(List<Person> persons) {
        String victimName = null;
        for (Person p : persons) if (p.isVictim()) { victimName = p.getName(); break; }
        if (victimName == null) return "Opfer nicht gefunden!";

        Optional<int[]> victimPos = findPosition(victimName);
        if (victimPos.isEmpty()) return "Opfer-Position unbekannt!";

        int[] vPos = victimPos.get();
        String victimRoom = board.getRoomId(vPos[0], vPos[1]);

        List<String> inSameRoom = new ArrayList<>();
        for (Person p : persons) {
            if (p.isVictim()) continue;
            Optional<int[]> pos = findPosition(p.getName());
            if (pos.isPresent() && board.getRoomId(pos.get()[0], pos.get()[1]).equals(victimRoom))
                inSameRoom.add(p.getName());
        }

        if (inSameRoom.size() == 1) return inSameRoom.get(0);
        if (inSameRoom.isEmpty()) return "Kein eindeutiger Moerder!";
        return "Mehrere Personen im Opfer-Raum: " + inSameRoom;
    }

    @Override public String toString() {
        StringBuilder sb = new StringBuilder("Loesung #").append(solutionIndex).append(":\n");
        int size = board.getSize();
        sb.append(String.format("%-12s", " "));
        for (int c = 0; c < size; c++) {
            String obj = board.getObjectAt(0, c);
            sb.append(obj != null ? String.format("%-12s", obj) : String.format("%4d ", c + 1));
        }
        sb.append("\n");

        for (int r = 0; r < size; r++) {
            String roomLabel = board.getRoomId(r, 0);
            if (r == 0 || !board.getRoomId(r - 1, 0).equals(roomLabel))
                sb.append(String.format("%-12s", roomLabel));
            else sb.append(String.format("%-12s", " "));

            for (int c = 0; c < size; c++) {
                String obj = board.getObjectAt(r, c);
                if (obj != null) {
                    sb.append(String.format("%-12s", obj));
                } else {
                    String person = assignment[r][c];
                    sb.append(person != null ? String.format("%-12s", person.substring(0, Math.min(person.length(), 12))) : String.format("%-12s", " "));
                }
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Solution s)) return false;
        for (int r = 0; r < board.getSize(); r++)
            for (int c = 0; c < board.getSize(); c++)
                if (!Objects.equals(assignment[r][c], s.assignment[r][c])) return false;
        return true;
    }

    @Override public int hashCode() {
        int h = 1;
        for (int r = 0; r < board.getSize(); r++)
            for (int c = 0; c < board.getSize(); c++)
                h = 31 * h + Objects.hash(assignment[r][c]);
        return h;
    }
}
