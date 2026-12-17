package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.powerrestoration;

import io.github.eneassindiosas.accessprotocol.puzzle.engine.GeneratedPuzzle;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleContext;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleEngine;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;

import static io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.powerrestoration.CircuitBoard.*;

/**
 * Generates solvable circuit puzzles with seeded generation,
 * increasing board dimensions and progressive hints.
 */
@Component
@NullMarked
public class PowerRestorationEngine implements PuzzleEngine {

    private static final String TYPE = "POWER_RESTORATION";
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

        Random random = new Random(context.seed());

        int sourceIndex = random.nextInt(tileCount);

        List<Integer> solution = generateConnectedCircuit(
                size,
                sourceIndex,
                random
        );

        List<Integer> scrambledTiles = scrambleCircuit(
                solution,
                random
        );

        CircuitBoard scrambledBoard = new CircuitBoard(
                size,
                scrambledTiles,
                sourceIndex
        );

        if (scrambledBoard.isPowered()) {
            scrambleTerminal(scrambledTiles);
        }

        return new GeneratedPuzzle(
                Map.of(
                        "boardSize", size,
                        "sourceIndex", sourceIndex,
                        "tiles", List.copyOf(scrambledTiles)
                ),
                Map.of(
                        "solution", solution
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

        CircuitBoard originalBoard = readBoard(puzzlePayload);

        if (answer == null) {
            return false;
        }

        List<Integer> rotations;

        try {
            rotations = readIntegerList(
                    answer.get("rotations"),
                    originalBoard.tiles().size()
            );
        } catch (IllegalArgumentException exception) {
            return false;
        }

        List<Integer> rotatedTiles = new ArrayList<>(
                originalBoard.tiles().size()
        );

        for (int i = 0; i < originalBoard.tiles().size(); i++) {
            int rotation = rotations.get(i);

            if (rotation < 0 || rotation > 3) {
                return false;
            }

            rotatedTiles.add(
                    rotateClockwise(
                            originalBoard.tiles().get(i),
                            rotation
                    )
            );
        }

        CircuitBoard rotatedBoard = new CircuitBoard(
                originalBoard.size(),
                rotatedTiles,
                originalBoard.sourceIndex()
        );

        return rotatedBoard.isPowered();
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

        CircuitBoard board = readBoard(puzzlePayload);

        if (hintLevel == 1) {
            return Optional.of(
                    "Empieza por los bordes. Ninguna conexión debe salir del tablero."
            );
        }

        if (hintLevel == 2) {
            return Optional.of(
                    "Cada conexión debe coincidir con una de la pieza contigua. "
                            + "Sigue el circuito desde la fuente de alimentación."
            );
        }

        int tileIndex = hintLevel - 3;

        if (tileIndex >= board.tiles().size()) {
            return Optional.empty();
        }

        List<Integer> solution = readIntegerList(
                validationPayload.get("solution"),
                board.tiles().size()
        );

        int row = tileIndex / board.size() + 1;
        int column = tileIndex % board.size() + 1;

        String directions = describeConnections(
                solution.get(tileIndex)
        );

        return Optional.of(
                "Fila %d, columna %d: orienta la pieza para que sus conexiones "
                        .concat("apunten hacia las siguientes direcciones: %s.")
                        .formatted(row, column, directions)
        );
    }

    private int resolveBoardSize(PuzzleContext context) {
        if (context.phaseNumber() > PHASE_COUNT) {
            throw new IllegalArgumentException(
                    "Power Restoration supports four phases."
            );
        }

        int baseSize = switch (context.difficulty()) {
            case EASY -> 3;
            case NORMAL -> 4;
            case HARD -> 5;
        };

        return baseSize + context.phaseNumber() - 1;
    }

    /**
     * Builds a random spanning tree using depth-first search,
     * ensuring that every tile is connected to the power source.
     */
    private List<Integer> generateConnectedCircuit(
            int size,
            int sourceIndex,
            Random random
    ) {
        int tileCount = size * size;

        int[] connections = new int[tileCount];
        boolean[] visited = new boolean[tileCount];

        Deque<Integer> path = new ArrayDeque<>();

        visited[sourceIndex] = true;
        path.push(sourceIndex);

        while (!path.isEmpty()) {
            int current = path.getFirst();

            List<Integer> availableDirections = new ArrayList<>(4);

            for (int direction = NORTH;
                 direction <= WEST;
                 direction <<= 1) {

                int neighbor = neighborIndex(
                        size,
                        current,
                        direction
                );

                if (neighbor != -1 && !visited[neighbor]) {
                    availableDirections.add(direction);
                }
            }

            if (availableDirections.isEmpty()) {
                path.pop();
                continue;
            }

            int direction = availableDirections.get(
                    random.nextInt(availableDirections.size())
            );

            int neighbor = neighborIndex(
                    size,
                    current,
                    direction
            );

            connections[current] |= direction;
            connections[neighbor] |= opposite(direction);

            visited[neighbor] = true;
            path.push(neighbor);
        }

        return Arrays.stream(connections)
                .boxed()
                .toList();
    }

    private List<Integer> scrambleCircuit(
            List<Integer> solution,
            Random random
    ) {
        List<Integer> scrambled = new ArrayList<>(
                solution.size()
        );

        for (int tile : solution) {
            scrambled.add(
                    rotateClockwise(tile, random.nextInt(4))
            );
        }

        return scrambled;
    }

    /**
     * Prevents an initially solved board by rotating a terminal tile.
     */
    private void scrambleTerminal(List<Integer> tiles) {
        for (int i = 0; i < tiles.size(); i++) {
            int tile = tiles.get(i);

            if (Integer.bitCount(tile) == 1) {
                tiles.set(i, rotateClockwise(tile, 1));
                return;
            }
        }

        throw new IllegalStateException(
                "The generated circuit has no terminal tiles."
        );
    }

    private CircuitBoard readBoard(Map<String, Object> puzzlePayload) {
        Objects.requireNonNull(puzzlePayload);

        int size = readInteger(
                puzzlePayload.get("boardSize")
        );

        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid circuit board size."
            );
        }

        int sourceIndex = readInteger(
                puzzlePayload.get("sourceIndex")
        );

        List<Integer> tiles = readIntegerList(
                puzzlePayload.get("tiles"),
                size * size
        );

        return new CircuitBoard(
                size,
                tiles,
                sourceIndex
        );
    }

    private static List<Integer> readIntegerList(
            @Nullable Object value,
            int expectedSize
    ) {
        if (!(value instanceof List<?> values)
                || values.size() != expectedSize) {

            throw new IllegalArgumentException(
                    "Invalid circuit data list."
            );
        }

        List<Integer> integers = new ArrayList<>(expectedSize);

        for (@Nullable Object entry : values) {
            integers.add(readInteger(entry));
        }

        return integers;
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

    private String describeConnections(int mask) {
        List<String> directions = new ArrayList<>(4);

        if ((mask & NORTH) != 0) {
            directions.add("norte");
        }

        if ((mask & SOUTH) != 0) {
            directions.add("sur");
        }

        if ((mask & EAST) != 0) {
            directions.add("este");
        }

        if ((mask & WEST) != 0) {
            directions.add("oeste");
        }

        return String.join(", ", directions);
    }
}
