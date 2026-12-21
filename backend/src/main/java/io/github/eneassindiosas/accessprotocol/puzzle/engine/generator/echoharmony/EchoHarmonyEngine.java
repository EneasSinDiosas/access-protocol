package io.github.eneassindiosas.accessprotocol.puzzle.engine.generator.echoharmony;

import io.github.eneassindiosas.accessprotocol.puzzle.engine.GeneratedPuzzle;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleContext;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleEngine;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

/**
 * Generates four musical deduction puzzles using a circular
 * seven-note scale, without requiring musical knowledge or audio.
 */
@Component
@NullMarked
public class EchoHarmonyEngine implements PuzzleEngine {

    private static final String TYPE = "ECHO_HARMONY";
    private static final String VERSION = "1";

    private static final List<String> NOTE_NAMES =
            List.of("Do", "Re", "Mi", "Fa", "Sol", "La", "Si");

    private static final List<Integer> MIDI_NOTES =
            List.of(60, 62, 64, 65, 67, 69, 71);

    private static final int NOTE_COUNT = NOTE_NAMES.size();
    private static final int MAX_MELODY_LENGTH = 11;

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
        int level = switch (context.difficulty()) {
            case EASY -> 0;
            case NORMAL -> 1;
            case HARD -> 2;
        };

        Random random = new Random(context.seed());

        Score score = switch (context.phaseNumber()) {
            case 1 -> generateEcho(level, random);
            case 2 -> generateSilences(level, random);
            case 3 -> generateFragments(level, random);
            case 4 -> generateDuet(level, random);
            default -> throw new IllegalArgumentException(
                    "Unsupported Echo Harmony phase."
            );
        };

        Map<String, Object> payload = new HashMap<>(score.clues());

        payload.put("phaseNumber", context.phaseNumber());
        payload.put("scale", NOTE_NAMES);
        payload.put("midiNotes", MIDI_NOTES);
        payload.put("length", score.solution().size());

        return new GeneratedPuzzle(
                payload,
                Map.of("solutionNotes", score.solution())
        );
    }

    private Score generateEcho(int level, Random random) {
        List<Integer> reference = randomMelody(
                5 + level * 2,
                random
        );

        int shift = level + 1;

        if (level > 0 && random.nextBoolean()) {
            shift = -shift;
        }

        final int echoShift = shift;

        List<Integer> solution = reference.stream()
                .map(note -> shiftNote(note, echoShift))
                .toList();

        return new Score(
                Map.of(
                        "title", "El eco del escenario",
                        "instructions",
                        "Desplaza cada nota los pasos indicados. "
                                + "La escala es circular: después de Si vuelve Do.",
                        "referenceMelody", reference,
                        "shift", shift
                ),
                solution
        );
    }

    private Score generateSilences(int level, Random random) {
        int length = 6 + level * 2;

        List<Integer> melody = new ArrayList<>();
        List<Integer> steps = new ArrayList<>();

        melody.add(random.nextInt(NOTE_COUNT));

        for (int i = 1; i < length; i++) {
            int step = 1 + random.nextInt(level + 1);

            if (random.nextBoolean()) {
                step = -step;
            }

            steps.add(step);
            melody.add(shiftNote(melody.getLast(), step));
        }

        List<Integer> partial = new ArrayList<>(melody);
        List<Integer> positions = new ArrayList<>();

        for (int i = 1; i < length; i++) {
            positions.add(i);
        }

        Collections.shuffle(positions, random);

        int hiddenCount = switch (level) {
            case 0 -> 2;
            case 1 -> 4;
            default -> 7;
        };

        for (int i = 0; i < hiddenCount; i++) {
            partial.set(positions.get(i), -1);
        }

        return new Score(
                Map.of(
                        "title", "La partitura de los silencios",
                        "instructions",
                        "Completa las notas ausentes usando los pasos "
                                + "entre cada pareja de notas consecutivas.",
                        "partialMelody", partial,
                        "steps", steps
                ),
                melody
        );
    }

    private Score generateFragments(int level, Random random) {
        int length = 7 + level * 2;

        List<Integer> melody = new ArrayList<>();
        melody.add(random.nextInt(NOTE_COUNT));

        boolean[][] usedPairs =
                new boolean[NOTE_COUNT][NOTE_COUNT];

        if (!extendMelody(melody, usedPairs, length, random)) {
            throw new IllegalStateException(
                    "Unable to generate a unique melody trail."
            );
        }

        List<List<Integer>> fragments = new ArrayList<>();

        for (int i = 0; i <= length - 3; i++) {
            fragments.add(
                    List.copyOf(melody.subList(i, i + 3))
            );
        }

        List<List<Integer>> shuffled =
                new ArrayList<>(fragments);

        Collections.shuffle(shuffled, random);

        if (shuffled.equals(fragments)) {
            Collections.swap(shuffled, 0, 1);
        }

        return new Score(
                Map.of(
                        "title", "Los fragmentos olvidados",
                        "instructions",
                        "Reconstruye la melodía uniendo los fragmentos. "
                                + "Las dos últimas notas de uno deben coincidir "
                                + "con las dos primeras del siguiente.",
                        "fragments", shuffled
                ),
                melody
        );
    }

    /**
     * Prevents repeated ordered note pairs, making the overlapping
     * fragments form a single directed path.
     */
    private boolean extendMelody(
            List<Integer> melody,
            boolean[][] usedPairs,
            int length,
            Random random
    ) {
        if (melody.size() == length) {
            return true;
        }

        int last = melody.getLast();

        List<Integer> candidates = noteIndices();

        Collections.shuffle(candidates, random);

        for (int next : candidates) {
            if (next == last || usedPairs[last][next]) {
                continue;
            }

            usedPairs[last][next] = true;
            melody.add(next);

            if (extendMelody(melody, usedPairs, length, random)) {
                return true;
            }

            melody.removeLast();
            usedPairs[last][next] = false;
        }

        return false;
    }

    private Score generateDuet(int level, Random random) {
        List<Integer> melody = randomMelody(
                6 + level * 2,
                random
        );

        List<List<Integer>> firstVoice = new ArrayList<>();
        List<List<Integer>> secondVoice = new ArrayList<>();

        int distractorCount = level + 1;

        for (int note : melody) {
            List<Integer> alternatives = noteIndices();

            alternatives.remove(Integer.valueOf(note));

            Collections.shuffle(alternatives, random);

            List<Integer> firstChord = new ArrayList<>();
            List<Integer> secondChord = new ArrayList<>();

            firstChord.add(note);
            secondChord.add(note);

            firstChord.addAll(
                    alternatives.subList(0, distractorCount)
            );

            secondChord.addAll(
                    alternatives.subList(
                            distractorCount,
                            distractorCount * 2
                    )
            );

            firstChord.sort(Integer::compareTo);
            secondChord.sort(Integer::compareTo);

            firstVoice.add(firstChord);
            secondVoice.add(secondChord);
        }

        return new Score(
                Map.of(
                        "title", "El dueto imposible",
                        "instructions",
                        "En cada compás, encuentra la única nota "
                                + "que comparten ambas voces.",
                        "firstVoice", firstVoice,
                        "secondVoice", secondVoice
                ),
                melody
        );
    }

    private List<Integer> randomMelody(
            int length,
            Random random
    ) {
        List<Integer> melody = new ArrayList<>();

        melody.add(random.nextInt(NOTE_COUNT));

        for (int i = 1; i < length; i++) {
            int step = 1 + random.nextInt(NOTE_COUNT - 1);

            melody.add(
                    shiftNote(melody.getLast(), step)
            );
        }

        return melody;
    }

    private List<Integer> noteIndices() {
        List<Integer> notes = new ArrayList<>();

        for (int i = 0; i < NOTE_COUNT; i++) {
            notes.add(i);
        }

        return notes;
    }

    private int shiftNote(int note, int step) {
        return Math.floorMod(note + step, NOTE_COUNT);
    }

    @Override
    public boolean validate(
            Map<String, Object> puzzlePayload,
            Map<String, Object> validationPayload,
            @Nullable Map<String, @Nullable Object> answer
    ) {
        List<Integer> solution = readSolution(
                puzzlePayload,
                validationPayload
        );

        if (answer == null) {
            return false;
        }

        return readNotes(answer.get("notes"), solution.size())
                .map(solution::equals)
                .orElse(false);
    }

    @Override
    public Optional<String> hint(
            Map<String, Object> puzzlePayload,
            Map<String, Object> validationPayload,
            int hintLevel
    ) {
        if (hintLevel < 1) {
            throw new IllegalArgumentException(
                    "Hint level must be greater than zero."
            );
        }

        List<Integer> solution = readSolution(
                puzzlePayload,
                validationPayload
        );

        int phase = readRequiredInt(
                puzzlePayload.get("phaseNumber"),
                1,
                4
        );

        if (hintLevel == 1) {
            return Optional.of(switch (phase) {
                case 1 ->
                        "Cada nota del eco se desplaza la misma distancia.";
                case 2 ->
                        "Empieza por la primera nota de la partitura.";
                case 3 ->
                        "Busca dos fragmentos que compartan dos notas en orden.";
                case 4 ->
                        "Compara las dos voces compás por compás.";
                default ->
                        throw new IllegalStateException("Invalid phase.");
            });
        }

        if (hintLevel == 2) {
            return Optional.of(switch (phase) {
                case 1 ->
                        "Un paso negativo retrocede en la escala; "
                                + "uno positivo avanza.";
                case 2 ->
                        "Continúa desde la nota anterior, incluso si "
                                + "debes cruzar Do o Si.";
                case 3 ->
                        "Empieza por el fragmento cuyas dos primeras notas "
                                + "no aparecen al final de ningún otro.";
                case 4 ->
                        "Descarta todas las notas que solo aparezcan en una voz.";
                default ->
                        throw new IllegalStateException("Invalid phase.");
            });
        }

        int index = hintLevel - 3;

        if (index >= solution.size()) {
            return Optional.empty();
        }

        return Optional.of(
                "La nota " + (index + 1) + " es "
                        + NOTE_NAMES.get(solution.get(index)) + "."
        );
    }

    private List<Integer> readSolution(
            Map<String, Object> puzzlePayload,
            Map<String, Object> validationPayload
    ) {
        int length = readRequiredInt(
                puzzlePayload.get("length"),
                1,
                MAX_MELODY_LENGTH
        );

        return readNotes(
                validationPayload.get("solutionNotes"),
                length
        ).orElseThrow(() -> new IllegalArgumentException(
                "Invalid stored melody."
        ));
    }

    private int readRequiredInt(
            @Nullable Object value,
            int min,
            int max
    ) {
        if (value instanceof Integer number
                && number >= min
                && number <= max) {
            return number;
        }

        if (value instanceof Long number
                && number >= min
                && number <= max) {
            return number.intValue();
        }

        throw new IllegalArgumentException(
                "Invalid stored puzzle data."
        );
    }

    private Optional<List<Integer>> readNotes(
            @Nullable Object rawNotes,
            int expectedLength
    ) {
        if (!(rawNotes instanceof List<?> values)
                || values.size() != expectedLength) {
            return Optional.empty();
        }

        List<Integer> notes = new ArrayList<>(expectedLength);

        for (@Nullable Object value : values) {
            if (value instanceof Integer number
                    && number >= 0
                    && number < NOTE_COUNT) {

                notes.add(number);

            } else if (value instanceof Long number
                    && number >= 0
                    && number < NOTE_COUNT) {

                notes.add(number.intValue());

            } else {
                return Optional.empty();
            }
        }

        return Optional.of(List.copyOf(notes));
    }

    private record Score(
            Map<String, Object> clues,
            List<Integer> solution
    ) {
    }
}