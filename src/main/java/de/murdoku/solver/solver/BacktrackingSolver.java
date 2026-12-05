package de.murdoku.solver.solver;

import de.murdoku.solver.model.*;
import java.util.*;

/**
 * Reiner Java-Solver: Constraint-Propagation + Backtracking mit MRV-Heuristik.
 * Sucht ALLE Lösungen. 0 oder >1 Lösung deutet auf einen Lesefehler hin.
 */
public class BacktrackingSolver {

    private final Board board;
    private final List<Clue> allClues;
    private final String victimName;
    private final List<Solution> solutions = new ArrayList<>();

    public BacktrackingSolver(Board board, List<Clue> allClues) {
        this.board = board;
        this.allClues = allClues;
        // Finde das Opfer (Person mit ALONE_IN_ROOM Hinweis oder Rolle OPFER)
        this.victimName = findVictim();
    }

    private String findVictim() {
        // Suche nach Person mit ALONE_IN_ROOM Hinweis
        for (Clue clue : allClues) {
            if (clue.getType() == ClueType.ALONE_IN_ROOM && clue.getPersonName() != null) {
                return clue.getPersonName();
            }
        }
        // Suche nach "Opfer" im Originaltext
        for (Clue clue : allClues) {
            if (clue.getOriginalText() != null && clue.getOriginalText().toLowerCase().contains("opfer")) {
                return clue.getPersonName();
            }
        }
        System.err.println("⚠️ Opfer konnte nicht automatisch identifiziert werden. Bitte manuell angeben.");
        return null;
    }

    /**
     * Löst das Rätsel und gibt alle Lösungen zurück.
     */
    public List<Solution> solve(Map<String, Set<ConstraintPropagation.Position>> initialDomains) {
        // Konvertiere ConstraintPropagation.Position → Solution.Position
        Map<String, Set<Solution.Position>> domains = new LinkedHashMap<>();
        for (Map.Entry<String, Set<ConstraintPropagation.Position>> e : initialDomains.entrySet()) {
            Set<Solution.Position> posSet = new LinkedHashSet<>();
            for (ConstraintPropagation.Position p : e.getValue()) {
                posSet.add(new Solution.Position(p.row, p.col, board.getRoom(p.row, p.col)));
            }
            domains.put(e.getKey(), posSet);
        }

        // Finde alle Personennamen
        List<String> persons = new ArrayList<>(domains.keySet());

        // Backtracking starten
        backtrack(persons, 0, domains, new HashMap<>());

        return solutions;
    }

    private void backtrack(List<String> persons, int idx, Map<String, Set<Solution.Position>> domains, Map<String, Solution.Position> assignment) {
        if (idx == persons.size()) {
            // Alle Personen platziert → Lösung gefunden!
            Solution sol = new Solution();
            sol.setPositions(new LinkedHashMap<>(assignment));
            sol.setMurderer(findMurderer(assignment));
            sol.setReasoning(buildReasoning(assignment, domains));
            solutions.add(sol);
            return;
        }

        String person = persons.get(idx);
        Set<Solution.Position> domain = domains.get(person);

        // MRV: wähle Variable mit kleinster Domäne (bereits sortiert)
        for (Solution.Position pos : new ArrayList<>(domain)) {
            assignment.put(person, pos);

            if (isConsistent(assignment, person, pos)) {
                backtrack(persons, idx + 1, domains, assignment);
            }

            assignment.remove(person);
        }
    }

    /** Prüft Konsistenz der aktuellen Zuweisung. */
    private boolean isConsistent(Map<String, Solution.Position> assignment, String person, Solution.Position pos) {
        // 1. Keine andere Person in derselben Zeile oder Spalte
        for (Map.Entry<String, Solution.Position> e : assignment.entrySet()) {
            if (e.getKey().equals(person)) continue;
            Solution.Position other = e.getValue();
            if (pos.getRow() == other.getRow() || pos.getCol() == other.getCol()) return false;
        }

        // 2. ALONE_IN_ROOM: Person ist die Einzige in ihrem Raum.
        // Im Mord-Szenario sind genau 2 Personen im Raum (Opfer + Mörder).
        // Daher erlauben wir count == 1 oder count == 2, aber nicht mehr.
        for (Clue clue : allClues) {
            if (clue.getType() != ClueType.ALONE_IN_ROOM) continue;
            String room = clue.getRoom();
            if (room == null || room.isEmpty()) continue;

            int count = 0;
            for (Map.Entry<String, Solution.Position> e : assignment.entrySet()) {
                if (board.getRoom(e.getValue().getRow(), e.getValue().getCol()).equals(room)) {
                    count++;
                }
            }
            if (count > 2) return false;
        }

        // 3. ON_OBJECT: Person muss auf einem Feld mit dem Objekt sein
        for (Clue clue : allClues) {
            if (clue.getType() != ClueType.ON_OBJECT || !clue.getPersonName().equals(person)) continue;
            String obj = clue.getObject();
            if (obj == null || obj.isEmpty()) continue;
            String actualObj = board.getObject(pos.getRow(), pos.getCol());
            if (actualObj == null || !actualObj.equalsIgnoreCase(obj)) return false;
        }

        // 4. IN_ROOM: Person muss in einem bestimmten Raum sein
        for (Clue clue : allClues) {
            if (clue.getType() != ClueType.IN_ROOM || !clue.getPersonName().equals(person)) continue;
            String room = clue.getRoom();
            if (room == null || room.isEmpty()) continue;
            if (!board.getRoom(pos.getRow(), pos.getCol()).equals(room)) return false;
        }

        // 5. NOT_IN_ROOM: Person darf nicht in einem bestimmten Raum sein
        for (Clue clue : allClues) {
            if (clue.getType() != ClueType.NOT_IN_ROOM || !clue.getPersonName().equals(person)) continue;
            String room = clue.getRoom();
            if (room == null || room.isEmpty()) continue;
            if (board.getRoom(pos.getRow(), pos.getCol()).equals(room)) return false;
        }

        // 6. SAME_ROOM_AS: Person und Ziel müssen im selben Raum sein
        for (Clue clue : allClues) {
            if (clue.getType() != ClueType.SAME_ROOM_AS || !clue.getPersonName().equals(person)) continue;
            String target = clue.getTargetPerson();
            if (target == null || target.isEmpty()) continue;

            Solution.Position targetPos = assignment.get(target);
            if (targetPos == null) continue;

            String personRoom = board.getRoom(pos.getRow(), pos.getCol());
            String targetRoom = board.getRoom(targetPos.getRow(), targetPos.getCol());
            if (!personRoom.equals(targetRoom)) return false;
        }

        // 7. BESIDE_OBJECT: Person muss neben einem Objekt sein (adjacent + gleicher Raum)
        for (Clue clue : allClues) {
            if (clue.getType() != ClueType.BESIDE_OBJECT || !clue.getPersonName().equals(person)) continue;
            String obj = clue.getObject();
            if (obj == null || obj.isEmpty()) continue;

            boolean found = false;
            for (int dr = -1; dr <= 1; dr++) {
                for (int dc = -1; dc <= 1; dc++) {
                    if (dr == 0 && dc == 0) continue;
                    int nr = pos.getRow() + dr;
                    int nc = pos.getCol() + dc;
                    if (nr >= 0 && nr < board.getRows() && nc >= 0 && nc < board.getCols()) {
                        String neighborObj = board.getObject(nr, nc);
                        if (neighborObj != null && neighborObj.equalsIgnoreCase(obj)) {
                            String personRoom = board.getRoom(pos.getRow(), pos.getCol());
                            String neighborRoom = board.getRoom(nr, nc);
                            if (personRoom.equals(neighborRoom)) {
                                found = true;
                                break;
                            }
                        }
                    }
                }
                if (found) break;
            }
            if (!found) return false;
        }

        // 8. ROW_RELATION / COLUMN_RELATION: Zeilen-/Spaltenbeziehung prüfen
        for (Clue clue : allClues) {
            if ((clue.getType() != ClueType.ROW_RELATION && clue.getType() != ClueType.COLUMN_RELATION) || !clue.getPersonName().equals(person)) continue;
            String target = clue.getTargetPerson();
            if (target == null || target.isEmpty()) continue;

            Solution.Position targetPos = assignment.get(target);
            if (targetPos == null) continue;

            int rowDiff = pos.getRow() - targetPos.getRow();
            int colDiff = pos.getCol() - targetPos.getCol();

            if (clue.getType() == ClueType.ROW_RELATION) {
                if (colDiff != 0) return false;
            } else {
                if (rowDiff != 0) return false;
            }
        }

        return true;
    }

    /** Findet den Mörder: wer als Einziger mit dem Opfer im selben Raum ist. */
    private String findMurderer(Map<String, Solution.Position> assignment) {
        if (victimName == null || !assignment.containsKey(victimName)) return "UNBEKANNT";

        Solution.Position victimPos = assignment.get(victimName);
        String victimRoom = board.getRoom(victimPos.getRow(), victimPos.getCol());

        List<String> inSameRoom = new ArrayList<>();
        for (Map.Entry<String, Solution.Position> e : assignment.entrySet()) {
            if (!e.getKey().equals(victimName) && board.getRoom(e.getValue().getRow(), e.getValue().getCol()).equals(victimRoom)) {
                inSameRoom.add(e.getKey());
            }
        }

        if (inSameRoom.size() == 1) return inSameRoom.get(0);

        System.err.println("⚠️ Kein eindeutiger Mörder: " + inSameRoom.size() + " Personen im selben Raum wie " + victimName);
        return "UNBEKANNT";
    }

    /** Baut Begründung für jede Person. */
    private List<String> buildReasoning(Map<String, Solution.Position> assignment, Map<String, Set<Solution.Position>> domains) {
        List<String> reasoning = new ArrayList<>();
        for (Map.Entry<String, Solution.Position> e : assignment.entrySet()) {
            String person = e.getKey();
            Solution.Position pos = e.getValue();

            StringBuilder sb = new StringBuilder(person);
            String room = board.getRoom(pos.getRow(), pos.getCol());
            sb.append(" → (").append(pos.getRow()).append(",").append(pos.getCol()).append(") [").append(room).append("]");

            for (Clue clue : allClues) {
                if (!clue.getPersonName().equals(person)) continue;
                String text = clue.getOriginalText();
                if (text != null && !text.isEmpty()) {
                    sb.append("\n    ").append(text);
                }
            }
            reasoning.add(sb.toString());
        }
        return reasoning;
    }
}
