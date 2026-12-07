package com.murdoku.solver.model;

import java.util.List;

/**
 * Objekt-Namen, wie das LLM sie typischerweise liefert, auf kanonische
 * {@link BoardObject}-Typen normalisiert.
 *
 * <p>Warum noetig: Das Board-Extraktions-LLM nennt Objekte oft mit eigenen
 * Bezeichnern ("Bücherregal", "Sessel", "Pflanzentopf" ...), die nicht
 * 1:1 mit den Enum-Namen uebereinstimmen. {@link BoardObject#UNBEKANNT}
 * blockiert als Objekt nicht (unbekannte Typen sind belegbar), verbirgt
 * aber die Objekt-Semantik vor Solver und Validierung.</p>
 *
 * <p>Strategy: erst exakter Match (BoardObject.fromString), dann
 * Schluesselwort-Zuordnung. Mehrdeutige Namen bleiben bewusst UNBEKANNT.</p>
 */
public final class ObjectNameNormalizer {

    private ObjectNameNormalizer() {}

    /**
     * Normalisiert einen LLM-Objektnamen auf den kanonischen Enum-Namen
     * (z.B. "Bücherregal" -> "REGAL"). Unbekannte Namen bleiben
     * "UNBEKANNT" (BoardObject.fromString-Verhalten).
     *
     * @return kanonischer Enum-Name, niemals null
     */
    public static String normalize(String rawName) {
        BoardObject exact = BoardObject.fromString(rawName);
        if (exact != BoardObject.UNBEKANNT) return exact.name();

        if (rawName == null || rawName.isBlank()) return BoardObject.NONE.name();
        String n = rawName.trim().toLowerCase(java.util.Locale.ROOT)
                .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue")
                .replace("ß", "ss");

        // Schluesselwort-Regeln, spezfischster zuerst. Bewusst nur eindeutige
        // Zuordnungen; was hier nicht reinpasst, bleibt UNBEKANNT (belegbar).
        if (contains(n, "regal", "buecherregal", "bibliothek", "buecher")) return BoardObject.REGAL.name();
        if (contains(n, "pflanze", "pflanzentopf", "blume", "blumentopf", "kraeuter", "kraeuterkraeuterchen")) return BoardObject.PFLANZE.name();
        if (contains(n, "strauch", "hecke", "busch")) return BoardObject.STRAUCH.name();
        if (contains(n, "baum")) return BoardObject.BAUM.name();
        if (contains(n, "tier", "hund", "katze", "vogel", "hamster")) return BoardObject.TIERE.name();
        if (contains(n, "feuer", "kamin", "offen")) return BoardObject.FEUER.name();
        if (contains(n, "stein", "felsen")) return BoardObject.STEIN.name();
        if (contains(n, "computer", "laptop", "monitor", "bildschirm")) return BoardObject.COMPUTER.name();
        if (contains(n, "tisch")) return BoardObject.TISCH.name();
        if (contains(n, "sess", "sessel", "stuhl", "chair")) return BoardObject.STUHL.name();
        if (contains(n, "sofa", "couch")) return BoardObject.SOFA.name();
        if (contains(n, "teppich", "teppich")) return BoardObject.TEPPICH.name();
        if (contains(n, "buch")) return BoardObject.BUCH.name();
        if (contains(n, "kerze", "licht", "lampe")) return BoardObject.KERZE.name();
        if (contains(n, "uhr")) return BoardObject.UHR.name();
        if (contains(n, "gemaelde", "bild", "poster")) return BoardObject.GEMAELDE.name();

        return BoardObject.UNBEKANNT.name();
    }

    /** List-Variante fuer Validierungs-/Debug-Ausgaben. */
    public static List<String> normalizeAll(List<String> names) {
        return names.stream().map(ObjectNameNormalizer::normalize).toList();
    }

    private static boolean contains(String normalized, String... keywords) {
        for (String kw : keywords) {
            if (normalized.contains(kw)) return true;
        }
        return false;
    }
}