package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.dreamtraversal;

import io.github.eneassindiosas.accessprotocol.puzzle.engine.GeneratedPuzzle;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleContext;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleEngine;
import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * Generates a dream maze in which navigation depends on the player's current
 * light/shadow state and the memories already recovered.
 */
@Component
@NullMarked
public class DreamTraversalEngine implements PuzzleEngine {

    private static final String TYPE = "DREAM_TRAVERSAL";
    private static final String VERSION = "1";
    private static final int GENERATION_ATTEMPTS = 32;
    private static final int MAX_BOARD_SIZE = 11;

    private static final char WALL = '#';
    private static final char FLOOR = '.';
    private static final char START = 'S';
    private static final char EXIT = 'E';
    private static final char SWITCH = 'T';
    private static final char LIGHT_GATE = 'L';
    private static final char SHADOW_GATE = 'D';
    private static final String MEMORIES = "ABC";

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
        int phase = context.phaseNumber();

        if (phase < 1 || phase > 4) {
            throw new IllegalArgumentException(
                    "Dream traversal supports phases 1 through 4"
            );
        }

        Difficulty difficulty = context.difficulty();

        int difficultyOffset = switch (difficulty) {
            case EASY -> 0;
            case NORMAL -> 1;
            case HARD -> 2;
        };

        // Higher difficulties produce larger mazes.
        int logicalSize = 3 + difficultyOffset + (phase >= 3 ? 1 : 0);

        int switchCount = switch (phase) {
            case 1 -> 1;
            case 2, 3 -> 2;
            case 4 -> 3;
            default -> throw new IllegalArgumentException("Unsupported phase");
        };

        if (difficulty == Difficulty.HARD) {
            switchCount++;
        }

        int memoryCount = phase >= 3 ? phase - 1 : 0;
        boolean invertInShadow = phase >= 2;

        SplittableRandom random = new SplittableRandom(
                context.seed() ^ ((long) phase << 32) ^ difficultyOffset
        );

        for (int attempt = 0; attempt < GENERATION_ATTEMPTS; attempt++) {
            char[][] maze = carveMaze(logicalSize, random);

            @Nullable Board board = populateMaze(
                    maze,
                    switchCount,
                    memoryCount,
                    invertInShadow,
                    random,
                    false
            );

            if (board == null) {
                continue;
            }

            Optional<List<String>> solution = findSolution(board);

            if (solution.isPresent()) {
                return createPuzzle(
                        context,
                        board,
                        solution.orElseThrow()
                );
            }
        }

        // Constructive fallback guarantees a traversable maze.
        Board fallback = Objects.requireNonNull(populateMaze(
                carveSnakeMaze(logicalSize),
                switchCount,
                memoryCount,
                invertInShadow,
                random,
                true
        ));

        List<String> solution = findSolution(fallback)
                .orElseThrow(() -> new IllegalStateException(
                        "Dream maze fallback is not solvable"
                ));

        return createPuzzle(context, fallback, solution);
    }

    @Override
    public boolean validate(
            Map<String, Object> puzzlePayload,
            Map<String, Object> validationPayload,
            @Nullable Map<String, @Nullable Object> userAnswer
    ) {
        if (userAnswer == null
                || !(userAnswer.get("moves") instanceof List<?> moves)) {
            return false;
        }

        // The private server-side snapshot is the source of truth.
        @Nullable Board board = readBoard(validationPayload);

        if (board == null
                || moves.isEmpty()
                || moves.size() > board.maxMoves()) {
            return false;
        }

        State state = new State(board.start(), false, 0);

        for (@Nullable Object value : moves) {
            if (!(value instanceof String moveName)
                    || completed(board, state)) {
                return false;
            }

            @Nullable Move move = parseMove(moveName);

            if (move == null) {
                return false;
            }

            @Nullable State next = transition(board, state, move);

            if (next == null) {
                return false;
            }

            state = next;
        }

        return completed(board, state);
    }

    @Override
    public Optional<String> hint(
            Map<String, Object> puzzlePayload,
            Map<String, Object> validationPayload,
            int hintIndex
    ) {
        @Nullable Board board = readBoard(validationPayload);

        if (board == null) {
            return Optional.empty();
        }

        return switch (hintIndex) {
            case 0 -> Optional.of(
                    "Las puertas responden al estado del sueño: luz o sombra."
            );

            case 1 -> Optional.of(
                    board.invertInShadow()
                            ? "En la sombra, las direcciones se invierten. "
                            + "Busca un umbral T para cambiar de estado."
                            : "Cruzar un umbral T alterna entre luz y sombra. "
                            + "Las puertas L y D solo se abren en su estado correspondiente."
            );

            case 2 -> Optional.of(
                    board.memoryOrder().isEmpty()
                            ? "No siempre conviene deshacer tus pasos: volver "
                            + "a entrar en un umbral cambia el estado otra vez."
                            : "Recupera los recuerdos en el orden indicado; "
                            + "los recuerdos posteriores permanecen bloqueados "
                            + "hasta que encuentres el anterior."
            );

            default -> Optional.empty();
        };
    }

    private GeneratedPuzzle createPuzzle(
            PuzzleContext context,
            Board board,
            List<String> solution
    ) {
        Map<String, Object> publicPayload = Map.of(
                "board", board.rows(),
                "memoryOrder", board.memoryOrder(),
                "startMode", "LIGHT",
                "invertInShadow", board.invertInShadow(),
                "maxMoves", board.maxMoves(),
                "phaseNumber", context.phaseNumber(),
                "difficulty", context.difficulty().name()
        );

        Map<String, Object> validationPayload = Map.of(
                "board", board.rows(),
                "memoryOrder", board.memoryOrder(),
                "invertInShadow", board.invertInShadow(),
                "solutionMoves", solution
        );

        return new GeneratedPuzzle(publicPayload, validationPayload);
    }

    /**
     * Carves a perfect maze using randomized depth-first search.
     */
    private char[][] carveMaze(
            int logicalSize,
            SplittableRandom random
    ) {
        int size = 2 * logicalSize - 1;
        char[][] maze = emptyMaze(size);

        int startRow = 2 * random.nextInt(logicalSize);
        int startColumn = 2 * random.nextInt(logicalSize);

        maze[startRow][startColumn] = FLOOR;

        ArrayDeque<Integer> stack = new ArrayDeque<>();
        stack.push(startRow * size + startColumn);

        while (!stack.isEmpty()) {
            int position = stack.getFirst();
            int row = position / size;
            int column = position % size;

            List<Move> candidates = new ArrayList<>();

            for (Move move : Move.values()) {
                int nextRow = row + 2 * move.dr;
                int nextColumn = column + 2 * move.dc;

                if (inside(size, nextRow, nextColumn)
                        && maze[nextRow][nextColumn] == WALL) {
                    candidates.add(move);
                }
            }

            if (candidates.isEmpty()) {
                stack.pop();
                continue;
            }

            Move move = candidates.get(
                    random.nextInt(candidates.size())
            );

            int nextRow = row + 2 * move.dr;
            int nextColumn = column + 2 * move.dc;

            maze[row + move.dr][column + move.dc] = FLOOR;
            maze[nextRow][nextColumn] = FLOOR;

            stack.push(nextRow * size + nextColumn);
        }

        return maze;
    }

    private char[][] carveSnakeMaze(int logicalSize) {
        int size = 2 * logicalSize - 1;
        char[][] maze = emptyMaze(size);

        for (int row = 0; row < size; row += 2) {
            Arrays.fill(maze[row], FLOOR);

            if (row + 1 < size) {
                int connector = (row / 2) % 2 == 0
                        ? size - 1
                        : 0;

                maze[row + 1][connector] = FLOOR;
            }
        }

        return maze;
    }

    private char[][] emptyMaze(int size) {
        char[][] maze = new char[size][size];

        for (char[] row : maze) {
            Arrays.fill(row, WALL);
        }

        return maze;
    }

    /**
     * Places state transitions along the main path and memories
     * on branches when possible.
     */
    private @Nullable Board populateMaze(
            char[][] maze,
            int switchCount,
            int memoryCount,
            boolean invertInShadow,
            SplittableRandom random,
            boolean constructive
    ) {
        int size = maze.length;
        List<Integer> path = diameterPath(maze);

        if (random.nextBoolean()) {
            Collections.reverse(path);
        }

        List<Character> events = new ArrayList<>();

        for (int index = 0; index < switchCount; index++) {
            events.add(SWITCH);

            events.add(
                    index % 2 == 0
                            ? SHADOW_GATE
                            : LIGHT_GATE
            );
        }

        List<String> memoryOrder = new ArrayList<>();

        for (int index = 0; index < memoryCount; index++) {
            memoryOrder.add(
                    String.valueOf(MEMORIES.charAt(index))
            );
        }

        shuffle(memoryOrder, random);

        if (constructive) {
            for (String memory : memoryOrder) {
                events.add(memory.charAt(0));
            }
        }

        if (path.size() - 2 < events.size()) {
            return null;
        }

        int start = path.getFirst();
        int exit = path.getLast();

        maze[start / size][start % size] = START;
        maze[exit / size][exit % size] = EXIT;

        List<Integer> eventIndices = new ArrayList<>();

        for (int pathIndex = 1;
             pathIndex < path.size() - 1;
             pathIndex++) {
            eventIndices.add(pathIndex);
        }

        shuffle(eventIndices, random);

        List<Integer> selectedIndices = new ArrayList<>(
                eventIndices.subList(0, events.size())
        );

        Collections.sort(selectedIndices);

        for (int index = 0; index < events.size(); index++) {
            int position = path.get(selectedIndices.get(index));

            maze[position / size][position % size] = events.get(index);
        }

        if (!constructive && memoryCount > 0) {
            Set<Integer> backbone = new HashSet<>(path);

            List<Integer> branches = new ArrayList<>();
            List<Integer> remaining = new ArrayList<>();

            for (int position = 0;
                 position < size * size;
                 position++) {

                if (maze[position / size][position % size] == FLOOR) {
                    if (backbone.contains(position)) {
                        remaining.add(position);
                    } else {
                        branches.add(position);
                    }
                }
            }

            // Require at least one memory outside the direct route.
            if (branches.isEmpty()) {
                return null;
            }

            shuffle(branches, random);
            shuffle(remaining, random);

            branches.addAll(remaining);

            if (branches.size() < memoryCount) {
                return null;
            }

            for (int index = 0; index < memoryCount; index++) {
                int position = branches.get(index);

                maze[position / size][position % size] =
                        memoryOrder.get(index).charAt(0);
            }
        }

        List<String> rows = new ArrayList<>(size);

        for (char[] row : maze) {
            rows.add(new String(row));
        }

        return new Board(
                List.copyOf(rows),
                List.copyOf(memoryOrder),
                invertInShadow,
                start,
                exit
        );
    }

    private List<Integer> diameterPath(char[][] maze) {
        MazeSearch first = exploreMaze(maze, 0);

        MazeSearch second = exploreMaze(
                maze,
                first.farthest()
        );

        List<Integer> path = new ArrayList<>();

        for (int position = second.farthest();
             position != -1;
             position = second.parents()[position]) {

            path.add(position);
        }

        Collections.reverse(path);

        return path;
    }

    private MazeSearch exploreMaze(char[][] maze, int start) {
        int size = maze.length;

        boolean[] visited = new boolean[size * size];
        int[] parents = new int[size * size];

        Arrays.fill(parents, -1);

        ArrayDeque<Integer> queue = new ArrayDeque<>();

        queue.add(start);
        visited[start] = true;

        int farthest = start;

        while (!queue.isEmpty()) {
            int current = queue.removeFirst();
            farthest = current;

            for (Move move : Move.values()) {
                int row = current / size + move.dr;
                int column = current % size + move.dc;

                if (!inside(size, row, column)
                        || maze[row][column] == WALL) {
                    continue;
                }

                int next = row * size + column;

                if (!visited[next]) {
                    visited[next] = true;
                    parents[next] = current;
                    queue.addLast(next);
                }
            }
        }

        return new MazeSearch(farthest, parents);
    }

    /**
     * Breadth-first search over the complete gameplay state.
     */
    private Optional<List<String>> findSolution(Board board) {
        State initial = new State(board.start(), false, 0);

        Set<State> visited = new HashSet<>();
        Map<State, Step> previous = new HashMap<>();
        ArrayDeque<State> queue = new ArrayDeque<>();

        visited.add(initial);
        queue.add(initial);

        while (!queue.isEmpty()) {
            State state = queue.removeFirst();

            if (completed(board, state)) {
                List<String> moves = new ArrayList<>();
                State current = state;

                while (!current.equals(initial)) {
                    Step step = Objects.requireNonNull(
                            previous.get(current)
                    );

                    moves.add(step.move().name());
                    current = step.previous();
                }

                Collections.reverse(moves);

                return Optional.of(List.copyOf(moves));
            }

            for (Move move : Move.values()) {
                @Nullable State next = transition(
                        board,
                        state,
                        move
                );

                if (next != null && visited.add(next)) {
                    previous.put(next, new Step(state, move));
                    queue.addLast(next);
                }
            }
        }

        return Optional.empty();
    }

    private @Nullable State transition(
            Board board,
            State state,
            Move move
    ) {
        int size = board.rows().size();

        int multiplier = board.invertInShadow() && state.shadow()
                ? -1
                : 1;

        int row = state.position() / size + move.dr * multiplier;
        int column = state.position() % size + move.dc * multiplier;

        if (!inside(size, row, column)) {
            return null;
        }

        char tile = board.rows().get(row).charAt(column);

        if (tile == WALL
                || (tile == LIGHT_GATE && state.shadow())
                || (tile == SHADOW_GATE && !state.shadow())) {
            return null;
        }

        int collected = state.collected();

        if (MEMORIES.indexOf(tile) >= 0) {
            int memoryIndex = board.memoryOrder().indexOf(
                    String.valueOf(tile)
            );

            if (memoryIndex < 0 || memoryIndex > collected) {
                return null;
            }

            if (memoryIndex == collected) {
                collected++;
            }
        }

        if (tile == EXIT
                && collected != board.memoryOrder().size()) {
            return null;
        }

        boolean shadow = tile == SWITCH
                ? !state.shadow()
                : state.shadow();

        return new State(
                row * size + column,
                shadow,
                collected
        );
    }

    private boolean completed(Board board, State state) {
        return state.position() == board.exit()
                && state.collected() == board.memoryOrder().size();
    }

    /**
     * Validates the persisted snapshot before simulating user input.
     */
    private @Nullable Board readBoard(Map<String, Object> payload) {
        if (!(payload.get("board") instanceof List<?> rawRows)
                || !(payload.get("memoryOrder") instanceof List<?> rawOrder)
                || !(payload.get("invertInShadow")
                instanceof Boolean invertInShadow)) {
            return null;
        }

        int size = rawRows.size();

        if (size < 3
                || size > MAX_BOARD_SIZE
                || rawOrder.size() > MEMORIES.length()) {
            return null;
        }

        List<String> memoryOrder = new ArrayList<>();

        for (@Nullable Object value : rawOrder) {
            if (!(value instanceof String memory)
                    || memory.length() != 1
                    || MEMORIES.indexOf(memory.charAt(0)) < 0
                    || memoryOrder.contains(memory)) {
                return null;
            }

            memoryOrder.add(memory);
        }

        List<String> rows = new ArrayList<>();
        Set<String> foundMemories = new HashSet<>();

        int start = -1;
        int exit = -1;

        for (int row = 0; row < size; row++) {
            if (!(rawRows.get(row) instanceof String line)
                    || line.length() != size) {
                return null;
            }

            rows.add(line);

            for (int column = 0; column < size; column++) {
                char tile = line.charAt(column);

                if (tile == START) {
                    if (start != -1) {
                        return null;
                    }

                    start = row * size + column;

                } else if (tile == EXIT) {
                    if (exit != -1) {
                        return null;
                    }

                    exit = row * size + column;

                } else if (MEMORIES.indexOf(tile) >= 0) {
                    if (!foundMemories.add(String.valueOf(tile))) {
                        return null;
                    }

                } else if (tile != WALL
                        && tile != FLOOR
                        && tile != SWITCH
                        && tile != LIGHT_GATE
                        && tile != SHADOW_GATE) {
                    return null;
                }
            }
        }

        if (start == -1
                || exit == -1
                || !foundMemories.equals(new HashSet<>(memoryOrder))) {
            return null;
        }

        return new Board(
                List.copyOf(rows),
                List.copyOf(memoryOrder),
                invertInShadow,
                start,
                exit
        );
    }

    private @Nullable Move parseMove(String value) {
        return switch (value) {
            case "UP" -> Move.UP;
            case "RIGHT" -> Move.RIGHT;
            case "DOWN" -> Move.DOWN;
            case "LEFT" -> Move.LEFT;
            default -> null;
        };
    }

    private boolean inside(int size, int row, int column) {
        return row >= 0
                && row < size
                && column >= 0
                && column < size;
    }

    private <T> void shuffle(
            List<T> values,
            SplittableRandom random
    ) {
        // Fisher-Yates shuffle using the same seeded generator.
        for (int index = values.size() - 1; index > 0; index--) {
            Collections.swap(
                    values,
                    index,
                    random.nextInt(index + 1)
            );
        }
    }

    private record Board(
            List<String> rows,
            List<String> memoryOrder,
            boolean invertInShadow,
            int start,
            int exit
    ) {
        private int maxMoves() {
            return 2 * rows.size()
                    * rows.size()
                    * (memoryOrder.size() + 1);
        }
    }

    private record State(
            int position,
            boolean shadow,
            int collected
    ) {
    }

    private record Step(
            State previous,
            Move move
    ) {
    }

    private record MazeSearch(
            int farthest,
            int[] parents
    ) {
    }

    private enum Move {
        UP(-1, 0),
        RIGHT(0, 1),
        DOWN(1, 0),
        LEFT(0, -1);

        private final int dr;
        private final int dc;

        Move(int dr, int dc) {
            this.dr = dr;
            this.dc = dc;
        }
    }
}