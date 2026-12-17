package io.github.eneassindiosas.accessprotocol.puzzle.engine;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Registers puzzle engines by type and version, allowing existing
 * sessions to retain compatibility with their original generator.
 */
@Component
@NullMarked
public class PuzzleEngineRegistry {

    private final Map<EngineKey, PuzzleEngine> engines;

    public PuzzleEngineRegistry(List<PuzzleEngine> puzzleEngines) {
        Objects.requireNonNull(puzzleEngines);

        Map<EngineKey, PuzzleEngine> registeredEngines = new HashMap<>();

        for (PuzzleEngine engine : puzzleEngines) {
            Objects.requireNonNull(engine);

            String type = validateIdentifier(engine.type(), "Puzzle type", 50);
            String version = validateIdentifier(engine.version(), "Generator version", 40);

            EngineKey key = new EngineKey(type, version);

            if (registeredEngines.putIfAbsent(key, engine) != null) {
                throw new IllegalStateException(
                        "Duplicate puzzle engine: " + type + " / " + version
                );
            }
        }

        this.engines = Map.copyOf(registeredEngines);
    }

    /**
     * Resolves the generator for a puzzle type when only one
     * version is registered.
     */
    public PuzzleEngine requireEngine(String type) {
        validateIdentifier(type, "Puzzle type", 50);

        List<PuzzleEngine> matchingEngines = engines.entrySet()
                .stream()
                .filter(entry -> entry.getKey().type().equals(type))
                .map(Map.Entry::getValue)
                .toList();

        if (matchingEngines.isEmpty()) {
            throw new IllegalArgumentException(
                    "Unknown puzzle type: " + type
            );
        }

        if (matchingEngines.size() > 1) {
            throw new IllegalStateException(
                    "A generator version must be specified for puzzle type: " + type
            );
        }

        return matchingEngines.getFirst();
    }

    public PuzzleEngine requireEngine(String type, String version) {
        validateIdentifier(type, "Puzzle type", 50);
        validateIdentifier(version, "Generator version", 40);

        @Nullable PuzzleEngine engine = engines.get(
                new EngineKey(type, version)
        );

        if (engine == null) {
            throw new IllegalArgumentException(
                    "Unknown puzzle engine: " + type + " / " + version
            );
        }

        return engine;
    }

    private static String validateIdentifier(
            String value,
            String name,
            int maxLength
    ) {
        Objects.requireNonNull(value, name + " must not be null.");

        if (value.isBlank() || value.length() > maxLength) {
            throw new IllegalArgumentException(
                    name + " must contain between 1 and " + maxLength + " characters."
            );
        }

        return value;
    }

    private record EngineKey(String type, String version) {
    }
}