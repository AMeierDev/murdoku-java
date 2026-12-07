package com.murdoku.solver.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.murdoku.solver.model.Board;
import com.murdoku.solver.model.Clue;
import com.murdoku.solver.model.Person;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Validiert extrahierte JSON-Daten gegen das Board-Schema.
 * Bei Fehlern wird das LLM mit Fehlermeldung erneut befragt (max 3 Versuche).
 */
public class ValidationService {
    private final ObjectMapper mapper = new ObjectMapper();

    /** Validiert board.json und gibt eine Liste von Fehlern zurueck. */
    public List<String> validateBoard(Board board) {
        List<String> errors = new ArrayList<>();
        if (board.getSize() < 3 || board.getSize() > 9) {
            errors.add("Rastergroesse " + board.getSize() + " ist ungueltig (muss 3-9 sein).");
        }

        Set<String> allRooms = new HashSet<>();
        for (int r = 0; r < board.getSize(); r++) {
            for (int c = 0; c < board.getSize(); c++) {
                String roomId = board.getRoomId(r, c);
                if (roomId == null) {
                    errors.add("Feld (" + r + "," + c + ") hat keinen Raumnamen.");
                } else {
                    allRooms.add(roomId);
                }
            }
        }

        if (errors.isEmpty()) {
            for (String room : allRooms) {
                int count = 0;
                for (int r = 0; r < board.getSize(); r++)
                    for (int c = 0; c < board.getSize(); c++)
                        if (board.getRoomId(r, c).equals(room)) count++;
                if (count == 0) errors.add("Raum '" + room + "' hat keine belegten Felder.");
            }
        }

        return errors;
    }

    /** Validiert clues.json und gibt eine Liste von Fehlern zurueck. */
    public List<String> validateClues(List<Person> persons, Board board) {
        List<String> errors = new ArrayList<>();
        if (persons.isEmpty()) {
            errors.add("Keine Personen extrahiert.");
            return errors;
        }

        for (Person p : persons) {
            if (p.getClues().isEmpty()) {
                errors.add("Person '" + p.getName() + "' hat keine Hinweise.");
            }
            for (Clue clue : p.getClues()) {
                if (!clue.isValid(board)) {
                    errors.add("Ungueltiger Hinweis fuer '" + p.getName() + "': " + clue);
                }
            }
        }

        Set<String> names = new HashSet<>();
        for (Person p : persons) {
            if (!names.add(p.getName())) {
                errors.add("Doppelter Name: '" + p.getName() + "'");
            }
        }

        return errors;
    }

    /** Parst board.json von einer Datei. */
    public Board parseBoardFile(Path file) throws IOException {
        String json = Files.readString(file);
        JsonNode root = mapper.readTree(json);
        int rows = root.path("rows").asInt(0);
        if (rows == 0) throw new IOException("Keine 'rows' in board.json gefunden.");

        Board board = new Board(rows);
        JsonNode rooms = root.path("rooms");
        JsonNode objects = root.path("objects");
        JsonNode canBeOccupied = root.path("canBeOccupied");

        for (JsonNode entry : rooms) {
            String key = entry.get(0).asText();
            int[] pos = parseRowCol(key);
            if (pos != null && pos.length == 2) {
                board.setRoomId(pos[0], pos[1], entry.get(1).asText());
            }
        }

        for (JsonNode entry : objects) {
            String key = entry.get(0).asText();
            int[] pos = parseRowCol(key);
            if (pos != null && pos.length == 2) {
                JsonNode val = entry.get(1);
                board.setObjectAt(pos[0], pos[1], val.isNull() ? null : val.asText());
            }
        }

        for (JsonNode entry : canBeOccupied) {
            String key = entry.get(0).asText();
            int[] pos = parseRowCol(key);
            if (pos != null && pos.length == 2) {
                board.setBelegbar(pos[0], pos[1], entry.get(1).asBoolean(true));
            }
        }

        return board;
    }

    /** Parst clues.json von einer Datei. */
    public List<Person> parseCluesFile(Path file) throws IOException {
        String json = Files.readString(file);
        JsonNode root = mapper.readTree(json);
        JsonNode personsNode = root.path("persons");
        if (!personsNode.isArray()) throw new IOException("Keine 'persons' in clues.json gefunden.");

        List<Person> persons = new ArrayList<>();
        for (JsonNode personNode : personsNode) {
            String name = personNode.path("name").asText();
            boolean isVictim = personNode.path("isVictim").asBoolean(false);
            Person p = new Person(name, isVictim);

            JsonNode cluesNode = personNode.path("clues");
            if (cluesNode.isArray()) {
                for (JsonNode clueNode : cluesNode) {
                    Clue clue = parseClue(clueNode);
                    if (clue != null) p.addClue(clue);
                }
            }
            persons.add(p);
        }
        return persons;
    }

    private Clue parseClue(JsonNode node) {
        String personName = node.path("personName").asText(node.path("name").asText());
        if (personName.isEmpty()) return null;
        String typeStr = node.path("type").asText();
        try {
            com.murdoku.solver.model.ClueType type = com.murdoku.solver.model.ClueType.valueOf(typeStr);
            switch (type) {
                case IN_ROOM: return Clue.inRoom(personName, node.path("targetRoomId").asText());
                case NOT_IN_ROOM: return Clue.notInRoom(personName, node.path("targetRoomId").asText());
                case ON_OBJECT: return Clue.onObject(personName, node.path("targetObject").asText());
                case BESIDE_OBJECT: return Clue.besideObject(personName, node.path("targetObject").asText());
                case SAME_ROOM_AS: return Clue.sameRoomAs(personName, node.path("targetPerson").asText());
                case ALONE_IN_ROOM: return Clue.aloneInRoom(personName);
                case ROW_RELATION:
                    return Clue.rowRelation(personName,
                        node.path("targetPerson").asText(),
                        node.path("offset").asInt(0),
                        node.path("direction").asInt(-1));
                case COLUMN_RELATION:
                    return Clue.columnRelation(personName,
                        node.path("targetPerson").asText(),
                        node.path("offset").asInt(0),
                        node.path("direction").asInt(-1));
                default: return Clue.unknown(personName, "Unbekannter Typ: " + typeStr);
            }
        } catch (IllegalArgumentException e) {
            return Clue.unknown(personName, "Unbekannter Typ: " + typeStr);
        }
    }

    private int[] parseRowCol(String key) {
        String[] parts = key.split(",");
        if (parts.length != 2) return null;
        try {
            return new int[]{Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim())};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Speichert board.json. */
    public void saveBoard(Board board, Path outDir) throws IOException {
        Files.createDirectories(outDir);
        Files.writeString(outDir.resolve("board.json"), mapper.writeValueAsString(boardToJsonNode(board)));
    }

    /** Speichert clues.json. */
    public void saveClues(List<Person> persons, Path outDir) throws IOException {
        Files.createDirectories(outDir);
        Files.writeString(outDir.resolve("clues.json"), mapper.writeValueAsString(cluesToJsonNode(persons)));
    }

    private JsonNode boardToJsonNode(Board board) {
        try { return mapper.valueToTree(board); } catch (Exception e) { throw new RuntimeException(e); }
    }

    private JsonNode cluesToJsonNode(List<Person> persons) {
        try { return mapper.valueToTree(persons); } catch (Exception e) { throw new RuntimeException(e); }
    }
}