package io.github.eneassindiosas.accessprotocol.puzzle.engine;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PuzzleEngineRegistryTests {

    @Test
    void shouldResolveEngineByType() {
        PuzzleEngine engine = new TestPuzzleEngine("TEST_PUZZLE", "1");

        PuzzleEngineRegistry registry = new PuzzleEngineRegistry(
                List.of(engine)
        );

        assertSame(engine, registry.requireEngine("TEST_PUZZLE"));
    }

    @Test
    void shouldResolveEngineByTypeAndVersion() {
        PuzzleEngine first = new TestPuzzleEngine("TEST_PUZZLE", "1");
        PuzzleEngine second = new TestPuzzleEngine("TEST_PUZZLE", "2");

        PuzzleEngineRegistry registry = new PuzzleEngineRegistry(
                List.of(first, second)
        );

        assertSame(first, registry.requireEngine("TEST_PUZZLE", "1"));
        assertSame(second, registry.requireEngine("TEST_PUZZLE", "2"));
    }

    @Test
    void shouldRegisterDifferentPuzzleTypes() {
        PuzzleEngine first = new TestPuzzleEngine("FIRST_PUZZLE", "1");
        PuzzleEngine second = new TestPuzzleEngine("SECOND_PUZZLE", "1");

        PuzzleEngineRegistry registry = new PuzzleEngineRegistry(
                List.of(first, second)
        );

        assertSame(first, registry.requireEngine("FIRST_PUZZLE"));
        assertSame(second, registry.requireEngine("SECOND_PUZZLE"));
    }

    @Test
    void shouldRejectAmbiguousPuzzleType() {
        PuzzleEngine first = new TestPuzzleEngine("TEST_PUZZLE", "1");
        PuzzleEngine second = new TestPuzzleEngine("TEST_PUZZLE", "2");

        PuzzleEngineRegistry registry = new PuzzleEngineRegistry(
                List.of(first, second)
        );

        assertThrows(
                IllegalStateException.class,
                () -> registry.requireEngine("TEST_PUZZLE")
        );
    }

    @Test
    void shouldRejectDuplicateTypeAndVersion() {
        PuzzleEngine first = new TestPuzzleEngine("TEST_PUZZLE", "1");
        PuzzleEngine second = new TestPuzzleEngine("TEST_PUZZLE", "1");

        assertThrows(
                IllegalStateException.class,
                () -> new PuzzleEngineRegistry(List.of(first, second))
        );
    }

    @Test
    void shouldRejectUnknownPuzzleType() {
        PuzzleEngine engine = new TestPuzzleEngine("TEST_PUZZLE", "1");

        PuzzleEngineRegistry registry = new PuzzleEngineRegistry(
                List.of(engine)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> registry.requireEngine("UNKNOWN_PUZZLE")
        );
    }

    @Test
    void shouldRejectUnknownGeneratorVersion() {
        PuzzleEngine engine = new TestPuzzleEngine("TEST_PUZZLE", "1");

        PuzzleEngineRegistry registry = new PuzzleEngineRegistry(
                List.of(engine)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> registry.requireEngine("TEST_PUZZLE", "2")
        );
    }

    @Test
    void shouldAllowEmptyRegistry() {
        PuzzleEngineRegistry registry = assertDoesNotThrow(
                () -> new PuzzleEngineRegistry(List.of())
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> registry.requireEngine("TEST_PUZZLE")
        );
    }

    @Test
    void shouldRejectInvalidIdentifiers() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PuzzleEngineRegistry(
                        List.of(new TestPuzzleEngine(" ", "1"))
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new PuzzleEngineRegistry(
                        List.of(new TestPuzzleEngine("TEST_PUZZLE", " "))
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new PuzzleEngineRegistry(
                        List.of(new TestPuzzleEngine("A".repeat(51), "1"))
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new PuzzleEngineRegistry(
                        List.of(new TestPuzzleEngine("TEST_PUZZLE", "1".repeat(41)))
                )
        );
    }

    @Test
    void shouldRejectNullParameters() {
        assertThrows(
                NullPointerException.class,
                () -> new PuzzleEngineRegistry(null)
        );

        assertThrows(
                NullPointerException.class,
                () -> new PuzzleEngineRegistry(Collections.singletonList(null))
        );

        PuzzleEngineRegistry registry = new PuzzleEngineRegistry(
                List.of(new TestPuzzleEngine("TEST_PUZZLE", "1"))
        );

        assertThrows(
                NullPointerException.class,
                () -> registry.requireEngine(null)
        );

        assertThrows(
                NullPointerException.class,
                () -> registry.requireEngine("TEST_PUZZLE", null)
        );
    }

    @NullMarked
    private record TestPuzzleEngine(
            String type,
            String version
    ) implements PuzzleEngine {

        @Override
        public GeneratedPuzzle generate(PuzzleContext context) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean validate(
                Map<String, Object> puzzlePayload,
                Map<String, Object> validationPayload,
                @Nullable Map<String, @Nullable Object> answer
        ) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<String> hint(
                Map<String, Object> puzzlePayload,
                Map<String, Object> validationPayload,
                int hintLevel
        ) {
            throw new UnsupportedOperationException();
        }
    }
}