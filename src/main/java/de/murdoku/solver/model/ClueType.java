package de.murdoku.solver.model;

/**
 * Feste Constraint-Typen. Nicht abbildbare Hinweise werden als UNKNOWN markiert
 * und explizit gemeldet – niemals stillschweigend ignoriert.
 */
public enum ClueType {
    /** Person X ist in Raum R */
    IN_ROOM,

    /** Person X ist NICHT in Raum R */
    NOT_IN_ROOM,

    /** Person X steht auf Objekt O (z. B. "in einem Auto") */
    ON_OBJECT,

    /** Person X ist neben Objekt O (adjacent + gleicher Raum) */
    BESIDE_OBJECT,

    /** Person X und Y sind im selben Raum */
    SAME_ROOM_AS,

    /** Person X ist der Einzige in ihrem Raum (keine andere Person dort) */
    ALONE_IN_ROOM,

    /** Zeilenbeziehung: "X ist n Felder links/rechts von Y" */
    ROW_RELATION,

    /** Spaltenbeziehung: "X ist n Felder oben/unten von Y" */
    COLUMN_RELATION,

    /** Logisches UND: alle Kinder müssen gelten */
    AND,

    /** Logisches ODER: mindestens ein Kind muss gelten */
    OR,

    /** Negation: das Kind darf nicht gelten */
    NOT,

    /** Nicht abbildbar – explizit melden! */
    UNKNOWN
}
