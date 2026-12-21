package io.github.eneassindiosas.accessprotocol;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignPuzzle;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignVisibility;
import io.github.eneassindiosas.accessprotocol.campaign.entity.GenerationMode;
import io.github.eneassindiosas.accessprotocol.campaign.repository.CampaignPuzzleRepository;
import io.github.eneassindiosas.accessprotocol.campaign.repository.CampaignRepository;
import io.github.eneassindiosas.accessprotocol.invitation.service.InvitationService;
import io.github.eneassindiosas.accessprotocol.puzzle.entity.PuzzleInstance;
import io.github.eneassindiosas.accessprotocol.puzzle.repository.PuzzleAttemptRepository;
import io.github.eneassindiosas.accessprotocol.puzzle.repository.PuzzleInstanceRepository;
import io.github.eneassindiosas.accessprotocol.session.dto.GameProgress;
import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;
import io.github.eneassindiosas.accessprotocol.session.entity.SessionStatus;
import io.github.eneassindiosas.accessprotocol.session.service.GameProgressionService;
import io.github.eneassindiosas.accessprotocol.session.service.GameSessionService;
import io.github.eneassindiosas.accessprotocol.session.service.IssuedGameSession;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class GameProgressionServiceIntegrationTests {

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private CampaignPuzzleRepository campaignPuzzleRepository;

    @Autowired
    private InvitationService invitationService;

    @Autowired
    private GameSessionService sessionService;

    @Autowired
    private GameProgressionService progressionService;

    @Autowired
    private PuzzleInstanceRepository puzzleInstanceRepository;

    @Autowired
    private PuzzleAttemptRepository puzzleAttemptRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldCompletePrivateCampaignAndRevealOneDigitPerPuzzle() {
        var issued = createSession();
        var sessionId = issued.sessionId();
        var token = issued.token();

        var initial = progressionService.initialize(
                sessionId, token
        );

        var phases = puzzleInstanceRepository
                .findAllByGameSession_IdOrderByCampaignPuzzle_PositionAscPhaseNumberAsc(
                        sessionId
                );

        assertEquals(6, initial.totalPhases());
        assertEquals(6, phases.size());
        assertEquals(0, initial.completedPhases());
        assertTrue(initial.rewards().isEmpty());

        assertEquals(
                initial,
                progressionService.getProgress(sessionId, token)
        );

        var firstId = phases.getFirst().getId();

        assertEquals(
                firstId,
                Objects.requireNonNull(initial.activePhase()).instanceId()
        );

        assertTrue(
                progressionService.getHint(
                        sessionId, token, firstId, 1
                ).isPresent()
        );

        var incorrect = progressionService.submitAnswer(
                sessionId, token, firstId, Map.of()
        );

        assertFalse(incorrect.correct());
        assertEquals(0, incorrect.progress().completedPhases());

        var active = Objects.requireNonNull(
                incorrect.progress().activePhase()
        );

        assertEquals(firstId, active.instanceId());
        assertEquals(1L, active.failedAttempts());
        assertEquals(2, active.availableHintLevel());

        assertTrue(
                progressionService.getHint(
                        sessionId, token, firstId, 2
                ).isPresent()
        );

        for (int i = 0; i < phases.size(); i++) {
            var phase = phases.get(i);

            var result = progressionService.submitAnswer(
                    sessionId,
                    token,
                    phase.getId(),
                    correctAnswer(phase)
            );

            assertTrue(result.correct());
            assertFalse(result.alreadySolved());

            assertEquals(
                    i + 1,
                    result.progress().completedPhases()
            );

            assertEquals(
                    (i + 1) / 3,
                    result.progress().rewards().size()
            );

            if (i < phases.size() - 1) {
                assertEquals(
                        SessionStatus.IN_PROGRESS,
                        result.progress().status()
                );

                assertEquals(
                        phases.get(i + 1).getId(),
                        Objects.requireNonNull(
                                result.progress().activePhase()
                        ).instanceId()
                );
            } else {
                assertEquals(
                        SessionStatus.COMPLETED,
                        result.progress().status()
                );

                assertNull(result.progress().activePhase());
            }

            var repeated = progressionService.submitAnswer(
                    sessionId, token, phase.getId(), Map.of()
            );

            assertTrue(repeated.alreadySolved());

            assertEquals(
                    result.progress(),
                    repeated.progress()
            );

            assertEquals(
                    i == 0 ? 2L : 1L,
                    puzzleAttemptRepository.countByPuzzleInstance_Id(
                            phase.getId()
                    )
            );
        }

        entityManager.flush();
        entityManager.clear();

        var completed = progressionService.getProgress(
                sessionId, token
        );

        assertEquals(
                SessionStatus.COMPLETED,
                completed.status()
        );

        assertEquals(6, completed.completedPhases());

        assertEquals(
                List.of(
                        new GameProgress.UnlockedReward(1, 2),
                        new GameProgress.UnlockedReward(2, 8)
                ),
                completed.rewards()
        );
    }

    @Test
    void shouldRejectAnswerForLockedPhase() {
        var issued = createSession();

        progressionService.initialize(
                issued.sessionId(),
                issued.token()
        );

        var locked = puzzleInstanceRepository
                .findAllByGameSession_IdOrderByCampaignPuzzle_PositionAscPhaseNumberAsc(
                        issued.sessionId()
                )
                .get(1);

        assertThrows(
                IllegalStateException.class,
                () -> progressionService.submitAnswer(
                        issued.sessionId(),
                        issued.token(),
                        locked.getId(),
                        correctAnswer(locked)
                )
        );
    }

    @Test
    void shouldRejectHintBeforeItIsUnlocked() {
        var issued = createSession();

        var first = Objects.requireNonNull(
                progressionService.initialize(
                        issued.sessionId(),
                        issued.token()
                ).activePhase()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> progressionService.getHint(
                        issued.sessionId(),
                        issued.token(),
                        first.instanceId(),
                        2
                )
        );
    }

    private IssuedGameSession createSession() {
        var campaign = new Campaign(
                "Private progression test",
                null,
                CampaignVisibility.PRIVATE,
                GenerationMode.PROCEDURAL,
                "terminal"
        );

        campaign.activate();
        campaignRepository.save(campaign);

        campaignPuzzleRepository.save(
                new CampaignPuzzle(
                        campaign,
                        "SYSTEM_OVERRIDE",
                        1,
                        3,
                        Map.of("rewardDigit", 2)
                )
        );

        campaignPuzzleRepository.save(
                new CampaignPuzzle(
                        campaign,
                        "DATA_RECONSTRUCTION",
                        2,
                        3,
                        Map.of("rewardDigit", 8)
                )
        );

        var invitation = invitationService.createInvitation(
                campaign.getId(),
                null
        );

        return sessionService.startPrivateSession(
                invitation.token(),
                null,
                Difficulty.NORMAL
        );
    }

    private Map<String, Object> correctAnswer(PuzzleInstance phase) {
        var validation = phase.getValidationPayload();

        return switch (phase.getCampaignPuzzle().getPuzzleType()) {
            case "SYSTEM_OVERRIDE" ->
                    Map.of(
                            "presses",
                            Objects.requireNonNull(
                                    validation.get("solutionPresses")
                            )
                    );

            case "DATA_RECONSTRUCTION" ->
                    Map.of(
                            "pixels",
                            Objects.requireNonNull(
                                    validation.get("solutionPixels")
                            )
                    );

            default -> throw new IllegalStateException(
                    "Unexpected puzzle type in test."
            );
        };
    }
}