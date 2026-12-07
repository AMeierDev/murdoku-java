package com.murdoku.solver.model;

import java.util.*;

/**
 * Ein einzelner Hinweis als Constraint.
 */
public class Clue {
    private final String personName;
    private final ClueType type;
    private String targetRoomId;
    private String targetObject;
    private String targetPerson;
    private int offset;
    private int direction;
    private List<Clue> subClues;
    private String originalText;

    public Clue(String personName, ClueType type) {
        this.personName = Objects.requireNonNull(personName);
        this.type = Objects.requireNonNull(type);
        this.targetRoomId = null; this.targetObject = null; this.targetPerson = null;
        this.offset = 0; this.direction = -1;
        this.subClues = Collections.emptyList(); this.originalText = "";
    }

    public static Clue inRoom(String personName, String roomId) {
        return new Clue(personName, ClueType.IN_ROOM).setTargetRoomId(roomId);
    }
    public static Clue notInRoom(String personName, String roomId) {
        return new Clue(personName, ClueType.NOT_IN_ROOM).setTargetRoomId(roomId);
    }
    public static Clue onObject(String personName, String obj) {
        return new Clue(personName, ClueType.ON_OBJECT).setTargetObject(obj);
    }
    public static Clue besideObject(String personName, String obj) {
        return new Clue(personName, ClueType.BESIDE_OBJECT).setTargetObject(obj);
    }
    public static Clue sameRoomAs(String personName, String targetPerson) {
        return new Clue(personName, ClueType.SAME_ROOM_AS).setTargetPerson(targetPerson);
    }
    public static Clue aloneInRoom(String personName) {
        return new Clue(personName, ClueType.ALONE_IN_ROOM);
    }
    public static Clue rowRelation(String personName, String referencePerson, int offset, int direction) {
        return new Clue(personName, ClueType.ROW_RELATION).setTargetPerson(referencePerson).setOffset(offset).setDirection(direction);
    }
    public static Clue columnRelation(String personName, String referencePerson, int offset, int direction) {
        return new Clue(personName, ClueType.COLUMN_RELATION).setTargetPerson(referencePerson).setOffset(offset).setDirection(direction);
    }
    public static Clue plusRelation(String personName, String referencePerson, int offset, int direction) {
        return new Clue(personName, ClueType.PLUS_RELATION).setTargetPerson(referencePerson).setOffset(offset).setDirection(direction);
    }
    public static Clue minusRelation(String personName, String referencePerson, int offset, int direction) {
        return new Clue(personName, ClueType.MINUS_RELATION).setTargetPerson(referencePerson).setOffset(offset).setDirection(direction);
    }
    public static Clue andClue(String personName, List<Clue> subClues) {
        return new Clue(personName, ClueType.AND).setSubClues(subClues);
    }
    public static Clue orClue(String personName, List<Clue> subClues) {
        return new Clue(personName, ClueType.OR).setSubClues(subClues);
    }
    public static Clue notClue(String personName, List<Clue> subClues) {
        return new Clue(personName, ClueType.NOT).setSubClues(subClues);
    }
    public static Clue unknown(String personName, String text) {
        return new Clue(personName, ClueType.UNKNOWN).setOriginalText(text);
    }

    private Clue setTargetRoomId(String id) { this.targetRoomId = id; return this; }
    private Clue setTargetObject(String obj) { this.targetObject = obj; return this; }
    private Clue setTargetPerson(String p) { this.targetPerson = p; return this; }
    private Clue setOffset(int o) { this.offset = o; return this; }
    private Clue setDirection(int d) { this.direction = d; return this; }
    private Clue setSubClues(List<Clue> s) { this.subClues = new ArrayList<>(s); return this; }
    private Clue setOriginalText(String text) { this.originalText = text; return this; }

    @com.fasterxml.jackson.annotation.JsonProperty("personName")
    public String getPersonName() { return personName; }

    @com.fasterxml.jackson.annotation.JsonProperty("type")
    public ClueType getType() { return type; }

    @com.fasterxml.jackson.annotation.JsonProperty("targetRoomId")
    public String getTargetRoomId() { return targetRoomId; }

    @com.fasterxml.jackson.annotation.JsonProperty("targetObject")
    public String getTargetObject() { return targetObject; }

    @com.fasterxml.jackson.annotation.JsonProperty("targetPerson")
    public String getTargetPerson() { return targetPerson; }

    @com.fasterxml.jackson.annotation.JsonProperty("offset")
    public int getOffset() { return offset; }

    @com.fasterxml.jackson.annotation.JsonProperty("direction")
    public int getDirection() { return direction; }

    @com.fasterxml.jackson.annotation.JsonProperty("subClues")
    public List<Clue> getSubClues() { return subClues; }

    @com.fasterxml.jackson.annotation.JsonProperty("originalText")
    public String getOriginalText() { return originalText; }

    public boolean isValid(Board board) {
        if (type == ClueType.UNKNOWN) return true;
        switch (type) {
            case IN_ROOM: case NOT_IN_ROOM:
                return targetRoomId != null && board.getRoomIds().contains(targetRoomId);
            case ON_OBJECT: case BESIDE_OBJECT:
                return targetObject != null && board.getObjectNames().contains(targetObject);
            case SAME_ROOM_AS: case ROW_RELATION: case COLUMN_RELATION: case PLUS_RELATION: case MINUS_RELATION:
                return targetPerson != null;
            case ALONE_IN_ROOM: return true;
            case AND: case OR: return !subClues.isEmpty();
            default: return false;
        }
    }

    @Override public String toString() {
        StringBuilder sb = new StringBuilder(personName).append(" ");
        switch (type) {
            case IN_ROOM -> sb.append("IN_ROOM ").append(targetRoomId);
            case NOT_IN_ROOM -> sb.append("NOT_IN_ROOM ").append(targetRoomId);
            case ON_OBJECT -> sb.append("ON_OBJECT ").append(targetObject);
            case BESIDE_OBJECT -> sb.append("BESIDE_OBJECT ").append(targetObject);
            case SAME_ROOM_AS -> sb.append("SAME_ROOM_AS ").append(targetPerson);
            case ALONE_IN_ROOM -> sb.append("ALONE_IN_ROOM");
            case ROW_RELATION -> sb.append("ROW_RELATION ").append(offset).append(" dir=").append(direction).append(" ref=").append(targetPerson);
            case COLUMN_RELATION -> sb.append("COLUMN_RELATION ").append(offset).append(" dir=").append(direction).append(" ref=").append(targetPerson);
            case PLUS_RELATION -> sb.append("PLUS_RELATION ").append(offset).append(" dir=").append(direction).append(" ref=").append(targetPerson);
            case MINUS_RELATION -> sb.append("MINUS_RELATION ").append(offset).append(" dir=").append(direction).append(" ref=").append(targetPerson);
            case AND -> sb.append("AND [").append(subClues).append("]");
            case OR -> sb.append("OR [").append(subClues).append("]");
            case NOT -> sb.append("NOT [").append(subClues).append("]");
            case UNKNOWN -> sb.append("UNKNOWN: ").append(originalText);
        }
        return sb.toString();
    }

    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Clue clue)) return false;
        return personName.equals(clue.personName) && type == clue.type
                && Objects.equals(targetRoomId, clue.targetRoomId)
                && Objects.equals(targetObject, clue.targetObject)
                && Objects.equals(targetPerson, clue.targetPerson);
    }

    @Override public int hashCode() {
        return Objects.hash(personName, type, targetRoomId, targetObject, targetPerson);
    }
}
