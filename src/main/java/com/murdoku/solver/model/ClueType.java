package com.murdoku.solver.model;

/**
 * Typ einer Hinweis-Constraint.
 */
public enum ClueType {
    IN_ROOM, NOT_IN_ROOM, ON_OBJECT, BESIDE_OBJECT, SAME_ROOM_AS, ALONE_IN_ROOM,
    ROW_RELATION, COLUMN_RELATION, PLUS_RELATION, MINUS_RELATION,
    AND, OR, NOT, UNKNOWN;

    public boolean isUnary() {
        return this == IN_ROOM || this == NOT_IN_ROOM || this == ON_OBJECT
                || this == ALONE_IN_ROOM || this == UNKNOWN;
    }

    public boolean isBinary() {
        return this == SAME_ROOM_AS || this == BESIDE_OBJECT
                || this == ROW_RELATION || this == COLUMN_RELATION
                || this == PLUS_RELATION || this == MINUS_RELATION;
    }

    public boolean isLogical() {
        return this == AND || this == OR || this == NOT;
    }
}
