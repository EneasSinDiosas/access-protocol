package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.firewallescape;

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

class FirewallEscapeEngineTests {

    private final FirewallEscapeEngine engine =
            new FirewallEscapeEngine();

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
    void shouldScaleDimensionsKeysAndTraps() {
        Map<Difficulty, Integer> baseSizes = Map.of(
                Difficulty.EASY, 4,
                Difficulty.NORMAL, 5,
                Difficulty.HARD, 6
        );

        Map<Difficulty, Integer> baseCounts = Map.of(
                Difficulty.EASY, 1,
                Difficulty.NORMAL, 2,
                Difficulty.HARD, 3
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

                int expectedKeys = baseCounts.get(difficulty)
                        + (phase - 1) / 2;

                int maximumTraps = baseCounts.get(difficulty)
                        + phase - 1;

                List<Integer> keys = readIntegers(
                        puzzle.puzzlePayload(),
                        "keyIndices"
                );

                List<Integer> traps = readIntegers(
                        puzzle.puzzlePayload(),
                        "trapIndices"
                );

                assertEquals(
                        expectedSize,
                        puzzle.puzzlePayload().get("boardSize")
                );

                assertEquals(expectedKeys, keys.size());

                assertFalse(traps.isEmpty());
                assertTrue(traps.size() <= maximumTraps);

                assertEquals(keys.size(), new HashSet<>(keys).size());
                assertEquals(traps.size(), new HashSet<>(traps).size());

                assertTrue(Collections.disjoint(keys, traps));
            }
        }
    }

    @Test
    void shouldGenerateSolvableMazes() {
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

                    List<Integer> route = readIntegers(
                            puzzle.validationPayload(),
                            "solutionRoute"
                    );

                    List<Integer> keys = readIntegers(
                            puzzle.puzzlePayload(),
                            "keyIndices"
                    );

                    List<Integer> traps = readIntegers(
                            puzzle.puzzlePayload(),
                            "trapIndices"
                    );

                    String description = "Difficulty: %s, phase: %d, seed: %d"
                            .formatted(difficulty, phase, seed);

                    assertEquals(
                            puzzle.puzzlePayload().get("startIndex"),
                            route.getFirst()
                    );

                    assertEquals(
                            puzzle.puzzlePayload().get("exitIndex"),
                            route.getLast()
                    );

                    assertTrue(route.containsAll(keys), description);

                    assertTrue(
                            Collections.disjoint(route, traps),
                            description
                    );

                    assertTrue(
                            engine.validate(
                                    puzzle.puzzlePayload(),
                                    puzzle.validationPayload(),
                                    Map.of("route", route)
                            ),
                            "Generated maze must be solvable. " + description
                    );
                }
            }
        }
    }

    @Test
    void shouldKeepSolutionOutOfPublicPayload() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        assertEquals(
                Set.of(
                        "boardSize",
                        "passages",
                        "startIndex",
                        "exitIndex",
                        "keyIndices",
                        "trapIndices"
                ),
                puzzle.puzzlePayload().keySet()
        );

        assertFalse(
                puzzle.puzzlePayload().containsKey("solutionRoute")
        );

        assertTrue(
                puzzle.validationPayload().containsKey("solutionRoute")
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
    void shouldRejectMalformedAnswers() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        Map<String, Object> puzzlePayload = puzzle.puzzlePayload();
        Map<String, Object> validationPayload = puzzle.validationPayload();

        assertFalse(
                engine.validate(puzzlePayload, validationPayload, null)
        );

        assertFalse(
                engine.validate(puzzlePayload, validationPayload, Map.of())
        );

        Map<String, Object> nullRoute = new HashMap<>();
        nullRoute.put("route", null);

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        nullRoute
                )
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of("route", "invalid")
                )
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of("route", List.of())
                )
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of(
                                "route",
                                Collections.nCopies(4097, 0)
                        )
                )
        );

        List<Object> invalidRoute = new ArrayList<>(
                readIntegers(validationPayload, "solutionRoute")
        );

        for (Object invalidValue : Arrays.asList(
                -1, Integer.MAX_VALUE, 1.5, "1", null
        )) {
            invalidRoute.set(1, invalidValue);

            assertFalse(
                    engine.validate(
                            puzzlePayload,
                            validationPayload,
                            Map.of("route", invalidRoute)
                    )
            );
        }
    }

    @Test
    void shouldAcceptLongIntegerRoute() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        List<Long> route = readIntegers(
                puzzle.validationPayload(),
                "solutionRoute"
        ).stream()
                .map(Integer::longValue)
                .toList();

        assertTrue(
                engine.validate(
                        puzzle.puzzlePayload(),
                        puzzle.validationPayload(),
                        Map.of("route", route)
                )
        );
    }

    @Test
    void shouldRequireAllKeysBeforeExit() {
        GeneratedPuzzle puzzle = createKnownMaze();

        List<Integer> validRoute = readIntegers(
                puzzle.validationPayload(),
                "solutionRoute"
        );

        assertTrue(
                engine.validate(
                        puzzle.puzzlePayload(),
                        puzzle.validationPayload(),
                        Map.of("route", validRoute)
                )
        );

        List<Integer> routeWithoutKey = List.of(
                0, 1, 2, 3, 7, 11, 15
        );

        assertFalse(
                engine.validate(
                        puzzle.puzzlePayload(),
                        puzzle.validationPayload(),
                        Map.of("route", routeWithoutKey)
                )
        );

        List<Integer> earlyExitRoute = List.of(
                0, 1, 2, 3, 7, 11, 15,
                11, 7, 3, 2, 1, 0,
                4, 8, 4, 0,
                1, 2, 3, 7, 11, 15
        );

        assertFalse(
                engine.validate(
                        puzzle.puzzlePayload(),
                        puzzle.validationPayload(),
                        Map.of("route", earlyExitRoute)
                )
        );
    }

    @Test
    void shouldRejectWallJumpsAndTraps() {
        GeneratedPuzzle puzzle = createKnownMaze();

        Map<String, Object> puzzlePayload = puzzle.puzzlePayload();
        Map<String, Object> validationPayload = puzzle.validationPayload();

        List<Integer> routeThroughTrap = List.of(
                0, 4, 8, 4, 0,
                1, 5, 1,
                2, 3, 7, 11, 15
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of("route", routeThroughTrap)
                )
        );

        List<Integer> routeThroughWall = List.of(
                0, 4, 8, 4, 0,
                1, 2, 6, 7, 11, 15
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of("route", routeThroughWall)
                )
        );

        List<Integer> routeWithJump = List.of(
                0, 8, 4, 0,
                1, 2, 3, 7, 11, 15
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of("route", routeWithJump)
                )
        );
    }

    @Test
    void shouldProvideProgressiveHintsInSpanish() {
        GeneratedPuzzle puzzle = generateTestPuzzle();

        Map<String, Object> puzzlePayload = puzzle.puzzlePayload();
        Map<String, Object> validationPayload = puzzle.validationPayload();

        int routeSize = readIntegers(
                validationPayload,
                "solutionRoute"
        ).size();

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

        assertTrue(firstHint.contains("claves de acceso"));
        assertTrue(secondHint.contains("trampas"));
        assertTrue(thirdHint.contains("Paso 1"));
        assertTrue(thirdHint.contains("fila"));
        assertTrue(thirdHint.contains("columna"));

        assertTrue(
                engine.hint(
                        puzzlePayload,
                        validationPayload,
                        routeSize + 1
                ).isPresent()
        );

        assertTrue(
                engine.hint(
                        puzzlePayload,
                        validationPayload,
                        routeSize + 2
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
    void shouldRejectInvalidBoardConfiguration() {
        GeneratedPuzzle puzzle = createKnownMaze();

        List<Integer> passages = readIntegers(
                puzzle.puzzlePayload(),
                "passages"
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new MazeBoard(
                        4,
                        passages,
                        0,
                        15,
                        Set.of(8),
                        Set.of(8)
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new MazeBoard(
                        4,
                        passages,
                        0,
                        15,
                        Set.of(0),
                        Set.of(5)
                )
        );

        List<Integer> invalidPassages = new ArrayList<>(passages);

        invalidPassages.set(0, MazeBoard.NORTH | MazeBoard.EAST);

        assertThrows(
                IllegalArgumentException.class,
                () -> new MazeBoard(
                        4,
                        invalidPassages,
                        0,
                        15,
                        Set.of(8),
                        Set.of(5)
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

    /**
     * Provides a fixed maze for testing movement constraints
     * independently of procedural generation.
     */
    private GeneratedPuzzle createKnownMaze() {
        return new GeneratedPuzzle(
                Map.of(
                        "boardSize", 4,
                        "passages", List.of(
                                6, 14, 14, 12,
                                5, 5, 5, 5,
                                5, 5, 5, 5,
                                1, 1, 1, 1
                        ),
                        "startIndex", 0,
                        "exitIndex", 15,
                        "keyIndices", List.of(8),
                        "trapIndices", List.of(5)
                ),
                Map.of(
                        "solutionRoute", List.of(
                                0, 4, 8, 4, 0,
                                1, 2, 3, 7, 11, 15
                        )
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
}