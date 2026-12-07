package com.murdoku.solver.model;

import java.util.*;

/**
 * Eine Person im Murdoku-Raetsel (Verdaechtiger oder Opfer).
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

    public String getName() { return name; }
    public boolean isVictim() { return isVictim; }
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
