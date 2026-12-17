package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.systemoverride;

import org.jspecify.annotations.NullMarked;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Represents a switch panel where each activation toggles
 * the selected switch and its orthogonal neighbors.
 */
@NullMarked
record SwitchBoard(
        int size,
        List<Boolean> states
) {

    static final int MIN_SIZE = 3;
    static final int MAX_SIZE = 8;

    SwitchBoard {
        Objects.requireNonNull(states, "Switch states must not be null.");

        validateSize(size);

        states = List.copyOf(states);

        if (states.size() != size * size) {
            throw new IllegalArgumentException(
                    "Switch count must match the board dimensions."
            );
        }
    }

    static SwitchBoard solved(int size) {
        validateSize(size);

        return new SwitchBoard(
                size,
                Collections.nCopies(size * size, true)
        );
    }

    /**
     * Applies switch activations without modifying the original board.
     * Activating the same switch twice cancels its effect.
     */
    SwitchBoard applyPresses(List<Integer> presses) {
        Objects.requireNonNull(presses, "Switch presses must not be null.");

        List<Boolean> updatedStates = new ArrayList<>(states);

        for (int index : List.copyOf(presses)) {
            if (index < 0 || index >= states.size()) {
                throw new IllegalArgumentException(
                        "Invalid switch index."
                );
            }

            int row = index / size;
            int column = index % size;

            toggle(updatedStates, index);

            if (row > 0) {
                toggle(updatedStates, index - size);
            }

            if (row < size - 1) {
                toggle(updatedStates, index + size);
            }

            if (column > 0) {
                toggle(updatedStates, index - 1);
            }

            if (column < size - 1) {
                toggle(updatedStates, index + 1);
            }
        }

        return new SwitchBoard(size, updatedStates);
    }

    boolean isSolved() {
        return states.stream().allMatch(Boolean::booleanValue);
    }

    private static void toggle(List<Boolean> states, int index) {
        states.set(index, !states.get(index));
    }

    private static void validateSize(int size) {
        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid switch board size."
            );
        }
    }
}