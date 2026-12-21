package io.github.eneassindiosas.accessprotocol.session.service;

import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignPuzzle;
import io.github.eneassindiosas.accessprotocol.campaign.repository.CampaignPuzzleRepository;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.GeneratedPuzzle;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleContext;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleEngine;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleEngineRegistry;
import io.github.eneassindiosas.accessprotocol.puzzle.entity.PuzzleAttempt;
import io.github.eneassindiosas.accessprotocol.puzzle.entity.PuzzleInstance;
import io.github.eneassindiosas.accessprotocol.puzzle.entity.PuzzleStatus;
import io.github.eneassindiosas.accessprotocol.puzzle.repository.PuzzleAttemptRepository;
import io.github.eneassindiosas.accessprotocol.puzzle.repository.PuzzleInstanceRepository;
import io.github.eneassindiosas.accessprotocol.reward.entity.Reward;
import io.github.eneassindiosas.accessprotocol.reward.repository.RewardRepository;
import io.github.eneassindiosas.accessprotocol.session.dto.GameProgress;
import io.github.eneassindiosas.accessprotocol.session.dto.GameProgress.ActivePhase;
import io.github.eneassindiosas.accessprotocol.session.dto.PuzzleSubmissionResult;
import io.github.eneassindiosas.accessprotocol.session.entity.GameSession;
import io.github.eneassindiosas.accessprotocol.session.entity.SessionStatus;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.UUID;

/**
 * Initializes game phases, validates attempts and controls sequential
 * progression and reward issuance.
 */
@Service
@NullMarked
public class GameProgressionService {

    private static final String REWARD_DIGIT = "rewardDigit";
    private static final int MAX_CAMPAIGN_PHASES = 64;
    private static final int MAX_HINT_LEVEL = 3;

    private final GameSessionService sessionService;
    private final CampaignPuzzleRepository campaignPuzzleRepository;
    private final PuzzleInstanceRepository puzzleInstanceRepository;
    private final PuzzleAttemptRepository puzzleAttemptRepository;
    private final RewardRepository rewardRepository;
    private final PuzzleEngineRegistry engineRegistry;

    public GameProgressionService(
            GameSessionService sessionService,
            CampaignPuzzleRepository campaignPuzzleRepository,
            PuzzleInstanceRepository puzzleInstanceRepository,
            PuzzleAttemptRepository puzzleAttemptRepository,
            RewardRepository rewardRepository,
            PuzzleEngineRegistry engineRegistry
    ) {
        this.sessionService = sessionService;
        this.campaignPuzzleRepository = campaignPuzzleRepository;
        this.puzzleInstanceRepository = puzzleInstanceRepository;
        this.puzzleAttemptRepository = puzzleAttemptRepository;
        this.rewardRepository = rewardRepository;
        this.engineRegistry = engineRegistry;
    }

    /**
     * Generates and persists the session phases exactly once.
     * Only the first phase becomes available.
     */
    @Transactional
    public GameProgress initialize(UUID sessionId, String token) {
        GameSession session = sessionService.requireSessionForUpdate(
                sessionId, token
        );

        List<PuzzleInstance> existingPhases = findPhases(session);

        if (!existingPhases.isEmpty()) {
            return toProgress(session, existingPhases);
        }

        requireInProgress(session);

        List<CampaignPuzzle> definitions = campaignPuzzleRepository
                .findAllByCampaign_IdOrderByPositionAsc(
                        session.getCampaign().getId()
                );

        long totalPhases = definitions.stream()
                .mapToLong(CampaignPuzzle::getPhaseCount)
                .sum();

        if (totalPhases < 1 || totalPhases > MAX_CAMPAIGN_PHASES) {
            throw new IllegalStateException(
                    "The campaign has an invalid number of phases."
            );
        }

        SplittableRandom random = new SplittableRandom(
                session.getGenerationSeed()
        );

        List<PuzzleInstance> phases = new ArrayList<>((int) totalPhases);

        for (CampaignPuzzle definition : definitions) {
            // Validate reward configuration before any game phase is persisted.
            requireRewardDigit(definition);

            Map<String, Object> engineConfiguration =
                    new LinkedHashMap<>(definition.getConfiguration());

            engineConfiguration.remove(REWARD_DIGIT);

            PuzzleEngine engine = engineRegistry.requireEngine(
                    definition.getPuzzleType()
            );

            for (int phase = 1; phase <= definition.getPhaseCount(); phase++) {
                PuzzleContext context = new PuzzleContext(
                        random.nextLong(),
                        session.getDifficulty(),
                        phase,
                        engineConfiguration
                );

                GeneratedPuzzle generated = engine.generate(context);

                phases.add(new PuzzleInstance(
                        session,
                        definition,
                        phase,
                        engine.version(),
                        generated.puzzlePayload(),
                        generated.validationPayload()
                ));
            }
        }

        phases.getFirst().unlock();
        List<PuzzleInstance> persisted = puzzleInstanceRepository.saveAll(phases);

        session.recordActivity();

        return toProgress(session, persisted);
    }

    @Transactional(readOnly = true)
    public GameProgress getProgress(UUID sessionId, String token) {
        GameSession session = sessionService.requireSession(sessionId, token);
        return toProgress(session, requireInitializedPhases(session));
    }

    /**
     * Validates a submission using the stored generator version.
     * A repeated submission of an already solved phase does not create
     * another attempt or reward.
     */
    @Transactional
    public PuzzleSubmissionResult submitAnswer(
            UUID sessionId,
            String token,
            UUID instanceId,
            @Nullable Map<String, @Nullable Object> answer
    ) {
        GameSession session = sessionService.requireSessionForUpdate(
                sessionId, token
        );

        List<PuzzleInstance> phases = requireInitializedPhases(session);
        PuzzleInstance instance = requirePhase(phases, instanceId);

        if (instance.getStatus() == PuzzleStatus.SOLVED) {
            return new PuzzleSubmissionResult(
                    true, true, toProgress(session, phases)
            );
        }

        requireInProgress(session);
        requireAvailable(instance);

        int index = phases.indexOf(instance);

        boolean precedingSolved = phases.subList(0, index).stream()
                .allMatch(phase -> phase.getStatus() == PuzzleStatus.SOLVED);

        boolean followingLocked = phases.subList(index + 1, phases.size()).stream()
                .allMatch(phase -> phase.getStatus() == PuzzleStatus.LOCKED);

        if (!precedingSolved || !followingLocked) {
            throw new IllegalStateException("Invalid game progression.");
        }

        PuzzleEngine engine = requireStoredEngine(instance);

        boolean correct = engine.validate(
                instance.getPuzzlePayload(),
                instance.getValidationPayload(),
                answer
        );

        puzzleAttemptRepository.save(new PuzzleAttempt(instance, correct));
        session.recordActivity();

        if (correct) {
            instance.markSolved();

            CampaignPuzzle definition = instance.getCampaignPuzzle();

            if (instance.getPhaseNumber() == definition.getPhaseCount()) {
                rewardRepository.save(new Reward(
                        instance,
                        requireRewardDigit(definition)
                ));
            }

            if (index + 1 < phases.size()) {
                phases.get(index + 1).unlock();
            } else {
                session.complete();
            }
        }

        return new PuzzleSubmissionResult(
                correct, false, toProgress(session, phases)
        );
    }

    /**
     * Returns only a progressively unlocked hint for the available phase.
     */
    @Transactional(readOnly = true)
    public Optional<String> getHint(
            UUID sessionId,
            String token,
            UUID instanceId,
            int hintLevel
    ) {
        GameSession session = sessionService.requireSession(sessionId, token);
        requireInProgress(session);

        PuzzleInstance instance = requirePhase(
                requireInitializedPhases(session),
                instanceId
        );

        requireAvailable(instance);

        long failedAttempts = puzzleAttemptRepository
                .countByPuzzleInstance_IdAndCorrectFalse(instance.getId());

        if (hintLevel < 1 || hintLevel > availableHintLevel(failedAttempts)) {
            throw new IllegalArgumentException("The hint level is not available.");
        }

        return requireStoredEngine(instance).hint(
                instance.getPuzzlePayload(),
                instance.getValidationPayload(),
                hintLevel
        );
    }

    private List<PuzzleInstance> findPhases(GameSession session) {
        return puzzleInstanceRepository
                .findAllByGameSession_IdOrderByCampaignPuzzle_PositionAscPhaseNumberAsc(
                        session.getId()
                );
    }

    private List<PuzzleInstance> requireInitializedPhases(GameSession session) {
        List<PuzzleInstance> phases = findPhases(session);

        if (phases.isEmpty()) {
            throw new IllegalStateException("The game has not been initialized.");
        }

        return phases;
    }

    private PuzzleInstance requirePhase(
            List<PuzzleInstance> phases,
            UUID instanceId
    ) {
        return phases.stream()
                .filter(phase -> phase.getId().equals(instanceId))
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException(
                        "The puzzle phase is invalid or unavailable."
                ));
    }

    private void requireAvailable(PuzzleInstance instance) {
        if (instance.getStatus() != PuzzleStatus.AVAILABLE) {
            throw new IllegalStateException("The puzzle phase is not available.");
        }
    }

    private void requireInProgress(GameSession session) {
        if (session.getStatus() != SessionStatus.IN_PROGRESS) {
            throw new IllegalStateException("The game is not in progress.");
        }
    }

    private PuzzleEngine requireStoredEngine(PuzzleInstance instance) {
        return engineRegistry.requireEngine(
                instance.getCampaignPuzzle().getPuzzleType(),
                instance.getGeneratorVersion()
        );
    }

    private int requireRewardDigit(CampaignPuzzle definition) {
        Object value = definition.getConfiguration().get(REWARD_DIGIT);

        if (!(value instanceof Integer digit) || digit < 0 || digit > 9) {
            throw new IllegalStateException("The puzzle reward digit is not configured correctly.");
        }

        return digit;
    }

    private int availableHintLevel(long failedAttempts) {
        return 1 + (int) Math.min(failedAttempts, MAX_HINT_LEVEL - 1L);
    }

    private GameProgress toProgress(
            GameSession session,
            List<PuzzleInstance> phases
    ) {
        List<PuzzleInstance> available = phases.stream()
                .filter(phase -> phase.getStatus() == PuzzleStatus.AVAILABLE)
                .toList();

        if (available.size() > 1
                || (session.getStatus() == SessionStatus.IN_PROGRESS && available.isEmpty())
                || (session.getStatus() == SessionStatus.COMPLETED && !available.isEmpty())) {
            throw new IllegalStateException("Invalid game progression.");
        }

        ActivePhase activePhase = available.isEmpty()
                ? null
                : toActivePhase(available.getFirst());

        int completedPhases = (int) phases.stream()
                .filter(phase -> phase.getStatus() == PuzzleStatus.SOLVED)
                .count();

        List<GameProgress.UnlockedReward> rewards = rewardRepository
                .findAllByGameSession_IdOrderByCampaignPuzzle_PositionAsc(session.getId())
                .stream()
                .map(reward -> new GameProgress.UnlockedReward(
                        reward.getCampaignPuzzle().getPosition(),
                        reward.getRewardDigit()
                ))
                .toList();

        return new GameProgress(
                session.getId(),
                session.getCampaign().getName(),
                session.getCampaign().getThemeKey(),
                session.getDifficulty(),
                session.getStatus(),
                completedPhases,
                phases.size(),
                activePhase,
                rewards
        );
    }

    private ActivePhase toActivePhase(PuzzleInstance phase) {
        CampaignPuzzle definition = phase.getCampaignPuzzle();

        long failedAttempts = puzzleAttemptRepository
                .countByPuzzleInstance_IdAndCorrectFalse(phase.getId());

        return new ActivePhase(
                phase.getId(),
                definition.getPuzzleType(),
                definition.getPosition(),
                phase.getPhaseNumber(),
                definition.getPhaseCount(),
                failedAttempts,
                availableHintLevel(failedAttempts),
                phase.getPuzzlePayload()
        );
    }
}
