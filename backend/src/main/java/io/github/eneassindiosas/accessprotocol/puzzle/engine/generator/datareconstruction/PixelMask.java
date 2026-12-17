package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.datareconstruction;

import org.jspecify.annotations.NullMarked;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Represents an immutable binary image supporting element-wise
 * boolean operations between masks of equal dimensions.
 */
@NullMarked
record PixelMask(
        int size,
        List<Boolean> pixels
) {

    static final int MIN_SIZE = 3;
    static final int MAX_SIZE = 8;

    PixelMask {
        Objects.requireNonNull(pixels, "Pixel data must not be null.");

        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid pixel mask dimensions."
            );
        }

        pixels = List.copyOf(pixels);

        if (pixels.size() != size * size) {
            throw new IllegalArgumentException(
                    "Pixel count must match the mask dimensions."
            );
        }
    }

    PixelMask and(PixelMask other) {
        return combine(other, Operation.AND);
    }

    PixelMask or(PixelMask other) {
        return combine(other, Operation.OR);
    }

    PixelMask xor(PixelMask other) {
        return combine(other, Operation.XOR);
    }

    PixelMask not() {
        List<Boolean> result = new ArrayList<>(pixels.size());

        for (boolean pixel : pixels) {
            result.add(!pixel);
        }

        return new PixelMask(size, result);
    }

    /**
     * Identifies non-trivial masks containing both active
     * and inactive pixels.
     */
    boolean hasMixedPixels() {
        return pixels.contains(true) && pixels.contains(false);
    }

    private PixelMask combine(
            PixelMask other,
            Operation operation
    ) {
        Objects.requireNonNull(other);

        if (size != other.size()) {
            throw new IllegalArgumentException(
                    "Pixel masks must have equal dimensions."
            );
        }

        List<Boolean> result = new ArrayList<>(pixels.size());

        for (int i = 0; i < pixels.size(); i++) {
            boolean left = pixels.get(i);
            boolean right = other.pixels().get(i);

            boolean value = switch (operation) {
                case AND -> left && right;
                case OR -> left || right;
                case XOR -> left ^ right;
            };

            result.add(value);
        }

        return new PixelMask(size, result);
    }

    private enum Operation {
        AND,
        OR,
        XOR
    }
}