package com.murdoku.solver.solver;

import com.murdoku.solver.model.*;
import java.util.*;

/**
 * Murdoku-Solver: Backtracking mit MRV-Heuristik und AC-3 Constraint-Propagation.
 * Findet ALLE Loesungen. 0 oder >1 Loesung = Lesefehler melden.
 */
public class MurdokuSolver {
    private final Board board;
    private final List<Person> persons;
    private final String victimName;

    public MurdokuSolver(Board board, List<Person> persons) {
        this.board = Objects.requireNonNull(board);
        this.persons = new ArrayList<>(persons);
        this.victimName = persons.stream()
                .filter(Person::isVictim).map(Person::getName).findFirst().orElse(null);
    }

    /** Finde alle Loesungen. */
    public List<Solution> solve() {
        List<Solution> solutions = new ArrayList<>();
        Map<String, Set<int[]>> domains = initDomains();
        backtrack(domains, 0, new Solution(board, 1), solutions);
        return solutions;
    }

    private Map<String, Set<int[]>> initDomains() {
        Map<String, Set<int[]>> domains = new HashMap<>();
        for (Person p : persons) {
            // Alle Personen (inkl. Opfer) werden auf das Raster platziert
            Set<int[]> domain = new HashSet<>();
            int size = board.getSize();
            for (int r = 0; r < size; r++)
                for (int c = 0; c < size; c++)
                    if (board.isBelegbar(r, c))
                        domain.add(new int[]{r, c});
            // Einzelne Constraints direkt anwenden (IN_ROOM, NOT_IN_ROOM etc.)
            for (Clue clue : p.getClues()) {
                if (clue.getType() == ClueType.UNKNOWN) continue;
                Iterator<int[]> it = domain.iterator();
                while (it.hasNext()) {
                    int[] pos = it.next();
                    if (!checkConstraintAll(clue, pos[0], pos[1], new Solution(board, 0))) {
                        it.remove();
                    }
                }
            }
            domains.put(p.getName(), domain);
        }
        return domains;
    }

    private void backtrack(Map<String, Set<int[]>> domains, int depth,
                           Solution sol, List<Solution> solutions) {
        System.out.println("BACKTRACK depth=" + depth);
        for (String p : domains.keySet()) System.out.print("  " + p + ":" + domains.get(p).size() + " ");
        System.out.println();
        System.out.println("    depth=" + depth + " persons.size()=" + persons.size() + " domains.size()=" + domains.size()
            + " check: " + depth + ">= " + persons.size() + " = " + (depth >= persons.size()));
        if (depth >= persons.size()) {
            // Alle Personen zugewiesen – ALONE_IN_ROOM pruefen
            List<String> violations = checkAloneInRoom(sol);
            System.out.println("    BASE CASE: violations=" + violations);
            // Nur echte Fehler (ALONE_IN_ROOM verletzt) blockieren die Loesung.
            // "Kein eindeutiger Moerder!" ist Info, kein Fehler.
            // "Opfer nicht gefunden"/"Opfer-Position unbekannt" sind NOCH KEINE Fehler:
            // sie entstehen nur, wenn die Opfer-Person selbst (noch) nicht zugewiesen ist,
            // d.h. wenn solve() mit einer Liste ohne Opfer aufgerufen wurde.
            // Nur "ALONE_IN_ROOM verletzt" und Mehrfach-Moerder-Situationen sind echte Fehler.
            boolean hasRealError = violations.stream().anyMatch(v -> v.startsWith("ALONE_IN_ROOM verletzt") || v.contains("Opfer nicht gefunden") || v.contains("Opfer-Position unbekannt"));
            if (!hasRealError) {
                // Kopie der aktuellen Zuweisung erstellen
                Solution copy = new Solution(board, solutions.size() + 1);
                for (int r = 0; r < board.getSize(); r++)
                    for (int c = 0; c < board.getSize(); c++)
                        if (sol.get(r, c) != null)
                            copy.set(r, c, sol.get(r, c));
                solutions.add(copy);
            }
            return;
        }

        String nextPerson = pickMrv(domains);
        Set<int[]> domain = domains.get(nextPerson);

        if (domain == null || domain.isEmpty()) return;

        for (int[] pos : new ArrayList<>(domain)) {
            int r = pos[0], c = pos[1];
            if (!domain.contains(pos)) continue;

            System.out.println("  Try " + nextPerson + " at (" + r + "," + c + ") room=" + board.getRoomId(r, c));
            sol.set(r, c, nextPerson);
            // Domain der zugewiesenen Person entfernen – sonst pickMrv waehlt sie wieder
            Map<String, Set<int[]>> newDomains = propagate(domains, r, c, nextPerson, sol);

            if (newDomains != null) {
                // Zugewiesene Person aus Domain entfernen – sonst pickMrv waehlt sie wieder
                newDomains.remove(nextPerson);
                System.out.println("    OK");
                backtrack(newDomains, depth + 1, sol, solutions);
            } else {
                System.out.println("    FILTERED OUT!");
            }

            sol.set(r, c, null);
        }
    }

    /** MRV-Heuristik: waehle Person mit kleinster Domain. */
    private String pickMrv(Map<String, Set<int[]>> domains) {
        String best = null;
        int minSize = Integer.MAX_VALUE;
        System.out.println("  pickMrv:");
        for (Person p : persons) {
            Set<int[]> d = domains.get(p.getName());
            if (d != null && d.size() < minSize) {
                minSize = d.size();
                best = p.getName();
            }
        }
        return best;
    }

    /** AC-3 Constraint-Propagation: pruefe ALLE Constraints aller Personen gegen alle Domains.
     *  Arbeitet auf einer Kopie, damit Backtracking den Originalzustand wiederherstellt. */
    private Map<String, Set<int[]>> propagate(Map<String, Set<int[]>> domains,
                                               int assignedRow, int assignedCol, String assignedPerson, Solution sol) {
        // Kopie erstellen – Backtracking muss Original-Domains wiederherstellen
        Map<String, Set<int[]>> work = new HashMap<>();
        for (Map.Entry<String, Set<int[]>> e : domains.entrySet()) {
            work.put(e.getKey(), new HashSet<>(e.getValue()));
        }

        // Schritt 1: Row/Column-Eindeutigkeit fuer die neu zugewiesene Person
        // (muss NUR EINMAL ausgefuehrt werden – nicht im while-Loop!)
        for (String person : work.keySet()) {
            if (person.equals(assignedPerson)) continue;
            Set<int[]> d = work.get(person);
            if (d == null) return null;

            Iterator<int[]> it = d.iterator();
            while (it.hasNext()) {
                int[] pos = it.next();
                if (pos[0] == assignedRow || pos[1] == assignedCol) {
                    it.remove();
                }
            }
        }

        // Schritt 2: AC-3 Constraint-Propagation (wiederholt bis keine AEnderung)
        System.out.println("    propagate(assigned=" + assignedPerson + ", pos=("+assignedRow+","+assignedCol+")):");
        boolean changed = true;
        int iter = 0;
        while (changed) {
            changed = false;
            iter++;
            System.out.println("      iter=" + iter);

            // ALLE Constraints aller Personen gegen ALLE Domains pruefen
            System.out.println("      step2: checking persons");
            for (Person p : persons) {
                if (p.getName().equals(assignedPerson)) continue;
                Set<int[]> d = work.get(p.getName());
                // Person nicht in work (bereits zugewiesen oder entfernt) → ueberspringen
                if (d == null) continue;
                System.out.print("        " + p.getName() + ":" + d.size());

                for (Clue clue : p.getClues()) {
                    if (clue.getType() == ClueType.UNKNOWN) continue;
                    Iterator<int[]> it = d.iterator();
                    while (it.hasNext()) {
                        int[] pos = it.next();
                        if (!checkConstraintAll(clue, pos[0], pos[1], sol)) {
                            it.remove();
                            changed = true;
                        }
                    }
                }
                System.out.println(" -> " + d.size());
            }

            // 3. Pruefe ob eine Domain leer wurde
            for (String person : work.keySet()) {
                if (work.get(person).isEmpty()) {
                    System.out.println("      RETURN NULL: empty " + person);
                    return null;
                }
            }
        }
        System.out.print("    result:");
        for (String p : work.keySet()) {
            Set<int[]> d = work.get(p);
            System.out.print(" " + p + ":" + d.size());
        }
        System.out.println();

        // 4. Pruefe ob bereits zugewiesene Personen neue Constraints verletzen
        System.out.println("      step4: checking assigned persons");
        for (Person p : persons) {
            Optional<int[]> pos = sol.findPosition(p.getName());
            if (!pos.isPresent()) continue;
            int[] assignedPos = pos.get();
            System.out.print("        " + p.getName() + " at ("+assignedPos[0]+","+assignedPos[1]+"): ");

            for (Clue clue : p.getClues()) {
                if (clue.getType() == ClueType.UNKNOWN) continue;
                // Pruefe ob dieser Constraint mit der neu zugewiesenen Person konsistent ist
                boolean ok = checkConstraintWithNew(clue, assignedPos[0], assignedPos[1],
                        assignedRow, assignedCol, assignedPerson, sol);
                System.out.print(" " + clue.getType() + "=" + ok);
                if (!ok) {
                    System.out.println(" FAIL → null");
                    return null;
                }
            }
            System.out.println();
        }

        return work;
    }

    /** Prueft ob ein Constraint mit ALLEN aktuellen Zuweisungen konsistent ist. */
    private boolean checkConstraintAll(Clue clue, int row, int col, Solution sol) {
        String roomId = board.getRoomId(row, col);

        switch (clue.getType()) {
            case IN_ROOM:
                return roomId != null && roomId.equals(clue.getTargetRoomId());
            case NOT_IN_ROOM:
                return roomId == null || !roomId.equals(clue.getTargetRoomId());
            case ON_OBJECT: {
                // Die Person muss AUF einem Feld mit diesem Objekt stehen.
                // (frueher: return true mit dem Kommentar "Domain-Filterung behandelt
                // dies bereits" - aber die Domain-Initialisierung filtert ON_OBJECT nie!)
                String obj = board.getObjectAt(row, col);
                return clue.getTargetObject() != null && clue.getTargetObject().equals(obj);
            }
            case ALONE_IN_ROOM:
                return true; // Wird spaeter geprueft
            case SAME_ROOM_AS: {
                String targetPerson = clue.getTargetPerson();
                if (targetPerson == null) return true;
                Optional<int[]> targetPos = sol.findPosition(targetPerson);
                if (targetPos.isEmpty()) return true; // Noch nicht zugewiesen - ok
                String targetRoom = board.getRoomId(targetPos.get()[0], targetPos.get()[1]);
                return roomId != null && roomId.equals(targetRoom);
            }
            case BESIDE_OBJECT: {
                List<int[]> besideCells = board.getCellsWithObject(clue.getTargetObject());
                for (int[] objPos : besideCells) {
                    String objRoom = board.getRoomId(objPos[0], objPos[1]);
                    if (objRoom != null && objRoom.equals(roomId)) {
                        int[] dr = {-1, 1, 0, 0}, dc = {0, 0, -1, 1};
                        for (int d = 0; d < 4; d++) {
                            if (row + dr[d] == objPos[0] && col + dc[d] == objPos[1]) return true;
                        }
                    }
                }
                return false;
            }
            case ROW_RELATION: {
                int dir = clue.getDirection(); // 0=up, 1=down
                Optional<int[]> refPos = sol.findPosition(clue.getTargetPerson());
                if (refPos.isEmpty()) return true; // Referenz noch nicht zugewiesen - kann nicht filtern
                int[] ref = refPos.get();
                if (dir == 0) { // up: personName.row = refRow - offset
                    return row == ref[0] - clue.getOffset();
                } else { // down: personName.row = refRow + offset
                    return row == ref[0] + clue.getOffset();
                }
            }
            case COLUMN_RELATION: {
                int cdir = clue.getDirection(); // 2=left, 3=right
                Optional<int[]> refPos = sol.findPosition(clue.getTargetPerson());
                if (refPos.isEmpty()) return true; // Referenz noch nicht zugewiesen - kann nicht filtern
                int[] ref = refPos.get();
                if (cdir == 2) { // left: personName.col = refCol - offset
                    return col == ref[1] - clue.getOffset();
                } else { // right: personName.col = refCol + offset
                    return col == ref[1] + clue.getOffset();
                }
            }
            case PLUS_RELATION: {
                // Wird durch Row/Column-Eindeutigkeit in Schritt 1 abgedeckt
                return true;
            }
            case MINUS_RELATION: {
                // Wird durch Row/Column-Eindeutigkeit in Schritt 1 abgedeckt
                return true;
            }
            case AND: {
                for (Clue sub : clue.getSubClues()) {
                    if (!checkConstraintAll(sub, row, col, sol)) return false;
                }
                return true;
            }
            case OR: {
                for (Clue sub : clue.getSubClues()) {
                    if (checkConstraintAll(sub, row, col, sol)) return true;
                }
                return false;
            }
            case NOT: {
                for (Clue sub : clue.getSubClues()) {
                    if (checkConstraintAll(sub, row, col, sol)) return false;
                }
                return true;
            }
            default:
                return true;
        }
    }

    /** Prueft ob ein Constraint mit der NEU zugewiesenen Person konsistent ist.
     *  @param assignedPerson die neu zugewiesene Person (fuer SAME_ROOM_AS Pruefung)
     */
    private boolean checkConstraintWithNew(Clue clue, int row, int col,
                                            int newRow, int newCol, String assignedPerson, Solution sol) {
        String roomId = board.getRoomId(row, col);

        switch (clue.getType()) {
            case ROW_RELATION: {
                int dir = clue.getDirection();
                Optional<int[]> refPos = sol.findPosition(clue.getTargetPerson());
                if (refPos.isEmpty()) return true; // Referenz noch nicht zugewiesen - ok
                int[] ref = refPos.get();
                if (dir == 0) { // up: personName.row = refRow - offset
                    return row == ref[0] - clue.getOffset();
                } else { // down: personName.row = refRow + offset
                    return row == ref[0] + clue.getOffset();
                }
            }
            case COLUMN_RELATION: {
                int cdir = clue.getDirection();
                Optional<int[]> refPos = sol.findPosition(clue.getTargetPerson());
                if (refPos.isEmpty()) return true; // Referenz noch nicht zugewiesen - ok
                int[] ref = refPos.get();
                if (cdir == 2) { // left: personName.col = refCol - offset
                    return col == ref[1] - clue.getOffset();
                } else { // right: personName.col = refCol + offset
                    return col == ref[1] + clue.getOffset();
                }
            }
            case PLUS_RELATION: {
                int pdir = clue.getDirection();
                if (pdir == 0) return row != newRow + clue.getOffset();
                if (pdir == 1) return row != newRow - clue.getOffset();
                if (pdir == 2) return col != newCol + clue.getOffset();
                if (pdir == 3) return col != newCol - clue.getOffset();
                return true;
            }
            case MINUS_RELATION: {
                int mdir = clue.getDirection();
                if (mdir == 0) return row != newRow - clue.getOffset();
                if (mdir == 1) return row != newRow + clue.getOffset();
                if (mdir == 2) return col != newCol - clue.getOffset();
                if (mdir == 3) return col != newCol + clue.getOffset();
                return true;
            }
            case SAME_ROOM_AS: {
                String targetPerson = clue.getTargetPerson();
                if (targetPerson == null) return true;
                // Wenn der Constraint die neu zugewiesene Person referenziert,
                // muss geprueft werden ob beide im selben Raum sind
                if (targetPerson.equals(assignedPerson)) {
                    String newRoomId = board.getRoomId(newRow, newCol);
                    return roomId != null && roomId.equals(newRoomId);
                }
                // Referenz noch nicht zugewiesen - kann nicht pruefen
                return true;
            }
            default:
                // Andere Constraints (IN_ROOM, NOT_IN_ROOM, ALONE_IN_ROOM etc.)
                // beziehen sich auf die Position der Person selbst und aendern sich
                // durch eine neue Zuweisung nicht.
                return true;
        }
    }

    /** Prueft alle ALONE_IN_ROOM-Constraints nach Abschluss. */
    public List<String> checkAloneInRoom(Solution sol) {
        List<String> violations = new ArrayList<>();
        if (victimName == null) return Collections.singletonList("Opfer nicht gefunden!");

        Optional<int[]> victimPos = sol.findPosition(victimName);
        if (victimPos.isEmpty()) return Collections.singletonList("Opfer-Position unbekannt!");

        int[] vPos = victimPos.get();
        String victimRoom = board.getRoomId(vPos[0], vPos[1]);

        for (Person p : persons) {
            for (Clue clue : p.getClues()) {
                if (clue.getType() != ClueType.ALONE_IN_ROOM) continue;
                Optional<int[]> pos = sol.findPosition(p.getName());
                if (!pos.isPresent()) continue;
                String room = board.getRoomId(pos.get()[0], pos.get()[1]);
                List<String> othersInRoom = new ArrayList<>();
                for (Person p2 : persons) {
                    if (p2.isVictim() || p2.getName().equals(p.getName())) continue;
                    Optional<int[]> pos2 = sol.findPosition(p2.getName());
                    if (pos2.isPresent() && board.getRoomId(pos2.get()[0], pos2.get()[1]).equals(room)) {
                        othersInRoom.add(p2.getName());
                    }
                }
                if (!othersInRoom.isEmpty()) {
                    violations.add("ALONE_IN_ROOM verletzt fuer " + p.getName()
                            + ": " + othersInRoom + " ist auch in Raum '" + room + "'");
                }
            }
        }

        // Moerder finden
        List<String> inSameRoom = new ArrayList<>();
        for (Person p : persons) {
            if (p.isVictim()) continue;
            Optional<int[]> pos = sol.findPosition(p.getName());
            if (pos.isPresent() && board.getRoomId(pos.get()[0], pos.get()[1]).equals(victimRoom)) {
                inSameRoom.add(p.getName());
            }
        }

        if (inSameRoom.size() == 1) {
            violations.add("Moerder: " + inSameRoom.get(0));
        } else if (inSameRoom.isEmpty()) {
            violations.add("Kein eindeutiger Moerder!");
        } else {
            violations.add("Mehrere Personen im Opfer-Raum: " + inSameRoom);
        }

        return violations;
    }
}