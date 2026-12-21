package io.github.eneassindiosas.accessprotocol;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignPuzzle;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignVisibility;
import io.github.eneassindiosas.accessprotocol.campaign.entity.GenerationMode;
import io.github.eneassindiosas.accessprotocol.campaign.repository.CampaignPuzzleRepository;
import io.github.eneassindiosas.accessprotocol.campaign.repository.CampaignRepository;
import io.github.eneassindiosas.accessprotocol.invitation.service.InvitationService;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleContext;
import io.github.eneassindiosas.accessprotocol.puzzle.engine.PuzzleEngineRegistry;
import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;
import io.github.eneassindiosas.accessprotocol.session.service.GameProgressionService;
import io.github.eneassindiosas.accessprotocol.session.service.GameSessionService;
import io.github.eneassindiosas.accessprotocol.session.service.IssuedGameSession;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Objects;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class ProceduralGenerationIntegrationTests {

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
    private PuzzleEngineRegistry engineRegistry;

    @Test
    void shouldGeneratePrivatePlaythroughsFromTheirOwnSessionSeeds() {
        Campaign campaign = new Campaign(
                "Private procedural campaign",
                null,
                CampaignVisibility.PRIVATE,
                GenerationMode.PROCEDURAL,
                "terminal"
        );
        campaign.activate();
        campaignRepository.save(campaign);

        campaignPuzzleRepository.save(new CampaignPuzzle(
                campaign, "SYSTEM_OVERRIDE", 1, 4,
                Map.of("rewardDigit", 7)
        ));

        var invitation = invitationService.createInvitation(campaign.getId(), null);
        var first = sessionService.startPrivateSession(
                invitation.token(), null, Difficulty.NORMAL
        );
        var second = sessionService.startPrivateSession(
                invitation.token(), null, Difficulty.NORMAL
        );

        assertNotEquals(first.sessionId(), second.sessionId());
        assertGeneratedFromSessionSeed(first);
        assertGeneratedFromSessionSeed(second);

        var initial = Objects.requireNonNull(progressionService.initialize(
                first.sessionId(), first.token()
        ).activePhase());

        var resumed = sessionService.resumePrivateSession(
                invitation.token(), first.sessionId()
        );
        var recovered = Objects.requireNonNull(progressionService.initialize(
                resumed.sessionId(), resumed.token()
        ).activePhase());

        assertEquals(initial.instanceId(), recovered.instanceId());
        assertEquals(initial.puzzlePayload(), recovered.puzzlePayload());
    }

    private void assertGeneratedFromSessionSeed(IssuedGameSession issued) {
        var session = sessionService.requireSession(
                issued.sessionId(), issued.token()
        );
        long phaseSeed = new SplittableRandom(
                session.getGenerationSeed()
        ).nextLong();

        var expected = engineRegistry.requireEngine("SYSTEM_OVERRIDE")
                .generate(new PuzzleContext(
                        phaseSeed, session.getDifficulty(), 1, Map.of()
                ));

        var phase = Objects.requireNonNull(progressionService.initialize(
                issued.sessionId(), issued.token()
        ).activePhase());

        assertEquals(expected.puzzlePayload(), phase.puzzlePayload());
    }
}
