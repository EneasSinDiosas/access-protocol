package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.powerrestoration;

import org.jspecify.annotations.NullMarked;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;
import java.util.Queue;

/**
 * Represents a circuit board and evaluates connectivity
 * between its power source and all circuit tiles.
 */
@NullMarked
record CircuitBoard(
        int size,
        List<Integer> tiles,
        int sourceIndex
) {

    static final int NORTH = 1;
    static final int EAST = 2;
    static final int SOUTH = 4;
    static final int WEST = 8;

    static final int MIN_SIZE = 3;
    static final int MAX_SIZE = 8;

    private static final int ALL_CONNECTIONS = 15;

    CircuitBoard {
        Objects.requireNonNull(tiles, "Circuit tiles must not be null.");

        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid circuit board size."
            );
        }

        tiles = List.copyOf(tiles);

        if (tiles.size() != size * size) {
            throw new IllegalArgumentException(
                    "Tile count must match the board dimensions."
            );
        }

        if (sourceIndex < 0 || sourceIndex >= tiles.size()) {
            throw new IllegalArgumentException(
                    "Invalid power source index."
            );
        }

        for (int tile : tiles) {
            if (tile < 1 || tile > ALL_CONNECTIONS) {
                throw new IllegalArgumentException(
                        "Invalid circuit tile mask."
                );
            }
        }
    }

    /**
     * Rotates a tile clockwise using its four directional bits.
     */
    static int rotateClockwise(int mask, int quarterTurns) {
        if (mask < 1 || mask > ALL_CONNECTIONS) {
            throw new IllegalArgumentException(
                    "Invalid circuit tile mask."
            );
        }

        if (quarterTurns < 0 || quarterTurns > 3) {
            throw new IllegalArgumentException(
                    "Quarter turns must be between 0 and 3."
            );
        }

        int rotated = mask;

        for (int i = 0; i < quarterTurns; i++) {
            rotated = ((rotated << 1) | (rotated >> 3))
                    & ALL_CONNECTIONS;
        }

        return rotated;
    }

    static int opposite(int direction) {
        return switch (direction) {
            case NORTH -> SOUTH;
            case EAST -> WEST;
            case SOUTH -> NORTH;
            case WEST -> EAST;
            default -> throw new IllegalArgumentException(
                    "Invalid circuit direction."
            );
        };
    }

    /**
     * Returns the neighboring tile index, or -1 if the connection
     * would extend beyond the board.
     */
    static int neighborIndex(int size, int index, int direction) {
        int row = index / size;
        int column = index % size;

        return switch (direction) {
            case NORTH -> row > 0 ? index - size : -1;
            case EAST -> column < size - 1 ? index + 1 : -1;
            case SOUTH -> row < size - 1 ? index + size : -1;
            case WEST -> column > 0 ? index - 1 : -1;
            default -> throw new IllegalArgumentException(
                    "Invalid circuit direction."
            );
        };
    }

    /**
     * A circuit is powered when every tile is reachable from the
     * source and all connections are reciprocal and within bounds.
     */
    boolean isPowered() {
        boolean[] visited = new boolean[tiles.size()];
        Queue<Integer> pending = new ArrayDeque<>();

        visited[sourceIndex] = true;
        pending.add(sourceIndex);

        int poweredTiles = 0;

        while (!pending.isEmpty()) {
            int current = pending.remove();
            int mask = tiles.get(current);

            poweredTiles++;

            for (int direction = NORTH;
                 direction <= WEST;
                 direction <<= 1) {

                if ((mask & direction) == 0) {
                    continue;
                }

                int neighbor = neighborIndex(
                        size,
                        current,
                        direction
                );

                if (neighbor == -1) {
                    return false;
                }

                int neighborMask = tiles.get(neighbor);

                if ((neighborMask & opposite(direction)) == 0) {
                    return false;
                }

                if (!visited[neighbor]) {
                    visited[neighbor] = true;
                    pending.add(neighbor);
                }
            }
        }

        return poweredTiles == tiles.size();
    }
}