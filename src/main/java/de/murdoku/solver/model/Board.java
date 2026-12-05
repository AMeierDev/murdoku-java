package de.murdoku.solver.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;

/**
 * Repräsentiert das Murdoku-Raster (Tatort-Bild).
 */
public class Board {

    @JsonProperty("rows")
    private int rows;

    @JsonProperty("cols")
    private int cols;

    /** "row,col" -> Raumname, z. B. "0,0" -> "EMPFANG" */
    @JsonProperty("rooms")
    private Map<String, String> rooms;

    /** "row,col" -> Objektname oder null, z. B. "2,3" -> "Regal" */
    @JsonProperty("objects")
    private Map<String, String> objects;

    /** "row,col" -> kann belegt werden? */
    @JsonProperty("canBeOccupied")
    private Map<String, Boolean> canBeOccupied;

    public Board() {}

    public int getRows() { return rows; }
    public void setRows(int rows) { this.rows = rows; }

    public int getCols() { return cols; }
    public void setCols(int cols) { this.cols = cols; }

    public Map<String, String> getRooms() { return rooms; }
    public void setRooms(Map<String, String> rooms) { this.rooms = rooms; }

    public Map<String, String> getObjects() { return objects; }
    public void setObjects(Map<String, String> objects) { this.objects = objects; }

    public Map<String, Boolean> getCanBeOccupied() { return canBeOccupied; }
    public void setCanBeOccupied(Map<String, Boolean> canBeOccupied) { this.canBeOccupied = canBeOccupied; }

    /** Prüft, ob ein Feld belegtbar ist. */
    public boolean isOccupiable(int row, int col) {
        String key = row + "," + col;
        if (canBeOccupied != null && canBeOccupied.containsKey(key)) {
            return canBeOccupied.get(key);
        }
        // Default: belegbar, wenn kein Objekt das Feld blockiert
        return objects == null || !objects.containsKey(key) || isFurniture(objects.get(key));
    }

    /** Gibt den Raumnamen für ein Feld zurück. */
    public String getRoom(int row, int col) {
        if (rooms != null && rooms.containsKey(row + "," + col)) {
            return rooms.get(row + "," + col);
        }
        return "UNBEKANNT";
    }

    /** Gibt das Objekt für ein Feld zurück. */
    public String getObject(int row, int col) {
        if (objects != null && objects.containsKey(row + "," + col)) {
            return objects.get(row + "," + col);
        }
        return null;
    }

    private boolean isFurniture(String objectName) {
        // Möbel, die Personen betreten können: Stuhl, Sofa, Auto
        String lower = (objectName != null) ? objectName.toLowerCase() : "";
        return lower.contains("stuhl") || lower.contains("sofa") || lower.contains("auto");
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                String room = getRoom(r, c);
                String obj = getObject(r, c);
                boolean occ = isOccupiable(r, c);
                sb.append(String.format("[%s %s %s]", room, obj != null ? "📦" : "·", occ ? "✓" : "✗"));
            }
            sb.append("\n");
        }
        return sb.toString();
    }
}
