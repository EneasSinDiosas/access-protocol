package io.github.eneassindiosas.accessprotocol;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignVisibility;
import io.github.eneassindiosas.accessprotocol.campaign.entity.GenerationMode;
import io.github.eneassindiosas.accessprotocol.campaign.repository.CampaignRepository;
import io.github.eneassindiosas.accessprotocol.invitation.entity.Invitation;
import io.github.eneassindiosas.accessprotocol.invitation.service.InvitationService;
import io.github.eneassindiosas.accessprotocol.invitation.service.IssuedInvitation;
import io.github.eneassindiosas.accessprotocol.session.dto.PrivateSessionSummary;
import io.github.eneassindiosas.accessprotocol.session.entity.Difficulty;
import io.github.eneassindiosas.accessprotocol.session.entity.GameSession;
import io.github.eneassindiosas.accessprotocol.session.entity.SessionStatus;
import io.github.eneassindiosas.accessprotocol.session.service.GameSessionService;
import io.github.eneassindiosas.accessprotocol.session.service.IssuedGameSession;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class GameSessionServiceIntegrationTests {

    @Autowired
    private GameSessionService gameSessionService;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private InvitationService invitationService;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldCreatePublicSessionWithSelectedDifficulty() {
        Campaign campaign = createPublicCampaign();

        IssuedGameSession issued = gameSessionService.startPublicSession(
                Objects.requireNonNull(campaign.getSlug()),
                "Test player",
                Difficulty.EASY
        );

        GameSession session = gameSessionService.requireSession(
                issued.sessionId(),
                issued.token()
        );

        assertEquals(campaign.getId(), session.getCampaign().getId());
        assertEquals(Difficulty.EASY, session.getDifficulty());
        assertEquals(SessionStatus.IN_PROGRESS, session.getStatus());
        assertEquals("Test player", session.getPlayerAlias());
        assertNull(session.getInvitation());
    }

    @Test
    void shouldCreateMultiplePrivatePlaythroughs() {
        IssuedInvitation invitation = createPrivateInvitation();

        IssuedGameSession first = gameSessionService.startPrivateSession(
                invitation.token(),
                null,
                Difficulty.NORMAL
        );

        IssuedGameSession second = gameSessionService.startPrivateSession(
                invitation.token(),
                null,
                Difficulty.HARD
        );

        GameSession firstSession = gameSessionService.requireSession(
                first.sessionId(),
                first.token()
        );

        GameSession secondSession = gameSessionService.requireSession(
                second.sessionId(),
                second.token()
        );

        assertNotEquals(first.sessionId(), second.sessionId());
        assertNotEquals(first.token(), second.token());
        assertEquals(Difficulty.NORMAL, firstSession.getDifficulty());
        assertEquals(Difficulty.HARD, secondSession.getDifficulty());

        Invitation firstInvitation = firstSession.getInvitation();
        Invitation secondInvitation = secondSession.getInvitation();

        assertNotNull(firstInvitation);
        assertNotNull(secondInvitation);

        assertEquals(firstInvitation.getId(), secondInvitation.getId());
    }

    @Test
    void shouldRejectTokenFromAnotherSession() {
        Campaign campaign = createPublicCampaign();

        IssuedGameSession first = gameSessionService.startPublicSession(
                Objects.requireNonNull(campaign.getSlug()),
                "First player",
                Difficulty.NORMAL
        );

        IssuedGameSession second = gameSessionService.startPublicSession(
                Objects.requireNonNull(campaign.getSlug()),
                "Second player",
                Difficulty.NORMAL
        );

        assertThrows(
                AccessDeniedException.class,
                () -> gameSessionService.requireSession(
                        first.sessionId(),
                        second.token()
                )
        );
    }

    @Test
    void shouldRejectExpiredSession() {
        Campaign campaign = createPublicCampaign();

        IssuedGameSession issued = gameSessionService.startPublicSession(
                Objects.requireNonNull(campaign.getSlug()),
                "Test player",
                Difficulty.NORMAL
        );

        entityManager.flush();

        jdbcTemplate.update("""
                UPDATE game_sessions
                SET created_at = CURRENT_TIMESTAMP - INTERVAL '2 days',
                    last_activity_at = CURRENT_TIMESTAMP - INTERVAL '2 days',
                    access_expires_at = CURRENT_TIMESTAMP - INTERVAL '1 day'
                WHERE id = ?
                """,
                issued.sessionId()
        );

        entityManager.clear();

        assertThrows(
                AccessDeniedException.class,
                () -> gameSessionService.requireSession(
                        issued.sessionId(),
                        issued.token()
                )
        );
    }

    @Test
    void shouldRejectSessionAfterInvitationRevocation() {
        IssuedInvitation invitation = createPrivateInvitation();

        IssuedGameSession issued = gameSessionService.startPrivateSession(
                invitation.token(),
                null,
                Difficulty.HARD
        );

        invitationService.revokeInvitation(invitation.invitationId());

        assertThrows(
                AccessDeniedException.class,
                () -> gameSessionService.requireSession(
                        issued.sessionId(),
                        issued.token()
                )
        );
    }

    @Test
    void shouldRejectAbandonedSession() {
        Campaign campaign = createPublicCampaign();

        IssuedGameSession issued = gameSessionService.startPublicSession(
                Objects.requireNonNull(campaign.getSlug()),
                "Test player",
                Difficulty.NORMAL
        );

        GameSession session = gameSessionService.requireSession(
                issued.sessionId(),
                issued.token()
        );

        session.abandon();

        assertThrows(
                AccessDeniedException.class,
                () -> gameSessionService.requireSession(
                        issued.sessionId(),
                        issued.token()
                )
        );
    }

    @Test
    void shouldRecoverExpiredPrivateSession() {
        IssuedInvitation invitation = createPrivateInvitation();

        IssuedGameSession original = gameSessionService.startPrivateSession(
                invitation.token(),
                null,
                Difficulty.HARD
        );

        GameSession originalSession = gameSessionService.requireSession(
                original.sessionId(),
                original.token()
        );

        long originalSeed = originalSession.getGenerationSeed();

        entityManager.flush();

        jdbcTemplate.update("""
                UPDATE game_sessions
                SET created_at = CURRENT_TIMESTAMP - INTERVAL '2 days',
                    last_activity_at = CURRENT_TIMESTAMP - INTERVAL '2 days',
                    access_expires_at = CURRENT_TIMESTAMP - INTERVAL '1 day'
                WHERE id = ?
                """,
                original.sessionId()
        );

        entityManager.clear();

        IssuedGameSession recovered = gameSessionService.resumePrivateSession(
                invitation.token(),
                original.sessionId()
        );

        entityManager.flush();
        entityManager.clear();

        GameSession recoveredSession = gameSessionService.requireSession(
                recovered.sessionId(),
                recovered.token()
        );

        assertEquals(original.sessionId(), recovered.sessionId());
        assertNotEquals(original.token(), recovered.token());
        assertEquals(originalSeed, recoveredSession.getGenerationSeed());
        assertEquals(Difficulty.HARD, recoveredSession.getDifficulty());
        assertEquals(SessionStatus.IN_PROGRESS, recoveredSession.getStatus());
        assertTrue(recovered.accessExpiresAt().isAfter(Instant.now()));

        assertThrows(
                AccessDeniedException.class,
                () -> gameSessionService.requireSession(
                        original.sessionId(),
                        original.token()
                )
        );
    }

    @Test
    void shouldRejectRecoveryFromAnotherInvitation() {
        IssuedInvitation firstInvitation = createPrivateInvitation();

        Campaign campaign = invitationService.resolveInvitation(
                firstInvitation.token()
        ).getCampaign();

        IssuedInvitation secondInvitation = invitationService.createInvitation(
                campaign.getId(),
                null
        );

        IssuedGameSession session = gameSessionService.startPrivateSession(
                firstInvitation.token(),
                null,
                Difficulty.NORMAL
        );

        assertThrows(
                AccessDeniedException.class,
                () -> gameSessionService.resumePrivateSession(
                        secondInvitation.token(),
                        session.sessionId()
                )
        );
    }

    @Test
    void shouldListOnlySessionsBelongingToInvitation() {
        IssuedInvitation firstInvitation = createPrivateInvitation();

        Campaign campaign = invitationService.resolveInvitation(
                firstInvitation.token()
        ).getCampaign();

        IssuedInvitation secondInvitation = invitationService.createInvitation(
                campaign.getId(),
                null
        );

        IssuedGameSession firstSession = gameSessionService.startPrivateSession(
                firstInvitation.token(),
                null,
                Difficulty.HARD
        );

        gameSessionService.startPrivateSession(
                secondInvitation.token(),
                null,
                Difficulty.EASY
        );

        List<PrivateSessionSummary> sessions =
                gameSessionService.listPrivateSessions(firstInvitation.token());

        assertEquals(1, sessions.size());
        assertEquals(firstSession.sessionId(), sessions.getFirst().sessionId());
        assertEquals(Difficulty.HARD, sessions.getFirst().difficulty());
    }

    @Test
    void shouldRejectRecoveryAfterInvitationRevocation() {
        IssuedInvitation invitation = createPrivateInvitation();

        IssuedGameSession issued = gameSessionService.startPrivateSession(
                invitation.token(),
                null,
                Difficulty.NORMAL
        );

        invitationService.revokeInvitation(invitation.invitationId());

        assertThrows(
                AccessDeniedException.class,
                () -> gameSessionService.resumePrivateSession(
                        invitation.token(),
                        issued.sessionId()
                )
        );
    }

    private Campaign createPublicCampaign() {
        Campaign campaign = new Campaign(
                "Public campaign",
                "session-public-test",
                CampaignVisibility.PUBLIC,
                GenerationMode.PROCEDURAL,
                "terminal"
        );

        campaign.activate();

        return campaignRepository.save(campaign);
    }

    private IssuedInvitation createPrivateInvitation() {
        Campaign campaign = new Campaign(
                "Private campaign",
                null,
                CampaignVisibility.PRIVATE,
                GenerationMode.PROCEDURAL,
                "terminal"
        );

        campaign.activate();
        campaignRepository.save(campaign);

        return invitationService.createInvitation(
                campaign.getId(),
                null
        );
    }
}