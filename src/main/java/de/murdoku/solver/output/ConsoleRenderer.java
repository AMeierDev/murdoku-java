package de.murdoku.solver.output;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.murdoku.solver.model.Board;
import de.murdoku.solver.model.Clue;
import de.murdoku.solver.model.Person;
import de.murdoku.solver.solver.Solution;
import de.murdoku.solver.util.Logger;

import java.util.*;

/**
 * Rendert das gelöste Raster in der Konsole.
 */
public class ConsoleRenderer {

    private static final Logger log = Logger.forClass(Logger.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Rendert eine Lösung im Terminal.
     */
    public void render(Solution solution, Board board) {
        System.out.println("\n" + "═".repeat(70));
        System.out.println("  MURDOKU-LÖSUNG");
        System.out.println("═".repeat(70));

        // Raster mit Positionen
        renderGrid(solution, board);

        // Mörder
        System.out.println("\n" + "─".repeat(70));
        System.out.printf("  🗡️  MÖRDER: %s%n", solution.getMurderer());
        System.out.println("─".repeat(70));

        // Begründung je Person
        if (solution.getReasoning() != null) {
            System.out.println("\n  Begründung:");
            for (String r : solution.getReasoning()) {
                System.out.println("    " + r);
            }
        }

        System.out.println();
    }

    /**
     * Rendert alle Lösungen.
     */
    public void renderAll(List<Solution> solutions, Board board) {
        if (solutions.isEmpty()) {
            System.err.println("\n⚠️  KEINE LÖSUNG gefunden!");
            System.err.println("   Dies deutet auf einen Lesefehler in den Bildern hin.");
            return;
        }

        if (solutions.size() > 1) {
            System.err.printf("\n⚠️  %d Lösungen gefunden! Möglicher Lesefehler.%n", solutions.size());
            System.err.println("   Bitte überprüfe die extrahierten Daten.");
        }

        for (int i = 0; i < solutions.size(); i++) {
            if (solutions.size() > 1) {
                System.out.printf("\n%sLösung %d:%n", "─".repeat(70), i + 1);
            }
            render(solutions.get(i), board);
        }
    }

    /**
     * Rendert das Raster mit Person-Positionen.
     */
    private void renderGrid(Solution solution, Board board) {
        int cellWidth = 8;
        String header = "  ";
        for (int c = 0; c < board.getCols(); c++) {
            header += String.format("%" + cellWidth + "d", c);
        }
        System.out.println(header);

        Map<String, Solution.Position> positions = solution.getPositions();

        for (int r = 0; r < board.getRows(); r++) {
            StringBuilder line = new StringBuilder(String.format(" %2d ", r));
            for (int c = 0; c < board.getCols(); c++) {
                String key = r + "," + c;
                Solution.Position pos = null;

                // Finde Person an dieser Position
                for (Map.Entry<String, Solution.Position> e : positions.entrySet()) {
                    if (e.getValue().getRow() == r && e.getValue().getCol() == c) {
                        pos = e.getValue();
                        break;
                    }
                }

                String room = board.getRoom(r, c);
                String obj = board.getObject(r, c);
                boolean occupiable = board.isOccupiable(r, c);

                if (pos != null) {
                    // Finde Personennamen für diese Position
                    String name = "";
                    for (Map.Entry<String, Solution.Position> e : positions.entrySet()) {
                        if (e.getValue().getRow() == r && e.getValue().getCol() == c) {
                            name = e.getKey();
                            break;
                        }
                    }
                    line.append(String.format("%" + cellWidth + "s", "[" + name.substring(0, Math.min(3, name.length())) + "]"));
                } else if (obj != null && !occupiable) {
                    // Nicht-belegbares Objekt
                    String icon = getObjIcon(obj);
                    line.append(String.format("%" + cellWidth + "s", icon));
                } else if (room.equals("UNBEKANNT")) {
                    line.append(String.format("%" + cellWidth + "s", "?"));
                } else {
                    // Leeres Feld im Raum
                    String roomShort = room.length() > 3 ? room.substring(0, 3) : room;
                    line.append(String.format("%" + cellWidth + "s", roomShort));
                }
            }
            System.out.println(line);
        }

        // Legende
        System.out.println("\n  Legende:");
        System.out.println("    [A..] = Person (Abkürzung)");
        System.out.println("    📦     = Nicht-belegbares Objekt");
        System.out.println("    EMP    = Raumname (gekürzt)");
    }

    private String getObjIcon(String obj) {
        String lower = obj.toLowerCase();
        if (lower.contains("stuhl")) return "🪑";
        if (lower.contains("sofa")) return "🛋️";
        if (lower.contains("auto")) return "🚗";
        if (lower.contains("regal")) return "📚";
        if (lower.contains("öl") || lower.contains("oil")) return "💧";
        if (lower.contains("musik")) return "🎵";
        return "·";
    }

    /**
     * Rendert die extrahierten Daten zur Kontrolle vor dem Lösen.
     */
    public void renderExtracted(Board board, List<Person> persons) {
        System.out.println("\n" + "═".repeat(70));
        System.out.println("  EXSTRAHIERTE DATEN (zur Kontrolle!)");
        System.out.println("═".repeat(70));

        // Raster-Übersicht
        System.out.printf("%n  Raster: %d×%d%n", board.getRows(), board.getCols());
        System.out.println("  Räume: " + new HashSet<>(board.getRooms().values()));
        System.out.println("  Objekte:");
        for (Map.Entry<String, String> e : board.getObjects().entrySet()) {
            if (e.getValue() != null) {
                System.out.printf("    %s → %s%n", e.getKey(), e.getValue());
            }
        }

        // Personen-Hinweise
        System.out.println("\n  Personen & Hinweise:");
        for (Person p : persons) {
            System.out.printf("%n  👤 %s (%s):%n", p.getName(), p.getRole());
            if (p.getClues() != null) {
                for (Clue c : p.getClues()) {
                    String typeStr = c.getType().name();
                    String detail = "";
                    if (c.getObject() != null) detail += " obj=" + c.getObject();
                    if (c.getRoom() != null) detail += " room=" + c.getRoom();
                    if (c.getTargetPerson() != null) detail += " target=" + c.getTargetPerson();
                    System.out.printf("    [%-15s] %s%s%n", typeStr, c.getOriginalText(), detail);
                }
            }
        }

        System.out.println("\n" + "─".repeat(70));
        System.out.println("  ⚠️  Bitte überprüfe die Daten vor dem Lösen!");
        System.out.println("  Bei Fehlern: Manuell korrigieren und 'solve' erneut starten.");
        System.out.println("─".repeat(70) + "\n");
    }
}
