package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.echoharmony;

import io.github.eneassindiosas.accessprotocol.puzzle.engine.GeneratedPuzzle;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleContext;
import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@NullMarked
class EchoHarmonyEngineTests {

    private final EchoHarmonyEngine engine =
            new EchoHarmonyEngine();

    @Test
    void shouldSolveAllPhasesUsingOnlyPublicClues() {
        for (Difficulty difficulty : Difficulty.values()) {
            for (int phase = 1; phase <= 4; phase++) {
                for (long seed = -50; seed < 50; seed++) {
                    GeneratedPuzzle puzzle = generate(
                            seed,
                            difficulty,
                            phase
                    );

                    Map<String, Object> payload =
                            puzzle.puzzlePayload();

                    List<Integer> notes = solve(payload, phase);

                    assertEquals(
                            payload.get("length"),
                            notes.size()
                    );

                    assertFalse(payload.containsKey("solutionNotes"));
                    assertFalse(payload.containsKey("seed"));

                    assertTrue(engine.validate(
                            payload,
                            puzzle.validationPayload(),
                            Map.of("notes", notes)
                    ));
                }
            }
        }
    }

    @Test
    void shouldBeReproducibleAndVaryPublicClues() {
        for (Difficulty difficulty : Difficulty.values()) {
            for (int phase = 1; phase <= 4; phase++) {
                Set<Map<String, Object>> visiblePuzzles =
                        new HashSet<>();

                for (long seed = 0; seed < 20; seed++) {
                    GeneratedPuzzle first = generate(
                            seed,
                            difficulty,
                            phase
                    );

                    assertEquals(
                            first,
                            generate(seed, difficulty, phase)
                    );

                    visiblePuzzles.add(first.puzzlePayload());
                }

                assertTrue(visiblePuzzles.size() > 1);
            }
        }
    }

    @Test
    void shouldIncreaseMelodyLengthWithDifficulty() {
        for (int phase = 1; phase <= 4; phase++) {
            int easy = integer(
                    generate(7, Difficulty.EASY, phase)
                            .puzzlePayload().get("length")
            );

            int normal = integer(
                    generate(7, Difficulty.NORMAL, phase)
                            .puzzlePayload().get("length")
            );

            int hard = integer(
                    generate(7, Difficulty.HARD, phase)
                            .puzzlePayload().get("length")
            );

            assertTrue(easy < normal && normal < hard);
        }
    }

    @Test
    void shouldRejectIncorrectAndMalformedAnswers() {
        GeneratedPuzzle puzzle = generate(
                42,
                Difficulty.NORMAL,
                1
        );

        List<Integer> correct = solve(
                puzzle.puzzlePayload(),
                1
        );

        List<Integer> incorrect =
                new ArrayList<>(correct);

        incorrect.set(
                0,
                (incorrect.getFirst() + 1) % 7
        );

        assertFalse(validate(
                puzzle,
                Map.of("notes", incorrect)
        ));

        assertFalse(validate(puzzle, null));
        assertFalse(validate(puzzle, Map.of()));

        assertFalse(validate(
                puzzle,
                Map.of("notes", "invalid")
        ));

        assertFalse(validate(
                puzzle,
                Map.of("notes", List.of())
        ));

        List<@Nullable Object> malformed =
                new ArrayList<>(correct);

        for (@Nullable Object invalid : Arrays.asList(
                null,
                -1,
                7,
                1.5,
                "1",
                Long.MAX_VALUE
        )) {
            malformed.set(0, invalid);

            assertFalse(validate(
                    puzzle,
                    Map.of("notes", malformed)
            ));
        }
    }

    @Test
    void shouldAcceptJsonIntegerRepresentations() {
        GeneratedPuzzle puzzle = generate(
                42,
                Difficulty.HARD,
                4
        );

        List<Long> notes = solve(
                puzzle.puzzlePayload(),
                4
        ).stream()
                .map(Integer::longValue)
                .toList();

        assertTrue(validate(
                puzzle,
                Map.of("notes", notes)
        ));
    }

    @Test
    void shouldProvideProgressiveHints() {
        for (int phase = 1; phase <= 4; phase++) {
            GeneratedPuzzle puzzle = generate(
                    42,
                    Difficulty.NORMAL,
                    phase
            );

            assertTrue(hint(puzzle, 1).isPresent());
            assertTrue(hint(puzzle, 2).isPresent());
            assertTrue(hint(puzzle, 3).isPresent());

            int length = integer(
                    puzzle.puzzlePayload().get("length")
            );

            assertTrue(hint(puzzle, length + 2).isPresent());
            assertTrue(hint(puzzle, length + 3).isEmpty());

            assertThrows(
                    IllegalArgumentException.class,
                    () -> hint(puzzle, 0)
            );
        }
    }

    @Test
    void shouldRejectUnsupportedPhase() {
        assertThrows(
                IllegalArgumentException.class,
                () -> generate(1, Difficulty.NORMAL, 5)
        );
    }

    private List<Integer> solve(
            Map<String, Object> payload,
            int phase
    ) {
        return switch (phase) {
            case 1 -> solveEcho(payload);
            case 2 -> solveSilences(payload);
            case 3 -> solveFragments(payload);
            case 4 -> solveDuet(payload);
            default -> throw new IllegalArgumentException(
                    "Invalid test phase."
            );
        };
    }

    private List<Integer> solveEcho(
            Map<String, Object> payload
    ) {
        int shift = integer(payload.get("shift"));

        return integers(payload.get("referenceMelody"))
                .stream()
                .map(note -> (note + shift + 7) % 7)
                .toList();
    }

    private List<Integer> solveSilences(
            Map<String, Object> payload
    ) {
        List<Integer> partial =
                integers(payload.get("partialMelody"));

        List<Integer> steps =
                integers(payload.get("steps"));

        assertEquals(partial.size() - 1, steps.size());
        assertTrue(partial.getFirst() >= 0);
        assertTrue(partial.contains(-1));

        List<Integer> solution = new ArrayList<>();

        solution.add(partial.getFirst());

        for (int i = 1; i < partial.size(); i++) {
            int next = (
                    solution.getLast()
                            + steps.get(i - 1)
                            + 7
            ) % 7;

            if (partial.get(i) != -1) {
                assertEquals(
                        next,
                        partial.get(i).intValue()
                );
            }

            solution.add(next);
        }

        return solution;
    }

    private List<Integer> solveFragments(
            Map<String, Object> payload
    ) {
        List<List<Integer>> fragments =
                groups(payload.get("fragments"));

        List<List<Integer>> starts = fragments.stream()
                .filter(fragment -> fragments.stream().noneMatch(
                        other -> other.subList(1, 3)
                                .equals(fragment.subList(0, 2))
                ))
                .toList();

        assertEquals(1, starts.size());

        List<Integer> solution =
                new ArrayList<>(starts.getFirst());

        List<List<Integer>> remaining =
                new ArrayList<>(fragments);

        remaining.remove(starts.getFirst());

        while (!remaining.isEmpty()) {
            List<Integer> tail = solution.subList(
                    solution.size() - 2,
                    solution.size()
            );

            List<List<Integer>> next = remaining.stream()
                    .filter(fragment ->
                            tail.equals(fragment.subList(0, 2))
                    )
                    .toList();

            assertEquals(1, next.size());

            List<Integer> fragment = next.getFirst();

            solution.add(fragment.getLast());
            remaining.remove(fragment);
        }

        return solution;
    }

    private List<Integer> solveDuet(
            Map<String, Object> payload
    ) {
        List<List<Integer>> firstVoice =
                groups(payload.get("firstVoice"));

        List<List<Integer>> secondVoice =
                groups(payload.get("secondVoice"));

        assertEquals(
                firstVoice.size(),
                secondVoice.size()
        );

        List<Integer> solution = new ArrayList<>();

        for (int i = 0; i < firstVoice.size(); i++) {
            List<Integer> common = firstVoice.get(i)
                    .stream()
                    .filter(secondVoice.get(i)::contains)
                    .toList();

            assertEquals(1, common.size());

            solution.add(common.getFirst());
        }

        return solution;
    }

    private int integer(@Nullable Object value) {
        return assertInstanceOf(Integer.class, value);
    }

    private List<Integer> integers(
            @Nullable Object value
    ) {
        List<?> list = assertInstanceOf(List.class, value);

        return list.stream()
                .map(this::integer)
                .toList();
    }

    private List<List<Integer>> groups(
            @Nullable Object value
    ) {
        List<?> list = assertInstanceOf(List.class, value);

        return list.stream()
                .map(this::integers)
                .toList();
    }

    private GeneratedPuzzle generate(
            long seed,
            Difficulty difficulty,
            int phase
    ) {
        return engine.generate(
                new PuzzleContext(
                        seed,
                        difficulty,
                        phase,
                        Map.of()
                )
        );
    }

    private boolean validate(
            GeneratedPuzzle puzzle,
            @Nullable Map<String, @Nullable Object> answer
    ) {
        return engine.validate(
                puzzle.puzzlePayload(),
                puzzle.validationPayload(),
                answer
        );
    }

    private Optional<String> hint(
            GeneratedPuzzle puzzle,
            int level
    ) {
        return engine.hint(
                puzzle.puzzlePayload(),
                puzzle.validationPayload(),
                level
        );
    }
}