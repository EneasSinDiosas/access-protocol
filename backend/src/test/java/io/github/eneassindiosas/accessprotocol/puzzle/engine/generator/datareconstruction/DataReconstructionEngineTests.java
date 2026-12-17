package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.datareconstruction;

import io.github.eneassindiosas.accessprotocol.puzzle.engine.GeneratedPuzzle;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleContext;
import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies deterministic generation, logical correctness,
 * answer validation and progressive hints independently
 * of the engine's internal boolean operations.
 */
@NullMarked
class DataReconstructionEngineTests {

    private final DataReconstructionEngine engine =
            new DataReconstructionEngine();

    @Test
    void shouldGenerateReproduciblePuzzle() {
        PuzzleContext context = new PuzzleContext(
                12345L,
                Difficulty.NORMAL,
                3,
                Map.of()
        );

        GeneratedPuzzle first = engine.generate(context);
        GeneratedPuzzle second = engine.generate(context);

        assertEquals(first, second);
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
    void shouldScaleBoardSizeAndMaskCountWithDifficultyAndPhase() {
        for (Difficulty difficulty : Difficulty.values()) {
            int baseSize = switch (difficulty) {
                case EASY -> 3;
                case NORMAL -> 4;
                case HARD -> 5;
            };

            for (int phase = 1; phase <= 4; phase++) {
                GeneratedPuzzle generated = engine.generate(
                        new PuzzleContext(
                                42L,
                                difficulty,
                                phase,
                                Map.of()
                        )
                );

                Map<String, Object> payload =
                        generated.puzzlePayload();

                int expectedSize = baseSize + phase - 1;
                int expectedMaskCount = phase == 4 ? 4 : 2;

                assertEquals(
                        expectedSize,
                        payload.get("boardSize")
                );

                List<?> masks = assertInstanceOf(
                        List.class,
                        payload.get("masks")
                );

                assertEquals(expectedMaskCount, masks.size());

                for (@Nullable Object mask : masks) {
                    assertEquals(
                            expectedSize * expectedSize,
                            readPixels(mask).size()
                    );
                }
            }
        }
    }

    @Test
    void shouldGenerateLogicallyCorrectAndNonTrivialPuzzles() {
        for (Difficulty difficulty : Difficulty.values()) {
            for (int phase = 1; phase <= 4; phase++) {
                for (long seed : generateTestSeeds()) {
                    GeneratedPuzzle generated = engine.generate(
                            new PuzzleContext(
                                    seed,
                                    difficulty,
                                    phase,
                                    Map.of()
                            )
                    );

                    String description = """
                            Difficulty: %s, phase: %d, seed: %d
                            """.formatted(difficulty, phase, seed);

                    List<Boolean> expected = calculateExpectedPixels(
                            generated.puzzlePayload(),
                            phase
                    );

                    List<Boolean> actual = readPixels(
                            generated.validationPayload()
                                    .get("solutionPixels")
                    );

                    assertEquals(expected, actual, description);

                    assertTrue(
                            expected.contains(true),
                            description
                    );

                    assertTrue(
                            expected.contains(false),
                            description
                    );

                    assertTrue(
                            engine.validate(
                                    generated.puzzlePayload(),
                                    generated.validationPayload(),
                                    Map.of("pixels", expected)
                            ),
                            description
                    );
                }
            }
        }
    }

    @Test
    void shouldRejectAnswerWithIncorrectPixel() {
        for (int phase = 1; phase <= 4; phase++) {
            GeneratedPuzzle generated = engine.generate(
                    new PuzzleContext(
                            25L,
                            Difficulty.HARD,
                            phase,
                            Map.of()
                    )
            );

            List<Boolean> incorrectPixels = new ArrayList<>(
                    calculateExpectedPixels(
                            generated.puzzlePayload(),
                            phase
                    )
            );

            incorrectPixels.set(
                    0,
                    !incorrectPixels.getFirst()
            );

            assertFalse(
                    engine.validate(
                            generated.puzzlePayload(),
                            generated.validationPayload(),
                            Map.of("pixels", incorrectPixels)
                    )
            );
        }
    }

    @Test
    void shouldKeepSolutionOutOfPublicPayload() {
        GeneratedPuzzle generated = engine.generate(
                new PuzzleContext(
                        42L,
                        Difficulty.NORMAL,
                        4,
                        Map.of()
                )
        );

        assertEquals(
                Set.of("boardSize", "operation", "masks"),
                generated.puzzlePayload().keySet()
        );

        assertEquals(
                Set.of("solutionPixels"),
                generated.validationPayload().keySet()
        );

        assertFalse(
                generated.puzzlePayload()
                        .containsKey("solutionPixels")
        );
    }

    @Test
    void shouldRejectUnsupportedPhase() {
        PuzzleContext context = new PuzzleContext(
                42L,
                Difficulty.NORMAL,
                5,
                Map.of()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> engine.generate(context)
        );
    }

    @Test
    void shouldRejectMalformedAnswers() {
        GeneratedPuzzle generated = engine.generate(
                new PuzzleContext(
                        42L,
                        Difficulty.NORMAL,
                        1,
                        Map.of()
                )
        );

        Map<String, Object> puzzlePayload =
                generated.puzzlePayload();

        Map<String, Object> validationPayload =
                generated.validationPayload();

        List<Boolean> validPixels = calculateExpectedPixels(
                puzzlePayload,
                1
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        null
                )
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of()
                )
        );

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of("pixels", "invalid")
                )
        );

        Map<String, @Nullable Object> nullAnswer =
                new HashMap<>();

        nullAnswer.put("pixels", null);

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        nullAnswer
                )
        );

        List<Boolean> incompletePixels =
                new ArrayList<>(validPixels);

        incompletePixels.removeLast();

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of("pixels", incompletePixels)
                )
        );

        List<Boolean> oversizedPixels =
                new ArrayList<>(validPixels);

        oversizedPixels.add(true);

        assertFalse(
                engine.validate(
                        puzzlePayload,
                        validationPayload,
                        Map.of("pixels", oversizedPixels)
                )
        );

        for (@Nullable Object invalidValue :
                Arrays.asList(null, "true", 1, 0, 0.5)) {

            List<@Nullable Object> malformedPixels =
                    new ArrayList<>(validPixels);

            malformedPixels.set(0, invalidValue);

            assertFalse(
                    engine.validate(
                            puzzlePayload,
                            validationPayload,
                            Map.of("pixels", malformedPixels)
                    )
            );
        }
    }

    @Test
    void shouldAcceptLongIntegerBoardSize() {
        GeneratedPuzzle generated = engine.generate(
                new PuzzleContext(
                        42L,
                        Difficulty.NORMAL,
                        2,
                        Map.of()
                )
        );

        Map<String, Object> puzzlePayload =
                new HashMap<>(generated.puzzlePayload());

        int boardSize = assertInstanceOf(
                Integer.class,
                puzzlePayload.get("boardSize")
        );

        puzzlePayload.put("boardSize", (long) boardSize);

        List<Boolean> expected = calculateExpectedPixels(
                generated.puzzlePayload(),
                2
        );

        assertTrue(
                engine.validate(
                        puzzlePayload,
                        generated.validationPayload(),
                        Map.of("pixels", expected)
                )
        );
    }

    @Test
    void shouldProvideProgressiveHintsInSpanish() {
        for (int phase = 1; phase <= 4; phase++) {
            GeneratedPuzzle generated = engine.generate(
                    new PuzzleContext(
                            42L,
                            Difficulty.NORMAL,
                            phase,
                            Map.of()
                    )
            );

            Map<String, Object> puzzlePayload =
                    generated.puzzlePayload();

            Map<String, Object> validationPayload =
                    generated.validationPayload();

            List<Boolean> expected = calculateExpectedPixels(
                    puzzlePayload,
                    phase
            );

            int boardSize = assertInstanceOf(
                    Integer.class,
                    puzzlePayload.get("boardSize")
            );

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

            assertTrue(firstHint.contains("píxel"));
            assertFalse(secondHint.isBlank());

            assertNotEquals(firstHint, secondHint);

            for (int index = 0; index < expected.size(); index++) {
                int row = index / boardSize + 1;
                int column = index % boardSize + 1;

                String action = expected.get(index)
                        ? "activa"
                        : "desactiva";

                String expectedHint =
                        "Fila %d, columna %d: %s el píxel."
                                .formatted(row, column, action);

                String actualHint = engine.hint(
                        puzzlePayload,
                        validationPayload,
                        index + 3
                ).orElseThrow();

                assertEquals(expectedHint, actualHint);
            }

            assertTrue(
                    engine.hint(
                            puzzlePayload,
                            validationPayload,
                            expected.size() + 3
                    ).isEmpty()
            );
        }
    }

    @Test
    void shouldRejectInvalidHintLevel() {
        GeneratedPuzzle generated = engine.generate(
                new PuzzleContext(
                        42L,
                        Difficulty.NORMAL,
                        1,
                        Map.of()
                )
        );

        for (int invalidLevel : List.of(0, -1)) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> engine.hint(
                            generated.puzzlePayload(),
                            generated.validationPayload(),
                            invalidLevel
                    )
            );
        }
    }

    @Test
    void shouldRejectCorruptedInternalPuzzleData() {
        GeneratedPuzzle generated = engine.generate(
                new PuzzleContext(
                        42L,
                        Difficulty.NORMAL,
                        1,
                        Map.of()
                )
        );

        List<Boolean> expected = calculateExpectedPixels(
                generated.puzzlePayload(),
                1
        );

        Map<String, Object> corruptedPayload =
                new HashMap<>(generated.puzzlePayload());

        corruptedPayload.put("boardSize", -1);

        assertThrows(
                IllegalArgumentException.class,
                () -> engine.validate(
                        corruptedPayload,
                        generated.validationPayload(),
                        Map.of("pixels", expected)
                )
        );

        Map<String, Object> corruptedValidationPayload =
                Map.of("solutionPixels", List.of("invalid"));

        assertThrows(
                IllegalArgumentException.class,
                () -> engine.validate(
                        generated.puzzlePayload(),
                        corruptedValidationPayload,
                        Map.of("pixels", expected)
                )
        );
    }

    /**
     * Calculates the expected image directly from the public masks,
     * without relying on PixelMask or the engine's formula evaluation.
     */
    private List<Boolean> calculateExpectedPixels(
            Map<String, Object> payload,
            int phase
    ) {
        int boardSize = assertInstanceOf(
                Integer.class,
                payload.get("boardSize")
        );

        List<?> rawMasks = assertInstanceOf(
                List.class,
                payload.get("masks")
        );

        List<List<Boolean>> masks = new ArrayList<>();

        for (@Nullable Object rawMask : rawMasks) {
            masks.add(readPixels(rawMask));
        }

        List<Boolean> expected =
                new ArrayList<>(boardSize * boardSize);

        for (int index = 0; index < boardSize * boardSize; index++) {
            boolean a = masks.get(0).get(index);
            boolean b = masks.get(1).get(index);

            boolean result = switch (phase) {
                case 1 -> a || b;

                case 2 -> a != b;

                case 3 -> a == b;

                case 4 -> {
                    boolean c = masks.get(2).get(index);
                    boolean d = masks.get(3).get(index);

                    yield (a != b) && (c || d);
                }

                default -> throw new IllegalArgumentException(
                        "Unsupported test phase."
                );
            };

            expected.add(result);
        }

        return List.copyOf(expected);
    }

    private List<Boolean> readPixels(@Nullable Object rawPixels) {
        List<?> values = assertInstanceOf(
                List.class,
                rawPixels
        );

        List<Boolean> pixels = new ArrayList<>(values.size());

        for (@Nullable Object value : values) {
            pixels.add(
                    assertInstanceOf(Boolean.class, value)
            );
        }

        return List.copyOf(pixels);
    }

    private long[] generateTestSeeds() {
        long[] seeds = new long[103];

        seeds[0] = Long.MIN_VALUE;
        seeds[1] = Long.MAX_VALUE;
        seeds[2] = 0L;

        Random random = new Random(77445L);

        for (int index = 3; index < seeds.length; index++) {
            seeds[index] = random.nextLong();
        }

        return seeds;
    }
}