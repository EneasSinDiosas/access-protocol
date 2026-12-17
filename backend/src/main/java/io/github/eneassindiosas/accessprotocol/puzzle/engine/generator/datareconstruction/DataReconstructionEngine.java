package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.datareconstruction;

import io.github.eneassindiosas.accessprotocol.puzzle.engine.GeneratedPuzzle;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleContext;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleEngine;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;

import static io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.datareconstruction.PixelMask.MAX_SIZE;
import static io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.datareconstruction.PixelMask.MIN_SIZE;

/**
 * Generates binary image reconstruction puzzles using progressive
 * boolean expressions and deterministic pixel masks.
 */
@Component
@NullMarked
public class DataReconstructionEngine implements PuzzleEngine {

    private static final String TYPE = "DATA_RECONSTRUCTION";
    private static final String VERSION = "1";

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

        Formula formula = Formula.forPhase(context.phaseNumber());

        int size = resolveBoardSize(context);

        Random random = new Random(context.seed());

        List<PixelMask> masks = generateMasks(
                size,
                formula,
                random
        );

        PixelMask solution = formula.evaluate(masks);

        if (!solution.hasMixedPixels()) {
            throw new IllegalStateException(
                    "Generated image must contain active and inactive pixels."
            );
        }

        List<List<Boolean>> publicMasks = masks.stream()
                .map(PixelMask::pixels)
                .toList();

        return new GeneratedPuzzle(
                Map.of(
                        "boardSize", size,
                        "operation", formula.expression,
                        "masks", publicMasks
                ),
                Map.of(
                        "solutionPixels", solution.pixels()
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

        int size = readBoardSize(puzzlePayload);

        PixelMask solution = readMask(
                validationPayload.get("solutionPixels"),
                size
        );

        if (answer == null) {
            return false;
        }

        PixelMask submittedMask;

        try {
            submittedMask = readMask(
                    answer.get("pixels"),
                    size
            );
        } catch (IllegalArgumentException exception) {
            return false;
        }

        return solution.equals(submittedMask);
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

        int size = readBoardSize(puzzlePayload);

        Formula formula = Formula.fromExpression(
                puzzlePayload.get("operation")
        );

        if (hintLevel == 1) {
            return Optional.of(
                    "Trabaja píxel por píxel. Un píxel activo representa "
                            + "un uno lógico; uno inactivo representa un cero."
            );
        }

        if (hintLevel == 2) {
            return Optional.of(formula.hint);
        }

        int pixelIndex = hintLevel - 3;

        if (pixelIndex >= size * size) {
            return Optional.empty();
        }

        PixelMask solution = readMask(
                validationPayload.get("solutionPixels"),
                size
        );

        int row = pixelIndex / size + 1;
        int column = pixelIndex % size + 1;

        String action = solution.pixels().get(pixelIndex)
                ? "activa"
                : "desactiva";

        return Optional.of(
                "Fila %d, columna %d: %s el píxel."
                        .formatted(row, column, action)
        );
    }

    private int resolveBoardSize(PuzzleContext context) {
        int baseSize = switch (context.difficulty()) {
            case EASY -> 3;
            case NORMAL -> 4;
            case HARD -> 5;
        };

        return baseSize + context.phaseNumber() - 1;
    }

    /**
     * Generates random input masks and guarantees that the
     * resulting image contains both binary states.
     */
    private List<PixelMask> generateMasks(
            int size,
            Formula formula,
            Random random
    ) {
        int pixelCount = size * size;

        List<List<Boolean>> layers = new ArrayList<>(
                formula.maskCount
        );

        for (int layer = 0; layer < formula.maskCount; layer++) {
            List<Boolean> pixels = new ArrayList<>(pixelCount);

            for (int index = 0; index < pixelCount; index++) {
                pixels.add(random.nextBoolean());
            }

            layers.add(pixels);
        }

        int activeIndex = random.nextInt(pixelCount);

        int inactiveIndex = (
                activeIndex + 1 + random.nextInt(pixelCount - 1)
        ) % pixelCount;

        forceResult(
                layers,
                formula,
                activeIndex,
                true
        );

        forceResult(
                layers,
                formula,
                inactiveIndex,
                false
        );

        return layers.stream()
                .map(pixels -> new PixelMask(size, pixels))
                .toList();
    }

    /**
     * Controls the output of a selected pixel without changing
     * the logical operation applied to the remaining image.
     */
    private void forceResult(
            List<List<Boolean>> layers,
            Formula formula,
            int index,
            boolean expected
    ) {
        boolean firstValue = formula == Formula.INVERTED_XOR
                ? !expected
                : expected;

        layers.get(0).set(index, firstValue);
        layers.get(1).set(index, false);

        if (formula == Formula.COMBINED) {
            layers.get(2).set(index, true);
            layers.get(3).set(index, false);
        }
    }

    private int readBoardSize(Map<String, Object> puzzlePayload) {
        Objects.requireNonNull(puzzlePayload);

        int size = readInteger(
                puzzlePayload.get("boardSize")
        );

        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid pixel mask dimensions."
            );
        }

        return size;
    }

    private PixelMask readMask(
            @Nullable Object value,
            int size
    ) {
        if (!(value instanceof List<?> values)
                || values.size() != size * size) {

            throw new IllegalArgumentException(
                    "Invalid pixel data list."
            );
        }

        List<Boolean> pixels = new ArrayList<>(values.size());

        for (@Nullable Object entry : values) {
            if (!(entry instanceof Boolean pixel)) {
                throw new IllegalArgumentException(
                        "Expected a boolean pixel value."
                );
            }

            pixels.add(pixel);
        }

        return new PixelMask(size, pixels);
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

    private enum Formula {

        OR(
                "A OR B",
                2,
                "Activa el píxel si al menos una de las dos "
                        + "máscaras lo tiene activo."
        ),

        XOR(
                "A XOR B",
                2,
                "Activa el píxel únicamente cuando las dos "
                        + "máscaras tengan valores diferentes."
        ),

        INVERTED_XOR(
                "NOT(A XOR B)",
                2,
                "Invierte el resultado de XOR. Activa el píxel "
                        + "cuando ambas máscaras tengan el mismo valor."
        ),

        COMBINED(
                "(A XOR B) AND (C OR D)",
                4,
                "Calcula primero A XOR B y C OR D. "
                        + "Activa el píxel solamente si ambos resultados "
                        + "están activos."
        );

        private final String expression;
        private final int maskCount;
        private final String hint;

        Formula(
                String expression,
                int maskCount,
                String hint
        ) {
            this.expression = expression;
            this.maskCount = maskCount;
            this.hint = hint;
        }

        PixelMask evaluate(List<PixelMask> masks) {
            if (masks.size() != maskCount) {
                throw new IllegalArgumentException(
                        "Invalid number of masks for the logical formula."
                );
            }

            PixelMask first = masks.get(0);
            PixelMask second = masks.get(1);

            return switch (this) {
                case OR -> first.or(second);

                case XOR -> first.xor(second);

                case INVERTED_XOR -> first.xor(second).not();

                case COMBINED -> first.xor(second)
                        .and(
                                masks.get(2).or(masks.get(3))
                        );
            };
        }

        static Formula forPhase(int phaseNumber) {
            return switch (phaseNumber) {
                case 1 -> OR;
                case 2 -> XOR;
                case 3 -> INVERTED_XOR;
                case 4 -> COMBINED;
                default -> throw new IllegalArgumentException(
                        "Data Reconstruction supports four phases."
                );
            };
        }

        static Formula fromExpression(
                @Nullable Object expression
        ) {
            for (Formula formula : values()) {
                if (formula.expression.equals(expression)) {
                    return formula;
                }
            }

            throw new IllegalArgumentException(
                    "Unknown logical formula."
            );
        }
    }
}