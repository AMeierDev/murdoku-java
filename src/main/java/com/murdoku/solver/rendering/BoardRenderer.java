package com.murdoku.solver.rendering;

import com.murdoku.solver.model.*;
import java.util.List;
import java.util.Optional;

/**
 * Rendert das gelste Raster in der Konsole.
 */
public class BoardRenderer {

    /** Zeigt alle Loesungen, den Moerder und Begruendung je Person an. */
    public static void render(List<Solution> solutions, List<Person> persons) {
        System.out.println("\n" + "=".repeat(60));
        System.out.println("  MURDOKU SOLVER - Ergebnis");
        System.out.println("=".repeat(60));

        if (solutions.isEmpty()) {
            System.err.println("\n  FEHLER: Keine Loesung gefunden!");
            System.err.println("  Dies deutet auf einen Lesefehler hin.");
            return;
        }

        for (Solution sol : solutions) {
            renderSolution(sol, persons);
        }
    }

    private static void renderSolution(Solution sol, List<Person> persons) {
        Board board = sol.getBoard();
        int size = board.getSize();

        System.out.println("\n  Lsung #" + sol.getSolutionIndex() + ":");
        System.out.println("  " + "-".repeat(60));

        // Header mit Spaltennummern und Objekten
        StringBuilder header = new StringBuilder("    ");
        for (int c = 0; c < size; c++) {
            String obj = board.getObjectAt(0, c);
            if (obj != null) {
                header.append(String.format("%-12s", truncate(obj, 12)));
            } else {
                header.append(String.format("%4d ", c + 1));
            }
        }
        System.out.println(header);

        // Zeilen mit Raumnamen und Zuweisungen
        for (int r = 0; r < size; r++) {
            String roomLabel = board.getRoomId(r, 0);
            if (r == 0 || !board.getRoomId(r - 1, 0).equals(roomLabel)) {
                System.out.print("    " + String.format("%-12s", truncate(roomLabel, 12)));
            } else {
                System.out.print("    " + String.format("%-12s", ""));
            }

            for (int c = 0; c < size; c++) {
                String obj = board.getObjectAt(r, c);
                if (obj != null) {
                    System.out.printf("%-12s", truncate(obj, 12));
                } else {
                    String person = sol.get(r, c);
                    if (person != null) {
                        System.out.printf("%-12s", truncate(person, 12));
                    } else {
                        System.out.print("            ");
                    }
                }
            }
            System.out.println();
        }

        // Morder finden und anzeigen
        String murderer = sol.findMurderer(persons);
        if (!murderer.equals("Kein eindeutiger Morder!")) {
            System.out.println("\n  ** Morder: " + murderer + " **");
        } else {
            System.err.println("\n  !! Kein eindeutiger Morder gefunden!");
        }

        // Begrndung je Person
        System.out.println("\n  Begrndung je Person:");
        for (Person p : persons) {
            Optional<int[]> pos = sol.findPosition(p.getName());
            if (pos.isPresent()) {
                int[] loc = pos.get();
                String room = board.getRoomId(loc[0], loc[1]);
                System.out.println("    " + p.getName() + ": Raum '" + room + "' bei (" + loc[0] + "," + loc[1] + ")");

                // Zeige relevante Hinweise
                for (Clue clue : p.getClues()) {
                    if (clue.getType() == ClueType.UNKNOWN) continue;
                    System.out.println("      - " + clue);
                }
            } else {
                System.err.println("    " + p.getName() + ": NICHT ZUGEWIESEN!");
            }
        }

        // ALONE_IN_ROOM Verletzungen
        List<String> violations = new com.murdoku.solver.solver.MurdokuSolver(board, persons).checkAloneInRoom(sol);
        for (String v : violations) {
            if (!v.startsWith("Morder:") && !v.startsWith("Kein eindeutiger")) {
                System.err.println("  WARNUNG: " + v);
            }
        }

        System.out.println();
    }

    private static String truncate(String s, int maxLen) {
        if (s == null || s.length() <= maxLen) return s != null ? s : "";
        return s.substring(0, maxLen - 1) + "...";
    }
}