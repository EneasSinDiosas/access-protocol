package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.firewallescape;

import io.github.eneassindiosas.accessprotocol.puzzle.engine.GeneratedPuzzle;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleContext;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleEngine;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import static io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.firewallescape.MazeBoard.*;

/**
 * Generates solvable mazes with collectible keys, protected routes,
 * traps and progressive difficulty.
 */
@Component
@NullMarked
public class FirewallEscapeEngine implements PuzzleEngine {

    private static final String TYPE = "FIREWALL_ESCAPE";
    private static final String VERSION = "1";

    private static final int PHASE_COUNT = 4;
    private static final int MAX_ROUTE_LENGTH = 4096;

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
        int startIndex = 0;

        Random random = new Random(context.seed());

        int reservedTrap = random.nextBoolean()
                ? size - 1
                : size * (size - 1);

        List<Integer> passages = generateMaze(
                size,
                startIndex,
                reservedTrap,
                random
        );

        MazeSearch initialSearch = search(
                size,
                passages,
                startIndex,
                Set.of(reservedTrap)
        );

        int exitIndex = initialSearch.farthest();

        List<Integer> directPath = pathTo(
                initialSearch,
                exitIndex
        );

        List<Integer> keys = chooseKeys(
                passages.size(),
                startIndex,
                exitIndex,
                reservedTrap,
                directPath,
                resolveKeyCount(context),
                random
        );

        List<Integer> solutionRoute = buildSolutionRoute(
                size,
                passages,
                startIndex,
                exitIndex,
                reservedTrap,
                keys
        );

        List<Integer> traps = chooseTraps(
                passages.size(),
                reservedTrap,
                solutionRoute,
                resolveTrapCount(context),
                random
        );

        MazeBoard board = new MazeBoard(
                size,
                passages,
                startIndex,
                exitIndex,
                Set.copyOf(keys),
                Set.copyOf(traps)
        );

        if (!board.isValidRoute(solutionRoute)) {
            throw new IllegalStateException(
                    "Generated maze has no valid solution route."
            );
        }

        return new GeneratedPuzzle(
                Map.of(
                        "boardSize", size,
                        "passages", passages,
                        "startIndex", startIndex,
                        "exitIndex", exitIndex,
                        "keyIndices", List.copyOf(keys),
                        "trapIndices", List.copyOf(traps)
                ),
                Map.of(
                        "solutionRoute", List.copyOf(solutionRoute)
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

        MazeBoard board = readBoard(puzzlePayload);

        if (answer == null) {
            return false;
        }

        List<Integer> route;

        try {
            route = readIntegerList(
                    answer.get("route"),
                    MAX_ROUTE_LENGTH
            );
        } catch (IllegalArgumentException exception) {
            return false;
        }

        return board.isValidRoute(route);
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

        MazeBoard board = readBoard(puzzlePayload);

        if (hintLevel == 1) {
            return Optional.of(
                    "La salida permanecerá bloqueada hasta que hayas "
                            + "recogido todas las claves de acceso."
            );
        }

        if (hintLevel == 2) {
            return Optional.of(
                    "Explora las ramificaciones del laberinto. "
                            + "No todos los caminos sin salida son inútiles, "
                            + "pero debes evitar las trampas."
            );
        }

        List<Integer> solutionRoute = readIntegerList(
                validationPayload.get("solutionRoute"),
                MAX_ROUTE_LENGTH
        );

        int stepIndex = hintLevel - 3;

        if (stepIndex >= solutionRoute.size() - 1) {
            return Optional.empty();
        }

        int from = solutionRoute.get(stepIndex);
        int to = solutionRoute.get(stepIndex + 1);

        int row = from / board.size() + 1;
        int column = from % board.size() + 1;

        String direction = describeMovement(
                board.size(),
                from,
                to
        );

        return Optional.of(
                ("Paso %d del recorrido sugerido: desde la fila %d, "
                        + "columna %d, muévete hacia el %s.")
                        .formatted(
                                stepIndex + 1,
                                row,
                                column,
                                direction
                        )
        );
    }

    private int resolveBoardSize(PuzzleContext context) {
        if (context.phaseNumber() > PHASE_COUNT) {
            throw new IllegalArgumentException(
                    "Firewall Escape supports four phases."
            );
        }

        int baseSize = switch (context.difficulty()) {
            case EASY -> 4;
            case NORMAL -> 5;
            case HARD -> 6;
        };

        return baseSize + context.phaseNumber() - 1;
    }

    private int resolveKeyCount(PuzzleContext context) {
        int baseCount = switch (context.difficulty()) {
            case EASY -> 1;
            case NORMAL -> 2;
            case HARD -> 3;
        };

        return baseCount + (context.phaseNumber() - 1) / 2;
    }

    private int resolveTrapCount(PuzzleContext context) {
        int baseCount = switch (context.difficulty()) {
            case EASY -> 1;
            case NORMAL -> 2;
            case HARD -> 3;
        };

        return baseCount + context.phaseNumber() - 1;
    }

    /**
     * Builds a connected maze using randomized depth-first search.
     * One corner is reserved and attached as a trap dead end.
     */
    private List<Integer> generateMaze(
            int size,
            int startIndex,
            int reservedTrap,
            Random random
    ) {
        int cellCount = size * size;

        int[] passages = new int[cellCount];
        boolean[] visited = new boolean[cellCount];

        Deque<Integer> path = new ArrayDeque<>();

        visited[startIndex] = true;
        visited[reservedTrap] = true;

        path.push(startIndex);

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

            passages[current] |= direction;
            passages[neighbor] |= opposite(direction);

            visited[neighbor] = true;
            path.push(neighbor);
        }

        List<Integer> trapDirections = new ArrayList<>(2);

        for (int direction = NORTH;
             direction <= WEST;
             direction <<= 1) {

            if (neighborIndex(size, reservedTrap, direction) != -1) {
                trapDirections.add(direction);
            }
        }

        int trapDirection = trapDirections.get(
                random.nextInt(trapDirections.size())
        );

        int trapNeighbor = neighborIndex(
                size,
                reservedTrap,
                trapDirection
        );

        passages[reservedTrap] |= trapDirection;
        passages[trapNeighbor] |= opposite(trapDirection);

        return Arrays.stream(passages)
                .boxed()
                .toList();
    }

    /**
     * Explores accessible cells using breadth-first search,
     * recording predecessors for shortest-path reconstruction.
     */
    private MazeSearch search(
            int size,
            List<Integer> passages,
            int startIndex,
            Set<Integer> blocked
    ) {
        int[] predecessors = new int[passages.size()];

        Arrays.fill(predecessors, -1);

        Deque<Integer> pending = new ArrayDeque<>();

        predecessors[startIndex] = startIndex;
        pending.addLast(startIndex);

        int farthest = startIndex;

        while (!pending.isEmpty()) {
            int current = pending.removeFirst();

            farthest = current;

            int mask = passages.get(current);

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

                if (neighbor == -1
                        || blocked.contains(neighbor)
                        || predecessors[neighbor] != -1) {

                    continue;
                }

                predecessors[neighbor] = current;
                pending.addLast(neighbor);
            }
        }

        return new MazeSearch(predecessors, farthest);
    }

    private List<Integer> pathTo(
            MazeSearch search,
            int target
    ) {
        int[] predecessors = search.predecessors();

        if (predecessors[target] == -1) {
            throw new IllegalStateException(
                    "Maze target is unreachable."
            );
        }

        List<Integer> path = new ArrayList<>();

        int current = target;

        while (true) {
            path.add(current);

            int previous = predecessors[current];

            if (previous == current) {
                break;
            }

            current = previous;
        }

        Collections.reverse(path);

        return path;
    }

    /**
     * Prefers keys outside the direct route to encourage exploration.
     */
    private List<Integer> chooseKeys(
            int cellCount,
            int startIndex,
            int exitIndex,
            int reservedTrap,
            List<Integer> directPath,
            int keyCount,
            Random random
    ) {
        Set<Integer> directPathCells = new HashSet<>(directPath);

        List<Integer> sideCandidates = new ArrayList<>();
        List<Integer> mainCandidates = new ArrayList<>();

        for (int index = 0; index < cellCount; index++) {
            if (index == startIndex
                    || index == exitIndex
                    || index == reservedTrap) {

                continue;
            }

            if (directPathCells.contains(index)) {
                mainCandidates.add(index);
            } else {
                sideCandidates.add(index);
            }
        }

        Collections.shuffle(sideCandidates, random);
        Collections.shuffle(mainCandidates, random);

        sideCandidates.addAll(mainCandidates);

        return List.copyOf(
                sideCandidates.subList(0, keyCount)
        );
    }

    /**
     * Constructs a route through every key before reaching the exit.
     */
    private List<Integer> buildSolutionRoute(
            int size,
            List<Integer> passages,
            int startIndex,
            int exitIndex,
            int reservedTrap,
            List<Integer> keys
    ) {
        List<Integer> route = new ArrayList<>();

        route.add(startIndex);

        int current = startIndex;

        Set<Integer> blockedUntilExit = Set.of(
                reservedTrap,
                exitIndex
        );

        for (int key : keys) {
            MazeSearch keySearch = search(
                    size,
                    passages,
                    current,
                    blockedUntilExit
            );

            List<Integer> segment = pathTo(
                    keySearch,
                    key
            );

            route.addAll(
                    segment.subList(1, segment.size())
            );

            current = key;
        }

        MazeSearch exitSearch = search(
                size,
                passages,
                current,
                Set.of(reservedTrap)
        );

        List<Integer> finalSegment = pathTo(
                exitSearch,
                exitIndex
        );

        route.addAll(
                finalSegment.subList(1, finalSegment.size())
        );

        return List.copyOf(route);
    }

    /**
     * Places traps exclusively outside the protected solution route.
     */
    private List<Integer> chooseTraps(
            int cellCount,
            int reservedTrap,
            List<Integer> solutionRoute,
            int requestedTrapCount,
            Random random
    ) {
        Set<Integer> protectedCells = new HashSet<>(solutionRoute);

        List<Integer> candidates = new ArrayList<>();

        for (int index = 0; index < cellCount; index++) {
            if (index != reservedTrap
                    && !protectedCells.contains(index)) {

                candidates.add(index);
            }
        }

        Collections.shuffle(candidates, random);

        List<Integer> traps = new ArrayList<>();

        traps.add(reservedTrap);

        int additionalTrapCount = Math.min(
                requestedTrapCount - 1,
                candidates.size()
        );

        traps.addAll(
                candidates.subList(0, additionalTrapCount)
        );

        traps.sort(Integer::compareTo);

        return List.copyOf(traps);
    }

    private MazeBoard readBoard(Map<String, Object> puzzlePayload) {
        Objects.requireNonNull(puzzlePayload);

        int size = readInteger(
                puzzlePayload.get("boardSize")
        );

        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid maze dimensions."
            );
        }

        int cellCount = size * size;

        return new MazeBoard(
                size,
                readIntegerList(
                        puzzlePayload.get("passages"),
                        cellCount
                ),
                readInteger(puzzlePayload.get("startIndex")),
                readInteger(puzzlePayload.get("exitIndex")),
                readUniqueIndices(
                        puzzlePayload.get("keyIndices"),
                        cellCount
                ),
                readUniqueIndices(
                        puzzlePayload.get("trapIndices"),
                        cellCount
                )
        );
    }

    private Set<Integer> readUniqueIndices(
            @Nullable Object value,
            int maxSize
    ) {
        List<Integer> indices = readIntegerList(value, maxSize);

        Set<Integer> uniqueIndices = new HashSet<>(indices);

        if (uniqueIndices.size() != indices.size()) {
            throw new IllegalArgumentException(
                    "Duplicate maze cell index."
            );
        }

        return Set.copyOf(uniqueIndices);
    }

    private static List<Integer> readIntegerList(
            @Nullable Object value,
            int maxSize
    ) {
        if (!(value instanceof List<?> values)
                || values.size() > maxSize) {

            throw new IllegalArgumentException(
                    "Invalid maze data list."
            );
        }

        List<Integer> integers = new ArrayList<>(values.size());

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

    private String describeMovement(
            int size,
            int from,
            int to
    ) {
        for (int direction = NORTH;
             direction <= WEST;
             direction <<= 1) {

            if (neighborIndex(size, from, direction) == to) {
                return switch (direction) {
                    case NORTH -> "norte";
                    case EAST -> "este";
                    case SOUTH -> "sur";
                    case WEST -> "oeste";
                    default -> throw new IllegalStateException(
                            "Invalid maze direction."
                    );
                };
            }
        }

        throw new IllegalStateException(
                "Non-adjacent cells in solution route."
        );
    }

    private record MazeSearch(
            int[] predecessors,
            int farthest
    ) {
    }
}