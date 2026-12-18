package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.firewallescape;

import org.jspecify.annotations.NullMarked;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Represents a maze with directional passages, collectible keys,
 * traps and an exit that requires all keys to be collected.
 */
@NullMarked
record MazeBoard(
        int size,
        List<Integer> passages,
        int startIndex,
        int exitIndex,
        Set<Integer> keyIndices,
        Set<Integer> trapIndices
) {

    static final int NORTH = 1;
    static final int EAST = 2;
    static final int SOUTH = 4;
    static final int WEST = 8;

    static final int MIN_SIZE = 4;
    static final int MAX_SIZE = 9;

    private static final int ALL_PASSAGES = 15;

    MazeBoard {
        Objects.requireNonNull(passages);
        Objects.requireNonNull(keyIndices);
        Objects.requireNonNull(trapIndices);

        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid maze dimensions."
            );
        }

        passages = List.copyOf(passages);
        keyIndices = Set.copyOf(keyIndices);
        trapIndices = Set.copyOf(trapIndices);

        int cellCount = size * size;

        if (passages.size() != cellCount) {
            throw new IllegalArgumentException(
                    "Maze cell count must match its dimensions."
            );
        }

        validateIndex(startIndex, cellCount);
        validateIndex(exitIndex, cellCount);

        if (startIndex == exitIndex) {
            throw new IllegalArgumentException(
                    "Maze start and exit must be different."
            );
        }

        if (keyIndices.isEmpty()) {
            throw new IllegalArgumentException(
                    "The maze must contain at least one key."
            );
        }

        for (int index : keyIndices) {
            validateIndex(index, cellCount);

            if (index == startIndex || index == exitIndex) {
                throw new IllegalArgumentException(
                        "Keys cannot occupy the start or exit."
                );
            }
        }

        for (int index : trapIndices) {
            validateIndex(index, cellCount);

            if (index == startIndex || index == exitIndex) {
                throw new IllegalArgumentException(
                        "Traps cannot occupy the start or exit."
                );
            }
        }

        if (!Collections.disjoint(keyIndices, trapIndices)) {
            throw new IllegalArgumentException(
                    "Keys and traps cannot occupy the same cell."
            );
        }

        validatePassages(size, passages);
    }

    /**
     * Validates every movement and requires all keys to be collected
     * before reaching the exit, without entering any trap.
     */
    boolean isValidRoute(List<Integer> route) {
        Objects.requireNonNull(route);

        if (route.size() < 2
                || route.getFirst() != startIndex
                || route.getLast() != exitIndex) {

            return false;
        }

        Set<Integer> collectedKeys = new HashSet<>();

        for (int i = 1; i < route.size(); i++) {
            int previous = route.get(i - 1);
            int current = route.get(i);

            if (!canMove(previous, current)) {
                return false;
            }

            if (trapIndices.contains(current)) {
                return false;
            }

            if (keyIndices.contains(current)) {
                collectedKeys.add(current);
            }

            if (current == exitIndex) {
                return i == route.size() - 1
                        && collectedKeys.containsAll(keyIndices);
            }
        }

        return false;
    }

    boolean canMove(int fromIndex, int toIndex) {
        if (fromIndex < 0 || fromIndex >= passages.size()
                || toIndex < 0 || toIndex >= passages.size()) {

            return false;
        }

        return neighbors(fromIndex).contains(toIndex);
    }

    List<Integer> neighbors(int index) {
        validateIndex(index, passages.size());

        List<Integer> neighbors = new ArrayList<>(4);

        int mask = passages.get(index);

        for (int direction = NORTH;
             direction <= WEST;
             direction <<= 1) {

            if ((mask & direction) == 0) {
                continue;
            }

            int neighbor = neighborIndex(
                    size,
                    index,
                    direction
            );

            if (neighbor != -1) {
                neighbors.add(neighbor);
            }
        }

        return List.copyOf(neighbors);
    }

    static int neighborIndex(int size, int index, int direction) {
        int row = index / size;
        int column = index % size;

        return switch (direction) {
            case NORTH -> row > 0 ? index - size : -1;
            case EAST -> column < size - 1 ? index + 1 : -1;
            case SOUTH -> row < size - 1 ? index + size : -1;
            case WEST -> column > 0 ? index - 1 : -1;
            default -> throw new IllegalArgumentException(
                    "Invalid maze direction."
            );
        };
    }

    static int opposite(int direction) {
        return switch (direction) {
            case NORTH -> SOUTH;
            case EAST -> WEST;
            case SOUTH -> NORTH;
            case WEST -> EAST;
            default -> throw new IllegalArgumentException(
                    "Invalid maze direction."
            );
        };
    }

    /**
     * Ensures every open passage connects two adjacent cells
     * and has a corresponding passage in the opposite direction.
     */
    private static void validatePassages(
            int size,
            List<Integer> passages
    ) {
        for (int index = 0; index < passages.size(); index++) {
            int mask = passages.get(index);

            if (mask < 1 || mask > ALL_PASSAGES) {
                throw new IllegalArgumentException(
                        "Invalid maze passage mask."
                );
            }

            for (int direction = NORTH;
                 direction <= WEST;
                 direction <<= 1) {

                if ((mask & direction) == 0) {
                    continue;
                }

                int neighbor = neighborIndex(
                        size,
                        index,
                        direction
                );

                if (neighbor == -1) {
                    throw new IllegalArgumentException(
                            "Maze passage extends outside the board."
                    );
                }

                if ((passages.get(neighbor) & opposite(direction)) == 0) {
                    throw new IllegalArgumentException(
                            "Maze passages must be reciprocal."
                    );
                }
            }
        }
    }

    private static void validateIndex(int index, int cellCount) {
        if (index < 0 || index >= cellCount) {
            throw new IllegalArgumentException(
                    "Invalid maze cell index."
            );
        }
    }
}