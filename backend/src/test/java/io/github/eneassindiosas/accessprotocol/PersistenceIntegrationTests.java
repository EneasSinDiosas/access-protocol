package io.github.eneassindiosas.accessprotocol;

import io.github.eneassindiosas.accessprotocol.campaign.entity.*;
import io.github.eneassindiosas.accessprotocol.campaign.repository.*;
import io.github.eneassindiosas.accessprotocol.invitation.entity.Invitation;
import io.github.eneassindiosas.accessprotocol.invitation.repository.InvitationRepository;
import io.github.eneassindiosas.accessprotocol.session.entity.*;
import io.github.eneassindiosas.accessprotocol.session.repository.GameSessionRepository;
import io.github.eneassindiosas.accessprotocol.puzzle.entity.*;
import io.github.eneassindiosas.accessprotocol.puzzle.repository.*;
import io.github.eneassindiosas.accessprotocol.reward.entity.Reward;
import io.github.eneassindiosas.accessprotocol.reward.repository.RewardRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class PersistenceIntegrationTests {

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private CampaignPuzzleRepository campaignPuzzleRepository;

    @Autowired
    private InvitationRepository invitationRepository;

    @Autowired
    private GameSessionRepository gameSessionRepository;

    @Autowired
    private PuzzleInstanceRepository puzzleInstanceRepository;

    @Autowired
    private PuzzleAttemptRepository puzzleAttemptRepository;

    @Autowired
    private RewardRepository rewardRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldDiscoverOnlyActivePublicCampaigns() {
        Campaign publicCampaign = new Campaign(
                "Public campaign",
                "public-test",
                CampaignVisibility.PUBLIC,
                GenerationMode.PROCEDURAL,
                "terminal"
        );

        publicCampaign.activate();

        Campaign privateCampaign = new Campaign(
                "Private campaign",
                null,
                CampaignVisibility.PRIVATE,
                GenerationMode.PROCEDURAL,
                "terminal"
        );

        privateCampaign.activate();

        Campaign inactiveCampaign = new Campaign(
                "Inactive campaign",
                "inactive-test",
                CampaignVisibility.PUBLIC,
                GenerationMode.PROCEDURAL,
                "terminal"
        );

        campaignRepository.saveAll(
                List.of(publicCampaign, privateCampaign, inactiveCampaign)
        );

        flushAndClear();

        Campaign loadedCampaign = campaignRepository
                .findBySlugAndVisibilityAndActiveTrue(
                        "public-test",
                        CampaignVisibility.PUBLIC
                )
                .orElseThrow();

        assertEquals(publicCampaign.getId(), loadedCampaign.getId());
        assertEquals(GenerationMode.PROCEDURAL, loadedCampaign.getGenerationMode());
        assertNotNull(loadedCampaign.getCreatedAt());

        List<UUID> visibleCampaignIds = campaignRepository
                .findAllByVisibilityAndActiveTrueOrderByNameAsc(
                        CampaignVisibility.PUBLIC
                )
                .stream()
                .map(Campaign::getId)
                .toList();

        assertTrue(visibleCampaignIds.contains(publicCampaign.getId()));
        assertFalse(visibleCampaignIds.contains(privateCampaign.getId()));
        assertFalse(visibleCampaignIds.contains(inactiveCampaign.getId()));
    }

    @Test
    void shouldPersistPuzzleConfigurationAndOrder() {
        Campaign campaign = createPublicCampaign();

        CampaignPuzzle secondPuzzle = new CampaignPuzzle(
                campaign,
                "SYSTEM_OVERRIDE",
                2,
                4,
                Map.of("mode", "standard")
        );

        CampaignPuzzle firstPuzzle = new CampaignPuzzle(
                campaign,
                "POWER_RESTORATION",
                1,
                4,
                Map.of(
                        "board", "small",
                        "options", Map.of("rotationEnabled", true)
                )
        );

        campaignPuzzleRepository.saveAll(
                List.of(secondPuzzle, firstPuzzle)
        );

        flushAndClear();

        List<CampaignPuzzle> puzzles = campaignPuzzleRepository
                .findAllByCampaign_IdOrderByPositionAsc(campaign.getId());

        assertEquals(2, puzzles.size());
        assertEquals(firstPuzzle.getId(), puzzles.getFirst().getId());
        assertEquals(secondPuzzle.getId(), puzzles.getLast().getId());

        assertEquals(4, puzzles.getFirst().getPhaseCount());

        assertEquals(
                Map.of(
                        "board", "small",
                        "options", Map.of("rotationEnabled", true)
                ),
                puzzles.getFirst().getConfiguration()
        );
    }

    @Test
    void shouldPersistInvitationAndGameSession() {
        Campaign campaign = new Campaign(
                "Private test campaign",
                null,
                CampaignVisibility.PRIVATE,
                GenerationMode.PROCEDURAL,
                "terminal"
        );

        campaign.activate();
        campaignRepository.save(campaign);

        Invitation invitation = invitationRepository.save(
                new Invitation(
                        campaign,
                        testHash(1),
                        Instant.now().plusSeconds(3600)
                )
        );

        GameSession session = gameSessionRepository.save(
                new GameSession(
                        campaign,
                        invitation,
                        testHash(2),
                        "Test player",
                        Difficulty.NORMAL,
                        42L,
                        Instant.now().plusSeconds(7200)
                )
        );

        flushAndClear();

        Invitation loadedInvitation = invitationRepository
                .findByTokenHash(testHash(1))
                .orElseThrow();

        GameSession loadedSession = gameSessionRepository
                .findBySessionTokenHash(testHash(2))
                .orElseThrow();

        assertEquals(invitation.getId(), loadedInvitation.getId());
        assertEquals(session.getId(), loadedSession.getId());

        Invitation sessionInvitation = loadedSession.getInvitation();

        assertNotNull(sessionInvitation);
        assertEquals(loadedInvitation.getId(), sessionInvitation.getId());

        assertEquals(Difficulty.NORMAL, loadedSession.getDifficulty());
        assertEquals(SessionStatus.IN_PROGRESS, loadedSession.getStatus());
        assertEquals(42L, loadedSession.getGenerationSeed());

        assertTrue(loadedInvitation.isUsableAt(Instant.now()));

        loadedInvitation.revoke();

        flushAndClear();

        Invitation revokedInvitation = invitationRepository
                .findById(invitation.getId())
                .orElseThrow();

        assertNotNull(revokedInvitation.getRevokedAt());
        assertFalse(revokedInvitation.isUsableAt(Instant.now()));
    }

    @Test
    void shouldPersistPuzzleProgressAttemptsAndReward() {
        Campaign campaign = createPublicCampaign();

        CampaignPuzzle campaignPuzzle = campaignPuzzleRepository.save(
                new CampaignPuzzle(
                        campaign,
                        "POWER_RESTORATION",
                        1,
                        2,
                        Map.of()
                )
        );

        GameSession session = createPublicSession(campaign);

        PuzzleInstance firstPhase = createPhase(
                session,
                campaignPuzzle,
                1
        );

        firstPhase.unlock();

        puzzleAttemptRepository.save(
                new PuzzleAttempt(firstPhase, false)
        );

        puzzleAttemptRepository.save(
                new PuzzleAttempt(firstPhase, true)
        );

        firstPhase.markSolved();

        PuzzleInstance finalPhase = createPhase(
                session,
                campaignPuzzle,
                2
        );

        finalPhase.unlock();

        puzzleAttemptRepository.save(
                new PuzzleAttempt(finalPhase, true)
        );

        finalPhase.markSolved();

        rewardRepository.save(new Reward(finalPhase, 7));

        session.complete();

        flushAndClear();

        List<PuzzleInstance> phases = puzzleInstanceRepository
                .findAllByGameSession_IdAndCampaignPuzzle_IdOrderByPhaseNumberAsc(
                        session.getId(),
                        campaignPuzzle.getId()
                );

        assertEquals(2, phases.size());

        assertTrue(
                phases.stream().allMatch(
                        phase -> phase.getStatus() == PuzzleStatus.SOLVED
                )
        );

        assertNotNull(phases.getFirst().getSolvedAt());

        assertEquals(
                Map.of("board", "test-board"),
                phases.getFirst().getPuzzlePayload()
        );

        assertEquals(
                Map.of("expected", "test-solution"),
                phases.getFirst().getValidationPayload()
        );

        assertEquals(
                2L,
                puzzleAttemptRepository.countByPuzzleInstance_Id(
                        firstPhase.getId()
                )
        );

        assertEquals(
                1L,
                puzzleAttemptRepository.countByPuzzleInstance_IdAndCorrectFalse(
                        firstPhase.getId()
                )
        );

        List<Reward> rewards = rewardRepository
                .findAllByGameSession_IdOrderByCampaignPuzzle_PositionAsc(
                        session.getId()
                );

        assertEquals(1, rewards.size());
        assertEquals((short) 7, rewards.getFirst().getRewardDigit());

        assertEquals(
                finalPhase.getId(),
                rewards.getFirst().getFinalInstance().getId()
        );

        GameSession completedSession = gameSessionRepository
                .findById(session.getId())
                .orElseThrow();

        assertEquals(SessionStatus.COMPLETED, completedSession.getStatus());
        assertNotNull(completedSession.getCompletedAt());
    }

    @Test
    void shouldRejectInvalidPuzzleAndRewardTransitions() {
        Campaign campaign = createPublicCampaign();

        CampaignPuzzle campaignPuzzle = campaignPuzzleRepository.save(
                new CampaignPuzzle(
                        campaign,
                        "POWER_RESTORATION",
                        1,
                        2,
                        Map.of()
                )
        );

        GameSession session = createPublicSession(campaign);

        PuzzleInstance firstPhase = createPhase(
                session,
                campaignPuzzle,
                1
        );

        assertThrows(
                IllegalStateException.class,
                firstPhase::markSolved
        );

        firstPhase.unlock();
        firstPhase.markSolved();

        assertThrows(
                IllegalArgumentException.class,
                () -> new Reward(firstPhase, 7)
        );

        PuzzleInstance finalPhase = createPhase(
                session,
                campaignPuzzle,
                2
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new Reward(finalPhase, 7)
        );

        finalPhase.unlock();
        finalPhase.markSolved();

        assertThrows(
                IllegalArgumentException.class,
                () -> new Reward(finalPhase, 10)
        );
    }

    private Campaign createPublicCampaign() {
        Campaign campaign = new Campaign(
                "Test campaign",
                UUID.randomUUID().toString(),
                CampaignVisibility.PUBLIC,
                GenerationMode.PROCEDURAL,
                "terminal"
        );

        campaign.activate();

        return campaignRepository.save(campaign);
    }

    private GameSession createPublicSession(Campaign campaign) {
        return gameSessionRepository.save(
                new GameSession(
                        campaign,
                        null,
                        testHash(3),
                        "Test player",
                        Difficulty.NORMAL,
                        42L,
                        Instant.now().plusSeconds(3600)
                )
        );
    }

    private PuzzleInstance createPhase(
            GameSession session,
            CampaignPuzzle campaignPuzzle,
            int phaseNumber
    ) {
        return puzzleInstanceRepository.save(
                new PuzzleInstance(
                        session,
                        campaignPuzzle,
                        phaseNumber,
                        "test-v1",
                        Map.of("board", "test-board"),
                        Map.of("expected", "test-solution")
                )
        );
    }

    private byte[] testHash(int marker) {
        byte[] hash = new byte[32];
        hash[0] = (byte) marker;
        return hash;
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}