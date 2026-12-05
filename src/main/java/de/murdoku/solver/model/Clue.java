package de.murdoku.solver.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Ein Constraint aus den Personen-Hinweisen.
 */
public class Clue {

    /** Constraint-Typ (feste Enum). */
    @JsonProperty("type")
    private ClueType type;

    /** Name der betroffenen Person. */
    @JsonProperty("personName")
    private String personName;

    /** Zweite Person (für SAME_ROOM_AS, ROW_RELATION, COLUMN_RELATION). */
    @JsonProperty("targetPerson")
    private String targetPerson;

    /** Raum-ID (für IN_ROOM, NOT_IN_ROOM, ALONE_IN_ROOM). */
    @JsonProperty("room")
    private String room;

    /** Objektname (für ON_OBJECT, BESIDE_OBJECT). */
    @JsonProperty("object")
    private String object;

    /** Richtung (für BESIDE_OBJECT: links/rechts/oben/unten). */
    @JsonProperty("direction")
    private Direction direction;

    /** Untergeordnete Constraints (für AND, OR, NOT). */
    @JsonProperty("children")
    private List<Clue> children;

    /** Originaltext aus dem Bild – wird IMMER gespeichert! */
    @JsonProperty("originalText")
    private String originalText;

    public Clue() {}

    // --- Getters / Setters ---

    public ClueType getType() { return type; }
    public void setType(ClueType type) { this.type = type; }

    public String getPersonName() { return personName; }
    public void setPersonName(String personName) { this.personName = personName; }

    public String getTargetPerson() { return targetPerson; }
    public void setTargetPerson(String targetPerson) { this.targetPerson = targetPerson; }

    public String getRoom() { return room; }
    public void setRoom(String room) { this.room = room; }

    public String getObject() { return object; }
    public void setObject(String object) { this.object = object; }

    public Direction getDirection() { return direction; }
    public void setDirection(Direction direction) { this.direction = direction; }

    public List<Clue> getChildren() { return children; }
    public void setChildren(List<Clue> children) { this.children = children; }

    public String getOriginalText() { return originalText; }
    public void setOriginalText(String originalText) { this.originalText = originalText; }

    @Override
    public String toString() {
        return "Clue{" +
                "type=" + type +
                ", person='" + personName + '\'' +
                (targetPerson != null ? ", target='" + targetPerson + '\'' : "") +
                (room != null ? ", room='" + room + '\'' : "") +
                (object != null ? ", object='" + object + '\'' : "") +
                (direction != null ? ", dir=" + direction : "") +
                (children != null ? ", children=" + children.size() : "") +
                ", originalText=\"" + originalText + '\"' +
                '}';
    }
}
