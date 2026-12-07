package com.murdoku.solver.model;

import java.util.*;

/**
 * Das Spielfeld: NxN-Raster mit Raeumen und Objekten.
 */
public class Board {
    private final int size;
    private final String[][] roomId;
    private final String[] objectAt;
    private final boolean[][] belegbar;

    public Board(int size) {
        this.size = size;
        this.roomId = new String[size][size];
        this.objectAt = new String[size * size];
        Arrays.fill(this.objectAt, null);
        this.belegbar = new boolean[size][size];
        for (int r = 0; r < size; r++) Arrays.fill(belegbar[r], true);
    }

    public int getSize() { return size; }
    public String getRoomId(int row, int col) {
        if (row < 0 || row >= size || col < 0 || col >= size) return null;
        return roomId[row][col];
    }
    public void setRoomId(int row, int col, String id) { roomId[row][col] = id; }
    public String getObjectAt(int row, int col) {
        if (row < 0 || row >= size || col < 0 || col >= size) return null;
        return objectAt[row * size + col];
    }
    public void setObjectAt(int row, int col, String obj) { objectAt[row * size + col] = obj; }
    /**
     * Nutzbare Position: nur wenn das Feld explizit belegbar ist UND sein Objekt
     * keine Person traegt (Nutzer-Regel: Regal, Tisch, Computer, Pflanze,
     * Strauch, Baum, Tiere, Feuer, Stein sind Sperrfelder). Die Objekt-Regel
     * wird hier erzwungen, damit auch eine falsche canBeOccupied-Angabe in
     * board.json das Raetsel nicht verfaelscht.
     */
    public boolean isBelegbar(int row, int col) {
        if (row < 0 || row >= size || col < 0 || col >= size) return false;
        String obj = objectAt[row * size + col];
        if (obj != null && BoardObject.blocksStanding(obj)) return false;
        return belegbar[row][col];
    }
    public void setBelegbar(int row, int col, boolean v) { belegbar[row][col] = v; }

    public Set<String> getRoomIds() {
        Set<String> ids = new HashSet<>();
        for (int r = 0; r < size; r++) for (int c = 0; c < size; c++)
            if (roomId[r][c] != null) ids.add(roomId[r][c]);
        return ids;
    }

    public Set<String> getObjectNames() {
        Set<String> names = new HashSet<>();
        for (String obj : objectAt) if (obj != null) names.add(obj);
        return names;
    }

    public List<int[]> getCellsInRoom(String roomId) {
        List<int[]> cells = new ArrayList<>();
        for (int r = 0; r < size; r++) for (int c = 0; c < size; c++)
            if (roomId(r, c).equals(roomId)) cells.add(new int[]{r, c});
        return cells;
    }

    public List<int[]> getCellsWithObject(String obj) {
        List<int[]> cells = new ArrayList<>();
        for (int r = 0; r < size; r++) for (int c = 0; c < size; c++)
            if (objectAt[r * size + c] != null && objectAt[r * size + c].equals(obj))
                cells.add(new int[]{r, c});
        return cells;
    }

    public List<int[]> getCellsBesideObject(String obj) {
        List<int[]> result = new ArrayList<>();
        Set<String> roomIds = new HashSet<>();
        for (int r = 0; r < size; r++) for (int c = 0; c < size; c++)
            if (objectAt[r * size + c] != null && objectAt[r * size + c].equals(obj))
                roomIds.add(roomId(r, c));
        int[] dr = {-1, 1, 0, 0}, dc = {0, 0, -1, 1};
        for (int r = 0; r < size; r++) for (int c = 0; c < size; c++)
            if (!objectAt[r * size + c].equals(obj) && roomIds.contains(roomId(r, c))) {
                for (int d = 0; d < 4; d++) {
                    int nr = r + dr[d], nc = c + dc[d];
                    if (nr >= 0 && nr < size && nc >= 0 && nc < size)
                        if (objectAt[nr * size + nc] != null && objectAt[nr * size + nc].equals(obj)) {
                            result.add(new int[]{r, c}); break;
                        }
                }
            }
        return result;
    }

    private String roomId(int r, int c) { return roomId[r][c]; }

    public boolean validate() {
        if (size < 3 || size > 9) return false;
        for (int r = 0; r < size; r++) for (int c = 0; c < size; c++)
            if (roomId[r][c] == null) return false;
        return true;
    }

    @Override public String toString() {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                String obj = objectAt[r * size + c];
                sb.append(obj != null ? String.format("%-12s", obj) : String.format("%-12s", roomId(r, c)));
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    /**
     * JSON-Ansicht des Boards fuer menschliche Pruefung/Korrektur.
     *
     * Format (das ist auch das Format, das der LLM-Parser von BoardExtractor erwartet):
     * {
     *   "rows": 6,
     *   "cols": 6,
     *   "rooms":         { "row,col": "raumName" },
     *   "objects":       { "row,col": "BoardObject-Name oder null" },
     *   "canBeOccupied": { "row,col": true/false }
     * }
     */
    public String toExampleJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"rows\": ").append(size).append(",\n");
        sb.append("  \"cols\": ").append(size).append(",\n");
        sb.append("  \"rooms\": {\n");
        appendJsonFieldMap(sb, (r, c) -> roomId[r][c]);
        sb.append("  },\n");
        sb.append("  \"objects\": {\n");
        appendJsonFieldMap(sb, (r, c) -> {
            String obj = objectAt[r * size + c];
            return obj == null ? null : BoardObject.fromString(obj).name();
        });
        sb.append("  },\n");
        sb.append("  \"canBeOccupied\": {\n");
        appendJsonFieldMap(sb, (r, c) -> String.valueOf(isBelegbar(r, c)));
        sb.append("  }\n");
        sb.append("}");
        return sb.toString();
    }

    private interface FieldValue {
        String get(int row, int col);
    }

    private void appendJsonFieldMap(StringBuilder sb, FieldValue value) {
        boolean first = true;
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                String v = value.get(r, c);
                if (v == null) continue;
                if (!first) sb.append(",\n");
                sb.append("\n    \"").append(r).append(",").append(c).append("\": \"").append(v).append("\"");
                first = false;
            }
        }
        sb.append("\n  ");
    }
}
