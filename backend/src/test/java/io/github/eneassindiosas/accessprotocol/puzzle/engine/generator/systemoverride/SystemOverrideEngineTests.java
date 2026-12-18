package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.systemoverride;

import io.github.eneassindiosas.accessprotocol.puzzle.engine.GeneratedPuzzle;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleContext;
import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SystemOverrideEngineTests {

    private final SystemOverrideEngine engine =
            new SystemOverrideEngine();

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
    void shouldIncreaseBoardSizeAndPressCount() {
        Map<Difficulty, Integer> baseSizes = Map.of(
                Difficulty.EASY, 3,
                Difficulty.NORMAL, 4,
                Difficulty.HARD, 5
        );

        Map<Difficulty, List<Integer>> expectedPressCounts = Map.of(
                Difficulty.EASY, List.of(2, 3, 4, 5),
                Difficulty.NORMAL, List.of(4, 6, 8, 10),
                Difficulty.HARD, List.of(6, 9, 12, 15)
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

                int expectedPressCount = expectedPressCounts
                        .get(difficulty)
                        .get(phase - 1);

                List<Integer> solution = readPresses(
                        puzzle.validationPayload()
                );

                assertEquals(
                        expectedSize,
                        puzzle.puzzlePayload().get("boardSize")
                );

                assertTrue(
                        solution.size() == expectedPressCount
                                || solution.size() == expectedPressCount - 1
                );

                assertEquals(
                        solution.size(),
                        new HashSet<>(solution).size()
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

                    String description = "Difficulty: %s, phase: %d, seed: %d"
                            .formatted(difficulty, phase, seed);

                    assertFalse(
                            engine.validate(
                                    puzzle.puzzlePayload(),
                                    puzzle.validationPayload(),
                                    Map.of("presses", List.of())
                            ),
                            "Initial board must not be solved. " + description
                    );

                    List<Integer> solution = readPresses(
                            puzzle.validationPayload()
                    );

                    assertTrue(
                            engine.validate(
                                    puzzle.puzzlePayload(),
                                    puzzle.validationPayload(),
                                    Map.of("presses", solution)
                            ),
                            "Generated puzzle must be solvable. " + description
                    );

                    assertTrue(
                            engine.validate(
                                    puzzle.puzzlePayload(),
                                    puzzle.validationPayload(),
                                    Map.of("presses", solution.reversed())
                            ),
                            "Press order must not affect the solution. " + description
                    );
                }
            }
        }
    }

    @Test
    void shouldToggleOnlyOrthogonalNeighbors() {
        SwitchBoard originalBoard = SwitchBoard.solved(3);

        SwitchBoard centerPressed = originalBoard.applyPresses(
                List.of(4)
        );

        assertEquals(
                List.of(
                        true, false, true,
                        false, false, false,
                        true, false, true
                ),
                centerPressed.states()
        );

        SwitchBoard cornerPressed = originalBoard.applyPresses(
                List.of(0)
        );

        assertEquals(
                List.of(
                        false, false, true,
                        false, true, true,
                        true, true, true
                ),
                cornerPressed.states()
        );

        assertTrue(originalBoard.isSolved());
    }

    @Test
    void shouldPreserveReversibilityAndCommutativity() {
        SwitchBoard originalBoard = SwitchBoard.solved(3);

        SwitchBoard twicePressed = originalBoard.applyPresses(
                List.of(4, 4)
        );

        assertEquals(originalBoard, twicePressed);

        SwitchBoard firstOrder = originalBoard.applyPresses(
                List.of(0, 1, 4)
        );

        SwitchBoard secondOrder = originalBoard.applyPresses(
                List.of(4, 1, 0)
        );

        assertEquals(firstOrder, secondOrder);
        assertTrue(originalBoard.isSolved());
    }

    @Test
    void shouldRejectMalformedAnswers() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        Map<String, Object> puzzlePayload = puzzle.puzzlePayload();
        Map<String, Object> validationPayload = puzzle.validationPayload();

        int size = assertInstanceOf(
                Integer.class,
                puzzlePayload.get("boardSize")
        );

        int tileCount = size * size;

        assertFalse(
                engine.validate(puzzlePayload, validationPayload, null)
        );

        assertFalse(
                engine.validate(puzzlePayload, validationPayload, Map.of())
        );

        Map<String, Object> nullPresses = new HashMap<>();
        nullPresses.put("presses", null);

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        nullPresses
                )
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of("presses", "invalid")
                )
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of("presses", List.of(1, 1))
                )
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of(
                                "presses",
                                Collections.nCopies(tileCount + 1, 0)
                        )
                )
        );

        for (Object invalidValue : Arrays.asList(
                -1, tileCount, 1.5, "1", null
        )) {
            assertFalse(
                    engine.validate(
                            puzzlePayload,
                            validationPayload,
                            Map.of(
                                    "presses",
                                    Collections.singletonList(invalidValue)
                            )
                    )
            );
        }
    }

    @Test
    void shouldAcceptLongIntegerPresses() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        List<Long> longPresses = readPresses(
                puzzle.validationPayload()
        ).stream()
                .map(Integer::longValue)
                .toList();

        assertTrue(
                engine.validate(
                        puzzle.puzzlePayload(),
                        puzzle.validationPayload(),
                        Map.of("presses", longPresses)
                )
        );
    }

    @Test
    void shouldKeepSolutionOutOfPublicPayload() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        assertEquals(
                Set.of("boardSize", "states"),
                puzzle.puzzlePayload().keySet()
        );

        assertFalse(
                puzzle.puzzlePayload().containsKey("solutionPresses")
        );

        assertTrue(
                puzzle.validationPayload().containsKey("solutionPresses")
        );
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
    void shouldProvideProgressiveHintsInSpanish() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        Map<String, Object> puzzlePayload = puzzle.puzzlePayload();
        Map<String, Object> validationPayload = puzzle.validationPayload();

        int solutionSize = readPresses(validationPayload).size();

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

        assertTrue(firstHint.contains("interruptor"));
        assertTrue(secondHint.contains("anula su efecto"));
        assertTrue(thirdHint.contains("fila"));
        assertTrue(thirdHint.contains("columna"));

        assertTrue(
                engine.hint(
                        puzzlePayload,
                        validationPayload,
                        solutionSize + 2
                ).isPresent()
        );

        assertTrue(
                engine.hint(
                        puzzlePayload,
                        validationPayload,
                        solutionSize + 3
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

    private List<Integer> readPresses(Map<String, Object> payload) {
        List<?> values = assertInstanceOf(
                List.class,
                payload.get("solutionPresses")
        );

        return values.stream()
                .map(Integer.class::cast)
                .toList();
    }
}