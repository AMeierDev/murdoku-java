package com.murdoku.solver.model;

import java.util.Locale;

/**
 * Objects that can appear on a Murdoku board cell.
 *
 * <p>The enum constant name is the canonical key used in JSON serialization
 * (see {@link Board#toExampleJson()}). The {@code display} field holds the
 * German label shown in the UI / logs.</p>
 *
 * <p>Nutzer-Regel (allgemeine Spielregel): Auf folgenden Objekt-Typen kann
 * NIE eine Person stehen: Regal, Tisch, Computer, Pflanze, Strauch, Baum,
 * Tiere, Feuer, Stein, Kerze, Blumentopf, Uhr, Gemaelde. Diese Objekte sind
 * {@code occupiable = false} und
 * werden von {@link Board#isBelegbar(int, int)} als Sperrfeld erzwungen –
 * unabhaengig davon, was board.json / die Extraktion fuer canBeOccupied
 * meldet. Unbekannte Objekte ({@link #UNBEKANNT}) blockieren nicht, damit
 * ein neuer Objekt-Typ das Raetsel nicht faelschlich unloesbar macht.</p>
 */
public enum BoardObject {
    NONE("Kein Objekt", true),
    REGAL("Regal", false),
    PFLANZE("Pflanze", false),
    STUHL("Stuhl", true, "Sessel,Chair"),
    TISCH("Tisch", false),
    TEPPICH("Teppich", true),
    SOFA("Sofa", true, "Couch"),
    BUCH("Buch", true),
    KERZE("Kerze", false),
    BLUMENTOPF("Blumentopf", false),
    UHR("Uhr", false),
    GEMAELDE("Gemaelde", false),
    TEPPICH_KLEIN("Teppich (klein)", true),
    // Neue Typen (Nutzer-Regel: blockieren)
    COMPUTER("Computer", false),
    STRAUCH("Strauch", false),
    BAUM("Baum", false),
    TIERE("Tiere", false),
    FEUER("Feuer", false),
    STEIN("Stein", false),
    UNBEKANNT("Unbekannt", true);

    private final String display;
    private final boolean occupiable;
    private final String synonyms;

    BoardObject(String display, boolean occupiable) {
        this(display, occupiable, "");
    }

    BoardObject(String display, boolean occupiable, String synonyms) {
        this.display = display;
        this.occupiable = occupiable;
        this.synonyms = synonyms;
    }

    /** Kommagetrennte alternative Bezeichner (LLM-Varianten), z.B. "Sessel". */
    public String getSynonyms() {
        return synonyms;
    }

    public String getDisplay() {
        return display;
    }

    /**
     * @return true, wenn eine Person auf diesem Objekt stehen kann.
     *         false = Sperrfeld (Regel: Regal, Tisch, Computer, Pflanze,
     *         Strauch, Baum, Tiere, Feuer, Stein).
     */
    public boolean isOccupiable() {
        return occupiable;
    }

    /**
     * Robust lookup from JSON string or display name (case-insensitive, ignores umlauts).
     *
     * @param raw value as delivered by LLM / JSON
     * @return matching enum constant, or {@link #UNBEKANNT} if unknown
     */
    public static BoardObject fromString(String raw) {
        if (raw == null || raw.isBlank()) return NONE;
        String normalized = normalize(raw);
        for (BoardObject obj : values()) {
            if (obj == UNBEKANNT) continue;
            String key = normalize(obj.name());
            String disp = normalize(obj.display);
            if (key.equals(normalized) || disp.equals(normalized)) {
                return obj;
            }
            for (String syn : obj.getSynonyms().split(",")) {
                if (!syn.isBlank() && normalize(syn).equals(normalized)) {
                    return obj;
                }
            }
        }
        // Fuzzy-Fallback: LLM schreibt z.B. "Buecherregal", "Pflaenzli",
        // "Buecherregal (klein)". Nur wenn genau EIN Enum-Kandidaten-Treffer
        // existiert, wird gemappt - Mehrdeutigkeit bleibt UNBEKANNT.
        BoardObject fuzzy = null;
        for (BoardObject obj : values()) {
            if (obj == UNBEKANNT) continue;
            if (normalized.contains(normalize(obj.name()))
                    || normalize(obj.name()).contains(normalized)
                    || normalized.contains(normalize(obj.display))
                    || normalize(obj.display).contains(normalized)) {
                if (fuzzy != null && fuzzy != obj) return UNBEKANNT; // mehrdeutig
                fuzzy = obj;
            }
        }
        return fuzzy != null ? fuzzy : UNBEKANNT;
    }

    private static String normalize(String s) {
        return s.trim()
                .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z]", "");
    }

    /**
     * @return true, wenn der Objekt-Name (aus board.json / LLM-Extraktion) ein
     *         blockierendes Objekt ist (d.h. eine Person darf NICHT darauf stehen).
     */
    public static boolean blocksStanding(String objectName) {
        return !fromString(objectName).isOccupiable();
    }
}