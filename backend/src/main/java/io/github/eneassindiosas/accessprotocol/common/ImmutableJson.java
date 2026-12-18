package io.github.eneassindiosas.accessprotocol.common;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Creates deeply immutable snapshots of internal JSON data,
 * preventing changes through nested maps and lists.
 */
@NullMarked
public final class ImmutableJson {

    private ImmutableJson() {
    }

    public static Map<String, Object> copyOf(
            Map<String, ?> source
    ) {
        return copyObject(
                Objects.requireNonNull(source)
        );
    }

    private static Map<String, Object> copyObject(
            Map<?, ?> source
    ) {
        Map<String, Object> copy = new LinkedHashMap<>();

        for (Map.Entry<?, ?> entry : source.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw new IllegalArgumentException(
                        "JSON object keys must be strings."
                );
            }

            copy.put(key, copyValue(entry.getValue()));
        }

        return Collections.unmodifiableMap(copy);
    }

    private static List<Object> copyList(List<?> source) {
        List<Object> copy = new ArrayList<>(source.size());

        for (@Nullable Object value : source) {
            copy.add(copyValue(value));
        }

        return List.copyOf(copy);
    }

    private static Object copyValue(@Nullable Object value) {
        Objects.requireNonNull(
                value,
                "Internal JSON values must not be null."
        );

        if (value instanceof Map<?, ?> map) {
            return copyObject(map);
        }

        if (value instanceof List<?> list) {
            return copyList(list);
        }

        if (value instanceof Double number) {
            if (!Double.isFinite(number)) {
                throw new IllegalArgumentException(
                        "JSON numbers must be finite."
                );
            }

            return number;
        }

        if (value instanceof Float number) {
            if (!Float.isFinite(number)) {
                throw new IllegalArgumentException(
                        "JSON numbers must be finite."
                );
            }

            return number;
        }

        if (value instanceof String
                || value instanceof Boolean
                || value instanceof Byte
                || value instanceof Short
                || value instanceof Integer
                || value instanceof Long
                || value instanceof BigInteger
                || value instanceof BigDecimal) {

            return value;
        }

        throw new IllegalArgumentException(
                "Unsupported internal JSON value type: "
                        + value.getClass().getName()
        );
    }
}