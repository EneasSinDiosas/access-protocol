package io.github.eneassindiosas.accessprotocol.common;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies defensive copying and deep immutability
 * of internal JSON-compatible structures.
 */
@NullMarked
class ImmutableJsonTests {

    @Test
    void shouldCreateDefensiveCopyOfRootMap() {
        Map<String, Object> original = new HashMap<>();

        original.put("boardSize", 4);

        Map<String, Object> copy =
                ImmutableJson.copyOf(original);

        original.put("boardSize", 8);

        assertEquals(4, copy.get("boardSize"));
    }

    @Test
    void shouldPreventModificationOfRootMap() {
        Map<String, Object> copy = ImmutableJson.copyOf(
                Map.of("boardSize", 4)
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> copy.put("boardSize", 8)
        );
    }

    @Test
    void shouldCreateDefensiveCopyOfNestedLists() {
        List<Integer> tiles = new ArrayList<>(
                List.of(1, 2, 3)
        );

        Map<String, Object> copy = ImmutableJson.copyOf(
                Map.of("tiles", tiles)
        );

        tiles.set(0, 9);

        assertEquals(
                List.of(1, 2, 3),
                copy.get("tiles")
        );
    }

    @Test
    void shouldPreventModificationOfNestedLists() {
        Map<String, Object> copy = ImmutableJson.copyOf(
                Map.of("tiles", List.of(1, 2, 3))
        );

        List<?> tiles = assertInstanceOf(
                List.class,
                copy.get("tiles")
        );

        assertThrows(
                UnsupportedOperationException.class,
                tiles::clear
        );
    }

    @Test
    void shouldCreateDefensiveCopyOfNestedMaps() {
        Map<String, Object> configuration = new HashMap<>();

        configuration.put("phaseCount", 4);

        Map<String, Object> copy = ImmutableJson.copyOf(
                Map.of("configuration", configuration)
        );

        configuration.put("phaseCount", 8);

        assertEquals(
                Map.of("phaseCount", 4),
                copy.get("configuration")
        );
    }

    @Test
    void shouldPreventModificationOfNestedMaps() {
        Map<String, Object> copy = ImmutableJson.copyOf(
                Map.of(
                        "configuration",
                        Map.of("phaseCount", 4)
                )
        );

        Map<?, ?> configuration = assertInstanceOf(
                Map.class,
                copy.get("configuration")
        );

        assertThrows(
                UnsupportedOperationException.class,
                configuration::clear
        );
    }

    @Test
    void shouldProtectMultipleLevelsOfNestedData() {
        List<Boolean> pixels = new ArrayList<>(
                List.of(true, false, true)
        );

        Map<String, Object> mask = new HashMap<>();

        mask.put("pixels", pixels);

        List<Map<String, Object>> masks =
                new ArrayList<>(List.of(mask));

        Map<String, Object> copy = ImmutableJson.copyOf(
                Map.of("masks", masks)
        );

        pixels.set(0, false);
        mask.put("extra", true);
        masks.clear();

        assertEquals(
                List.of(
                        Map.of(
                                "pixels",
                                List.of(true, false, true)
                        )
                ),
                copy.get("masks")
        );
    }

    @Test
    void shouldPreserveSupportedScalarValues() {
        Map<String, Object> original = Map.of(
                "name", "Power Restoration",
                "active", true,
                "size", 4,
                "seed", Long.MAX_VALUE,
                "largeInteger", new BigInteger("12345678901234567890"),
                "decimal", new BigDecimal("1.25"),
                "double", 2.5,
                "float", 3.5F
        );

        assertEquals(
                original,
                ImmutableJson.copyOf(original)
        );
    }

    @Test
    void shouldRejectNullValues() {
        Map<String, @Nullable Object> original =
                new HashMap<>();

        original.put("invalid", null);

        assertThrows(
                NullPointerException.class,
                () -> ImmutableJson.copyOf(original)
        );
    }

    @Test
    void shouldRejectUnsupportedValueTypes() {
        Map<String, Object> original = Map.of(
                "invalid",
                new StringBuilder("mutable")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ImmutableJson.copyOf(original)
        );
    }

    @Test
    void shouldRejectNonStringObjectKeys() {
        Map<String, Object> original = Map.of(
                "invalid",
                Map.of(1, "value")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ImmutableJson.copyOf(original)
        );
    }

    @Test
    void shouldRejectNonFiniteNumbers() {
        for (Number value : List.of(
                Double.NaN,
                Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY,
                Float.NaN,
                Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY
        )) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> ImmutableJson.copyOf(
                            Map.of("invalid", value)
                    )
            );
        }
    }
}
