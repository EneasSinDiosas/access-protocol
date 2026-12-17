package io.github.eneassindiosas.accessprotocol.puzzle.engine;

import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PuzzleEngineDataTests {

    @Test
    void shouldCreateValidPuzzleContext() {
        PuzzleContext context = new PuzzleContext(
                12345L,
                Difficulty.NORMAL,
                2,
                Map.of("boardSize", 5)
        );

        assertEquals(12345L, context.seed());
        assertEquals(Difficulty.NORMAL, context.difficulty());
        assertEquals(2, context.phaseNumber());
        assertEquals(5, context.configuration().get("boardSize"));
    }

    @Test
    void shouldRejectInvalidPhaseNumber() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PuzzleContext(
                        12345L,
                        Difficulty.NORMAL,
                        0,
                        Map.of()
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new PuzzleContext(
                        12345L,
                        Difficulty.NORMAL,
                        -1,
                        Map.of()
                )
        );
    }

    @Test
    void shouldRejectNullContextParameters() {
        assertThrows(
                NullPointerException.class,
                () -> new PuzzleContext(
                        12345L,
                        null,
                        1,
                        Map.of()
                )
        );

        assertThrows(
                NullPointerException.class,
                () -> new PuzzleContext(
                        12345L,
                        Difficulty.NORMAL,
                        1,
                        null
                )
        );
    }

    @Test
    void shouldRejectNullConfigurationEntries() {
        Map<String, Object> configuration = new HashMap<>();
        configuration.put("boardSize", null);

        assertThrows(
                NullPointerException.class,
                () -> new PuzzleContext(
                        12345L,
                        Difficulty.NORMAL,
                        1,
                        configuration
                )
        );

        configuration.clear();
        configuration.put(null, 5);

        assertThrows(
                NullPointerException.class,
                () -> new PuzzleContext(
                        12345L,
                        Difficulty.NORMAL,
                        1,
                        configuration
                )
        );
    }

    @Test
    void shouldProtectConfigurationFromExternalChanges() {
        Map<String, Object> configuration = new HashMap<>();
        configuration.put("boardSize", 5);

        PuzzleContext context = new PuzzleContext(
                12345L,
                Difficulty.NORMAL,
                1,
                configuration
        );

        configuration.put("boardSize", 10);

        assertEquals(5, context.configuration().get("boardSize"));

        assertThrows(
                UnsupportedOperationException.class,
                () -> context.configuration().put("boardSize", 15)
        );
    }

    @Test
    void shouldSeparatePuzzleAndValidationPayloads() {
        GeneratedPuzzle puzzle = new GeneratedPuzzle(
                Map.of("boardSize", 5),
                Map.of("solution", "test-solution")
        );

        assertEquals(5, puzzle.puzzlePayload().get("boardSize"));
        assertEquals("test-solution", puzzle.validationPayload().get("solution"));

        assertFalse(puzzle.puzzlePayload().containsKey("solution"));
        assertFalse(puzzle.validationPayload().containsKey("boardSize"));
    }

    @Test
    void shouldRejectNullPayloads() {
        assertThrows(
                NullPointerException.class,
                () -> new GeneratedPuzzle(null, Map.of())
        );

        assertThrows(
                NullPointerException.class,
                () -> new GeneratedPuzzle(Map.of(), null)
        );
    }

    @Test
    void shouldRejectNullPayloadEntries() {
        Map<String, Object> invalidPayload = new HashMap<>();
        invalidPayload.put("value", null);

        assertThrows(
                NullPointerException.class,
                () -> new GeneratedPuzzle(invalidPayload, Map.of())
        );

        assertThrows(
                NullPointerException.class,
                () -> new GeneratedPuzzle(Map.of(), invalidPayload)
        );
    }

    @Test
    void shouldProtectPayloadsFromExternalChanges() {
        Map<String, Object> puzzlePayload = new HashMap<>();
        puzzlePayload.put("boardSize", 5);

        Map<String, Object> validationPayload = new HashMap<>();
        validationPayload.put("solution", "original-solution");

        GeneratedPuzzle puzzle = new GeneratedPuzzle(
                puzzlePayload,
                validationPayload
        );

        puzzlePayload.put("boardSize", 10);
        validationPayload.put("solution", "modified-solution");

        assertEquals(5, puzzle.puzzlePayload().get("boardSize"));
        assertEquals(
                "original-solution",
                puzzle.validationPayload().get("solution")
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> puzzle.puzzlePayload().put("boardSize", 15)
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> puzzle.validationPayload().put("solution", "new-solution")
        );
    }

    @Test
    void shouldRedactPayloadsFromToString() {
        GeneratedPuzzle puzzle = new GeneratedPuzzle(
                Map.of("board", "test-board"),
                Map.of("solution", "secret-solution")
        );

        String result = puzzle.toString();

        assertFalse(result.contains("test-board"));
        assertFalse(result.contains("secret-solution"));
        assertEquals("GeneratedPuzzle[payloads redacted]", result);
    }
}