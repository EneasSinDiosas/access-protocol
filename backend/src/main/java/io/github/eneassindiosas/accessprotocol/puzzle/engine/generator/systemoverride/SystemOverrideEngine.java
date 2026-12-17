package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.systemoverride;

import io.github.eneassindiosas.accessprotocol.puzzle.engine.GeneratedPuzzle;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleContext;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleEngine;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import static io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.systemoverride.SwitchBoard.MAX_SIZE;
import static io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.systemoverride.SwitchBoard.MIN_SIZE;

/**
 * Generates solvable switch puzzles using reversible boolean
 * operations and deterministic randomization.
 */
@Component
@NullMarked
public class SystemOverrideEngine implements PuzzleEngine {

    private static final String TYPE = "SYSTEM_OVERRIDE";
    private static final String VERSION = "1";

    private static final int PHASE_COUNT = 4;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public String version() {
        return VERSION;
    }

    @Override
    public GeneratedPuzzle generate(PuzzleContext context) {
        Objects.requireNonNull(context);

        int size = resolveBoardSize(context);
        int tileCount = size * size;
        int pressCount = resolvePressCount(context);

        Random random = new Random(context.seed());

        SwitchBoard solvedBoard = SwitchBoard.solved(size);

        List<Integer> solutionPresses = generatePresses(
                tileCount,
                pressCount,
                random
        );

        SwitchBoard scrambledBoard = solvedBoard.applyPresses(
                solutionPresses
        );

        if (scrambledBoard.isSolved()) {
            solutionPresses.removeLast();

            scrambledBoard = solvedBoard.applyPresses(
                    solutionPresses
            );
        }

        solutionPresses.sort(Integer::compareTo);

        return new GeneratedPuzzle(
                Map.of(
                        "boardSize", size,
                        "states", scrambledBoard.states()
                ),
                Map.of(
                        "solutionPresses", List.copyOf(solutionPresses)
                )
        );
    }

    @Override
    public boolean validate(
            Map<String, Object> puzzlePayload,
            Map<String, Object> validationPayload,
            @Nullable Map<String, @Nullable Object> answer
    ) {
        Objects.requireNonNull(validationPayload);

        SwitchBoard originalBoard = readBoard(puzzlePayload);

        if (answer == null) {
            return false;
        }

        List<Integer> presses;

        try {
            presses = readPresses(
                    answer.get("presses"),
                    originalBoard.states().size()
            );
        } catch (IllegalArgumentException exception) {
            return false;
        }

        SwitchBoard resultingBoard = originalBoard.applyPresses(presses);

        return resultingBoard.isSolved();
    }

    @Override
    public Optional<String> hint(
            Map<String, Object> puzzlePayload,
            Map<String, Object> validationPayload,
            int hintLevel
    ) {
        Objects.requireNonNull(validationPayload);

        if (hintLevel < 1) {
            throw new IllegalArgumentException(
                    "Hint level must be greater than zero."
            );
        }

        SwitchBoard board = readBoard(puzzlePayload);

        if (hintLevel == 1) {
            return Optional.of(
                    "Cada interruptor cambia su propio estado y el de sus vecinos. "
                            + "Observa cómo se relacionan antes de pulsarlos."
            );
        }

        if (hintLevel == 2) {
            return Optional.of(
                    "Pulsar dos veces el mismo interruptor anula su efecto. "
                            + "El orden de las pulsaciones no altera el resultado final."
            );
        }

        List<Integer> solutionPresses = readPresses(
                validationPayload.get("solutionPresses"),
                board.states().size()
        );

        int solutionIndex = hintLevel - 3;

        if (solutionIndex >= solutionPresses.size()) {
            return Optional.empty();
        }

        int switchIndex = solutionPresses.get(solutionIndex);

        int row = switchIndex / board.size() + 1;
        int column = switchIndex % board.size() + 1;

        return Optional.of(
                ("Partiendo del estado inicial del panel, "
                        + "pulsa una vez el interruptor de la fila %d, columna %d.")
                        .formatted(row, column)
        );
    }

    private int resolveBoardSize(PuzzleContext context) {
        if (context.phaseNumber() > PHASE_COUNT) {
            throw new IllegalArgumentException(
                    "System Override supports four phases."
            );
        }

        int baseSize = switch (context.difficulty()) {
            case EASY -> 3;
            case NORMAL -> 4;
            case HARD -> 5;
        };

        return baseSize + context.phaseNumber() - 1;
    }

    private int resolvePressCount(PuzzleContext context) {
        int phase = context.phaseNumber();

        return switch (context.difficulty()) {
            case EASY -> 2 + phase - 1;
            case NORMAL -> 4 + (phase - 1) * 2;
            case HARD -> 6 + (phase - 1) * 3;
        };
    }

    /**
     * Selects distinct switches using a partial Fisher-Yates shuffle.
     */
    private List<Integer> generatePresses(
            int tileCount,
            int pressCount,
            Random random
    ) {
        List<Integer> candidates = new ArrayList<>(tileCount);

        for (int i = 0; i < tileCount; i++) {
            candidates.add(i);
        }

        for (int i = 0; i < pressCount; i++) {
            int randomIndex = i + random.nextInt(tileCount - i);

            Collections.swap(
                    candidates,
                    i,
                    randomIndex
            );
        }

        return new ArrayList<>(
                candidates.subList(0, pressCount)
        );
    }

    private SwitchBoard readBoard(Map<String, Object> puzzlePayload) {
        Objects.requireNonNull(puzzlePayload);

        int size = readInteger(
                puzzlePayload.get("boardSize")
        );

        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid switch board size."
            );
        }

        @Nullable Object rawStates = puzzlePayload.get("states");

        if (!(rawStates instanceof List<?> values)
                || values.size() != size * size) {

            throw new IllegalArgumentException(
                    "Invalid switch state list."
            );
        }

        List<Boolean> states = new ArrayList<>(values.size());

        for (@Nullable Object value : values) {
            if (!(value instanceof Boolean state)) {
                throw new IllegalArgumentException(
                        "Expected a boolean switch state."
                );
            }

            states.add(state);
        }

        return new SwitchBoard(size, states);
    }

    /**
     * Reads the final press parity, allowing each switch
     * to appear at most once.
     */
    private List<Integer> readPresses(
            @Nullable Object value,
            int tileCount
    ) {
        if (!(value instanceof List<?> values)
                || values.size() > tileCount) {

            throw new IllegalArgumentException(
                    "Invalid switch press list."
            );
        }

        List<Integer> presses = new ArrayList<>(values.size());
        Set<Integer> uniquePresses = new HashSet<>();

        for (@Nullable Object entry : values) {
            int index = readInteger(entry);

            if (index < 0 || index >= tileCount) {
                throw new IllegalArgumentException(
                        "Invalid switch index."
                );
            }

            if (!uniquePresses.add(index)) {
                throw new IllegalArgumentException(
                        "Duplicate switch index."
                );
            }

            presses.add(index);
        }

        return presses;
    }

    private static int readInteger(@Nullable Object value) {
        if (value instanceof Integer integer) {
            return integer;
        }

        if (value instanceof Long longValue
                && longValue >= Integer.MIN_VALUE
                && longValue <= Integer.MAX_VALUE) {

            return longValue.intValue();
        }

        throw new IllegalArgumentException(
                "Expected an integer value."
        );
    }
}