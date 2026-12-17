package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.powerrestoration;

import io.github.eneassindiosas.accessprotocol.puzzle.engine.GeneratedPuzzle;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleContext;
import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PowerRestorationEngineTests {

    private final PowerRestorationEngine engine =
            new PowerRestorationEngine();

    @Test
    void shouldGenerateReproduciblePuzzle() {
        PuzzleContext context = new PuzzleContext(
                12345L,
                Difficulty.NORMAL,
                2,
                Map.of()
        );

        GeneratedPuzzle first = engine.generate(context);
        GeneratedPuzzle second = engine.generate(context);

        assertEquals(first.puzzlePayload(), second.puzzlePayload());
        assertEquals(first.validationPayload(), second.validationPayload());
    }

    @Test
    void shouldGenerateDifferentPublicPuzzlesAcrossSeeds() {
        Set<Map<String, Object>> publicPuzzles = new HashSet<>();

        for (long seed = 0; seed < 20; seed++) {
            GeneratedPuzzle generated = engine.generate(
                    new PuzzleContext(
                            seed,
                            Difficulty.NORMAL,
                            2,
                            Map.of()
                    )
            );

            publicPuzzles.add(generated.puzzlePayload());
        }

        assertTrue(
                publicPuzzles.size() > 1,
                "Different seeds must produce different public puzzles."
        );
    }

    @Test
    void shouldScaleBoardSizeWithDifficultyAndPhase() {
        Map<Difficulty, Integer> baseSizes = Map.of(
                Difficulty.EASY, 3,
                Difficulty.NORMAL, 4,
                Difficulty.HARD, 5
        );

        for (Difficulty difficulty : Difficulty.values()) {
            for (int phase = 1; phase <= 4; phase++) {
                GeneratedPuzzle puzzle = engine.generate(
                        new PuzzleContext(
                                12345L,
                                difficulty,
                                phase,
                                Map.of()
                        )
                );

                int expectedSize = baseSizes.get(difficulty) + phase - 1;

                assertEquals(
                        expectedSize,
                        puzzle.puzzlePayload().get("boardSize")
                );

                assertEquals(
                        expectedSize * expectedSize,
                        readIntegers(puzzle.puzzlePayload(), "tiles").size()
                );
            }
        }
    }

    @Test
    void shouldGenerateSolvableAndInitiallyUnsolvedPuzzles() {
        for (Difficulty difficulty : Difficulty.values()) {
            for (int phase = 1; phase <= 4; phase++) {
                for (long seed = 0; seed < 30; seed++) {

                    GeneratedPuzzle puzzle = engine.generate(
                            new PuzzleContext(
                                    seed,
                                    difficulty,
                                    phase,
                                    Map.of()
                            )
                    );

                    List<Integer> tiles = readIntegers(
                            puzzle.puzzlePayload(),
                            "tiles"
                    );

                    List<Integer> solution = readIntegers(
                            puzzle.validationPayload(),
                            "solution"
                    );

                    String description = "Difficulty: %s, phase: %d, seed: %d"
                            .formatted(difficulty, phase, seed);

                    assertFalse(
                            engine.validate(
                                    puzzle.puzzlePayload(),
                                    puzzle.validationPayload(),
                                    Map.of(
                                            "rotations",
                                            Collections.nCopies(tiles.size(), 0)
                                    )
                            ),
                            "Initial board must not be solved. " + description
                    );

                    List<Integer> rotations = calculateRotations(
                            tiles,
                            solution
                    );

                    assertTrue(
                            engine.validate(
                                    puzzle.puzzlePayload(),
                                    puzzle.validationPayload(),
                                    Map.of("rotations", rotations)
                            ),
                            "Generated puzzle must be solvable. " + description
                    );
                }
            }
        }
    }

    @Test
    void shouldKeepSolutionOutOfPublicPayload() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        assertEquals(
                Set.of("boardSize", "sourceIndex", "tiles"),
                puzzle.puzzlePayload().keySet()
        );

        assertFalse(puzzle.puzzlePayload().containsKey("solution"));
        assertTrue(puzzle.validationPayload().containsKey("solution"));
    }

    @Test
    void shouldRejectUnsupportedPhase() {
        assertThrows(
                IllegalArgumentException.class,
                () -> engine.generate(
                        new PuzzleContext(
                                12345L,
                                Difficulty.NORMAL,
                                5,
                                Map.of()
                        )
                )
        );
    }

    @Test
    void shouldRejectMalformedAnswers() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        Map<String, Object> puzzlePayload = puzzle.puzzlePayload();
        Map<String, Object> validationPayload = puzzle.validationPayload();

        int tileCount = readIntegers(puzzlePayload, "tiles").size();

        assertFalse(
                engine.validate(puzzlePayload, validationPayload, null)
        );

        assertFalse(
                engine.validate(puzzlePayload, validationPayload, Map.of())
        );

        Map<String, Object> nullRotations = new HashMap<>();
        nullRotations.put("rotations", null);

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        nullRotations
                )
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of("rotations", "invalid")
                )
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of(
                                "rotations",
                                Collections.nCopies(tileCount - 1, 0)
                        )
                )
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of(
                                "rotations",
                                Collections.nCopies(tileCount + 1, 0)
                        )
                )
        );

        List<Object> invalidRotations = new ArrayList<>(
                Collections.nCopies(tileCount, 0)
        );

        for (Object invalidValue : Arrays.asList(-1, 4, 1.5, "1", null)) {
            invalidRotations.set(0, invalidValue);

            assertFalse(
                    engine.validate(
                            puzzlePayload,
                            validationPayload,
                            Map.of("rotations", invalidRotations)
                    )
            );
        }
    }

    @Test
    void shouldAcceptLongIntegerRotations() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        List<Integer> rotations = calculateRotations(
                readIntegers(puzzle.puzzlePayload(), "tiles"),
                readIntegers(puzzle.validationPayload(), "solution")
        );

        List<Long> longRotations = rotations.stream()
                .map(Integer::longValue)
                .toList();

        assertTrue(
                engine.validate(
                        puzzle.puzzlePayload(),
                        puzzle.validationPayload(),
                        Map.of("rotations", longRotations)
                )
        );
    }

    @Test
    void shouldProvideProgressiveHintsInSpanish() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        Map<String, Object> puzzlePayload = puzzle.puzzlePayload();
        Map<String, Object> validationPayload = puzzle.validationPayload();

        int tileCount = readIntegers(puzzlePayload, "tiles").size();

        String firstHint = engine.hint(
                puzzlePayload,
                validationPayload,
                1
        ).orElseThrow();

        String secondHint = engine.hint(
                puzzlePayload,
                validationPayload,
                2
        ).orElseThrow();

        String thirdHint = engine.hint(
                puzzlePayload,
                validationPayload,
                3
        ).orElseThrow();

        assertTrue(firstHint.contains("bordes"));
        assertTrue(secondHint.contains("fuente de alimentación"));
        assertTrue(thirdHint.contains("Fila 1, columna 1"));

        assertTrue(
                engine.hint(
                        puzzlePayload,
                        validationPayload,
                        tileCount + 2
                ).isPresent()
        );

        assertTrue(
                engine.hint(
                        puzzlePayload,
                        validationPayload,
                        tileCount + 3
                ).isEmpty()
        );
    }

    @Test
    void shouldRejectInvalidHintLevel() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        assertThrows(
                IllegalArgumentException.class,
                () -> engine.hint(
                        puzzle.puzzlePayload(),
                        puzzle.validationPayload(),
                        0
                )
        );
    }

    @Test
    void shouldValidateKnownCircuitLayouts() {
        List<Integer> connected = List.of(
                2, 10, 12,
                6, 10, 9,
                3, 10, 8
        );

        List<Integer> disconnected = List.of(
                2, 8, 4,
                6, 10, 9,
                3, 10, 8
        );

        CircuitBoard connectedBoard = new CircuitBoard(
                3,
                connected,
                0
        );

        CircuitBoard disconnectedBoard = new CircuitBoard(
                3,
                disconnected,
                0
        );

        assertTrue(connectedBoard.isPowered());
        assertFalse(disconnectedBoard.isPowered());

        List<Integer> openCircuit = new ArrayList<>(connected);
        openCircuit.set(0, 3);

        assertFalse(
                new CircuitBoard(3, openCircuit, 0).isPowered()
        );

        List<Integer> unmatchedCircuit = new ArrayList<>(connected);
        unmatchedCircuit.set(1, 2);

        assertFalse(
                new CircuitBoard(3, unmatchedCircuit, 0).isPowered()
        );
    }

    @Test
    void shouldRotateSingleConnectionClockwise() {
        assertEquals(
                0b0010,
                CircuitBoard.rotateClockwise(0b0001, 1)
        );

        assertEquals(
                0b0100,
                CircuitBoard.rotateClockwise(0b0010, 1)
        );

        assertEquals(
                0b1000,
                CircuitBoard.rotateClockwise(0b0100, 1)
        );

        assertEquals(
                0b0001,
                CircuitBoard.rotateClockwise(0b1000, 1)
        );
    }

    @Test
    void shouldRotateMultipleConnectionsCorrectly() {
        assertEquals(
                0b1001,
                CircuitBoard.rotateClockwise(0b1001, 0)
        );

        assertEquals(
                0b0011,
                CircuitBoard.rotateClockwise(0b1001, 1)
        );

        assertEquals(
                0b0110,
                CircuitBoard.rotateClockwise(0b1001, 2)
        );

        assertEquals(
                0b1100,
                CircuitBoard.rotateClockwise(0b1001, 3)
        );
    }

    @Test
    void shouldRestoreOriginalMaskAfterCompleteRotation() {
        for (int mask = 1; mask <= 0b1111; mask++) {
            int rotated = mask;

            for (int turn = 0; turn < 4; turn++) {
                rotated = CircuitBoard.rotateClockwise(rotated, 1);
            }

            assertEquals(
                    mask,
                    rotated,
                    "Four clockwise rotations must restore the original mask."
            );
        }
    }

    private GeneratedPuzzle generateTestPuzzle() {
        return engine.generate(
                new PuzzleContext(
                        12345L,
                        Difficulty.NORMAL,
                        1,
                        Map.of()
                )
        );
    }

    private List<Integer> readIntegers(
            Map<String, Object> payload,
            String key
    ) {
        List<?> values = assertInstanceOf(
                List.class,
                payload.get(key)
        );

        return values.stream()
                .map(Integer.class::cast)
                .toList();
    }

    private List<Integer> calculateRotations(
            List<Integer> initialTiles,
            List<Integer> solution
    ) {
        assertEquals(initialTiles.size(), solution.size());

        List<Integer> rotations = new ArrayList<>();

        for (int i = 0; i < initialTiles.size(); i++) {
            int initialTile = initialTiles.get(i);
            int targetTile = solution.get(i);

            int rotation = 0;

            while (rotation < 4
                    && CircuitBoard.rotateClockwise(initialTile, rotation)
                    != targetTile) {

                rotation++;
            }

            assertTrue(
                    rotation < 4,
                    "Every initial tile must be rotatable to its solution."
            );

            rotations.add(rotation);
        }

        return rotations;
    }


}