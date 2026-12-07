package com.murdoku.solver.extraction;

import com.murdoku.solver.model.Clue;
import com.murdoku.solver.model.ClueType;
import com.murdoku.solver.model.Person;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests fuer CluesExtractor.parseCluesJson.
 *
 * Schwerpunkt: der Personennamen-Fallback. Das Prompt-Schema liefert pro Clue
 * KEIN eigenes Namensfeld - der Name muss von der umgebenden Person geerbt
 * werden, sonst ware die Extraktion leer.
 */
class CluesExtractorTest {

    private final CluesExtractor extractor = new CluesExtractor(null);

    @Test
    void parseCluesJson_cluesWithoutName_inheritPersonName() {
        // Exakt das Schema, das der Prompt verlangt: clues ohne Namensfeld.
        String json = """
            {
              "persons": [
                {
                  "name": "Ada",
                  "isVictim": false,
                  "clues": [
                    {"type": "BESIDE_OBJECT", "targetObject": "Pflanze"},
                    {"type": "IN_ROOM", "targetRoomId": "Bibliothek"}
                  ]
                }
              ]
            }
            """;
        List<Person> persons = extractor.parseCluesJson(json);

        assertEquals(1, persons.size());
        Person ada = persons.get(0);
        assertEquals("Ada", ada.getName());
        assertEquals(2, ada.getClues().size(),
                "Clues ohne eigenes Namensfeld duerfen NICHT verworfen werden");
        for (Clue clue : ada.getClues()) {
            assertEquals("Ada", clue.getPersonName(), "Jede Clue erbt den Personennamen");
        }
        assertEquals(ClueType.BESIDE_OBJECT, ada.getClues().get(0).getType());
        assertEquals("Pflanze", ada.getClues().get(0).getTargetObject());
    }

    @Test
    void parseCluesJson_personBlockNameIsAuthoritative() {
        // Der Name im "persons"-Block ist verbindlich; ein abweichender
        // personName-Wert innerhalb der Clue (LLM-Halluzination) wird ignoriert,
        // damit addClue() nicht mit IllegalArgumentException abbricht.
        String json = """
            {
              "persons": [
                {
                  "name": "Ada",
                  "isVictim": false,
                  "clues": [
                    {"personName": "Edison", "type": "IN_ROOM", "targetRoomId": "Bibliothek"}
                  ]
                }
              ]
            }
            """;
        List<Person> persons = extractor.parseCluesJson(json);

        assertEquals(1, persons.size());
        assertEquals(1, persons.get(0).getClues().size());
        assertEquals("Ada", persons.get(0).getClues().get(0).getPersonName(),
                "Der persons-Block-Name ist autoritativ");
    }

    @Test
    void parseCluesJson_subCluesInheritName() {
        String json = """
            {
              "persons": [
                {
                  "name": "Edison",
                  "isVictim": false,
                  "clues": [
                    {"type": "NOT", "subClues": [
                      {"type": "BESIDE_OBJECT", "targetObject": "Regal"}
                    ]}
                  ]
                }
              ]
            }
            """;
        List<Person> persons = extractor.parseCluesJson(json);

        assertEquals(1, persons.size());
        Person edison = persons.get(0);
        assertEquals(1, edison.getClues().size());
        Clue notClue = edison.getClues().get(0);
        assertEquals(ClueType.NOT, notClue.getType());
        assertEquals(1, notClue.getSubClues().size());
        assertEquals("Edison", notClue.getSubClues().get(0).getPersonName(),
                "subClues erben den Personennamen rekursiv");
    }

    @Test
    void parseCluesJson_unknownTypeBecomesUnknownClue() {
        String json = """
            {
              "persons": [
                {
                  "name": "Vinita",
                  "isVictim": true,
                  "clues": [
                    {"type": "FUZZelig", "originalText": "irgendwas mit Vinita"}
                  ]
                }
              ]
            }
            """;
        List<Person> persons = extractor.parseCluesJson(json);

        assertEquals(1, persons.size());
        Person vinita = persons.get(0);
        assertTrue(vinita.isVictim());
        assertEquals(1, vinita.getClues().size());
        assertEquals(ClueType.UNKNOWN, vinita.getClues().get(0).getType());
    }

    @Test
    void parseCluesJson_rowRelationFields() {
        String json = """
            {
              "persons": [
                {
                  "name": "Brigitte",
                  "isVictim": false,
                  "clues": [
                    {"type": "ROW_RELATION", "targetPerson": "Cameron", "offset": 1, "direction": 1}
                  ]
                }
              ]
            }
            """;
        List<Person> persons = extractor.parseCluesJson(json);

        assertEquals(1, persons.get(0).getClues().size());
        Clue clue = persons.get(0).getClues().get(0);
        assertEquals("Brigitte", clue.getPersonName());
        assertEquals("Cameron", clue.getTargetPerson());
        assertEquals(1, clue.getOffset());
        assertEquals(1, clue.getDirection());
    }
}