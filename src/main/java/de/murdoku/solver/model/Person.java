package de.murdoku.solver.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Eine Person (Verdächtige oder Opfer) mit ihren Hinweisen.
 */
public class Person {

    @JsonProperty("name")
    private String name;

    @JsonProperty("role")
    private Role role;

    /** Hinweise zu dieser Person. */
    @JsonProperty("clues")
    private List<Clue> clues;

    public Person() {}

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public List<Clue> getClues() { return clues; }
    public void setClues(List<Clue> clues) { this.clues = clues; }

    @Override
    public String toString() {
        return "Person{" +
                "name='" + name + '\'' +
                ", role=" + role +
                ", clues=" + (clues != null ? clues.size() : 0) +
                '}';
    }
}
