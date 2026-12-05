package de.murdoku.solver.solver;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/**
 * Eine vollständige Lösung des Murdoku-Rätsels.
 */
public class Solution {

    /** Person -> Position (row,col) */
    @JsonProperty("positions")
    private Map<String, Position> positions;

    /** Name des Mörders */
    @JsonProperty("murderer")
    private String murderer;

    /** Begründung je Person: "Person X ist an Position R,C weil..." */
    @JsonProperty("reasoning")
    private List<String> reasoning;

    public Solution() {}

    public Map<String, Position> getPositions() { return positions; }
    public void setPositions(Map<String, Position> positions) { this.positions = positions; }

    public String getMurderer() { return murderer; }
    public void setMurderer(String murderer) { this.murderer = murderer; }

    public List<String> getReasoning() { return reasoning; }
    public void setReasoning(List<String> reasoning) { this.reasoning = reasoning; }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== Lösung ===\n");
        for (Map.Entry<String, Position> e : positions.entrySet()) {
            sb.append(String.format("  %-10s → (%d,%d) [%s]\n",
                    e.getKey(), e.getValue().row, e.getValue().col,
                    e.getValue().room));
        }
        sb.append(String.format("\nMörder: %s\n", murderer));
        for (String r : reasoning) {
            sb.append("  • ").append(r).append('\n');
        }
        return sb.toString();
    }

    public static class Position {
        @JsonProperty("row")
        private int row;
        @JsonProperty("col")
        private int col;
        @JsonProperty("room")
        private String room;

        public Position() {}

        public Position(int row, int col, String room) {
            this.row = row;
            this.col = col;
            this.room = room;
        }

        public int getRow() { return row; }
        public void setRow(int row) { this.row = row; }
        public int getCol() { return col; }
        public void setCol(int col) { this.col = col; }
        public String getRoom() { return room; }
        public void setRoom(String room) { this.room = room; }

        @Override
        public String toString() {
            return "(" + row + "," + col + ") [" + room + "]";
        }
    }
}
