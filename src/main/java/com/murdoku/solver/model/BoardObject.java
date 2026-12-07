package com.murdoku.solver.model;

import java.util.Locale;

/**
 * Objects that can appear on a Murdoku board cell.
 *
 * <p>The enum constant name is the canonical key used in JSON serialization
 * (see {@link Board#toExampleJson()}). The {@code display} field holds the
 * German label shown in the UI / logs.</p>
 */
public enum BoardObject {
    NONE("Kein Objekt"),
    REGAL("Regal"),
    PFLANZE("Pflanze"),
    STUHL("Stuhl"),
    TISCH("Tisch"),
    TEPPICH("Teppich"),
    SOFA("Sofa"),
    BUCH("Buch"),
    KERZE("Kerze"),
    BLUMENTOPF("Blumentopf"),
    UHR("Uhr"),
    GEMAELDE("Gemaelde"),
    TEPPICH_KLEIN("Teppich (klein)"),
    UNSICHTBAR("Unsichtbar"),
    UNBEKANNT("Unbekannt");

    private final String display;

    BoardObject(String display) {
        this.display = display;
    }

    public String getDisplay() {
        return display;
    }

    /**
     * Robust lookup from JSON string or display name (case-insensitive, ignores umlauts).
     *
     * @param raw value as delivered by LLM / JSON
     * @return matching enum constant, or {@link #UNBEKANNT} if unknown
     */
    public static BoardObject fromString(String raw) {
        if (raw == null || raw.isBlank()) return NONE;
        String normalized = raw.trim()
                .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z]", "");
        for (BoardObject obj : values()) {
            String key = obj.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
            String disp = obj.display.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
            if (key.equals(normalized) || disp.equals(normalized)) {
                return obj;
            }
        }
        return UNBEKANNT;
    }
}