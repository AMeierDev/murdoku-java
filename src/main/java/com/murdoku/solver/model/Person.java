package com.murdoku.solver.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.*;

/**
 * Eine Person im Murdoku-Raetsel (Verdaechtiger oder Opfer).
 *
 * <p>JSON-Form (fuer clues.json, geschrieben von ExtractCommand, gelesen von
 * ValidationService/CluesExtractor):
 * <pre>{
 *   "persons": [
 *     { "name": "Ada", "isVictim": false,
 *       "clues": [ { "personName": "Ada", "type": "BESIDE_OBJECT", "targetObject": "Pflanze" }, ... ] }
 *   ]
 * }</pre>
 * Jackson serialisiert die Getter; die Read-Seite akzeptiert "name" oder
 * "personName" pro Clue.</p>
 */
public class Person {
    private final String name;
    private final boolean isVictim;
    private final List<Clue> clues;

    public Person(String name, boolean isVictim) {
        this.name = Objects.requireNonNull(name);
        this.isVictim = isVictim;
        this.clues = new ArrayList<>();
    }

    @JsonProperty("name")
    public String getName() { return name; }

    @JsonProperty("isVictim")
    public boolean isVictim() { return isVictim; }

    @JsonProperty("clues")
    public List<Clue> getClues() { return clues; }

    public void addClue(Clue clue) {
        if (clue != null && !clue.getPersonName().equals(name))
            throw new IllegalArgumentException("Clue person mismatch: " + clue.getPersonName());
        this.clues.add(clue);
    }

    public List<Clue> getUnknownClues() {
        return clues.stream().filter(c -> c.getType() == ClueType.UNKNOWN).toList();
    }

    @Override public String toString() {
        return name + (isVictim ? " (Opfer)" : "") + " [" + clues.size() + " Hinweise]";
    }

    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Person p)) return false;
        return name.equals(p.name);
    }

    @Override public int hashCode() { return Objects.hash(name); }
}