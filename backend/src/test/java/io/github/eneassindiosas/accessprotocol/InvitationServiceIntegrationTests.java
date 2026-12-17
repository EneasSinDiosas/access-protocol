package io.github.eneassindiosas.accessprotocol;

import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignVisibility;
import io.github.eneassindiosas.accessprotocol.campaign.entity.GenerationMode;
import io.github.eneassindiosas.accessprotocol.campaign.repository.CampaignRepository;
import io.github.eneassindiosas.accessprotocol.invitation.entity.Invitation;
import io.github.eneassindiosas.accessprotocol.invitation.service.InvitationService;
import io.github.eneassindiosas.accessprotocol.invitation.service.IssuedInvitation;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class InvitationServiceIntegrationTests {

    @Autowired
    private InvitationService invitationService;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldIssueReusableInvitation() {
        Campaign campaign = createPrivateCampaign(true);

        IssuedInvitation issuedInvitation =
                invitationService.createInvitation(
                        campaign.getId(),
                        Instant.now().plusSeconds(3600)
                );

        Invitation firstAccess = invitationService.resolveInvitation(
                issuedInvitation.token()
        );

        Invitation secondAccess = invitationService.resolveInvitation(
                issuedInvitation.token()
        );

        assertEquals(firstAccess.getId(), secondAccess.getId());
        assertEquals(campaign.getId(), secondAccess.getCampaign().getId());
    }

    @Test
    void shouldSupportPermanentInvitations() {
        Campaign campaign = createPrivateCampaign(true);

        IssuedInvitation issuedInvitation =
                invitationService.createInvitation(
                        campaign.getId(),
                        null
                );

        assertNull(issuedInvitation.expiresAt());

        entityManager.flush();
        entityManager.clear();

        Invitation invitation = invitationService.resolveInvitation(
                issuedInvitation.token()
        );

        assertNull(invitation.getExpiresAt());

        Instant futureDate = Instant.now().plus(Duration.ofDays(3650));

        assertTrue(invitation.isUsableAt(futureDate));

        invitationService.revokeInvitation(invitation.getId());

        assertThrows(
                AccessDeniedException.class,
                () -> invitationService.resolveInvitation(
                        issuedInvitation.token()
                )
        );
    }

    @Test
    void shouldRejectInvalidInvitationToken() {
        assertThrows(
                AccessDeniedException.class,
                () -> invitationService.resolveInvitation("invalid-token")
        );

        assertThrows(
                AccessDeniedException.class,
                () -> invitationService.resolveInvitation("A".repeat(43))
        );
    }

    @Test
    void shouldRejectRevokedInvitation() {
        Campaign campaign = createPrivateCampaign(true);

        IssuedInvitation invitation =
                invitationService.createInvitation(
                        campaign.getId(),
                        Instant.now().plusSeconds(3600)
                );

        invitationService.revokeInvitation(invitation.invitationId());

        assertThrows(
                AccessDeniedException.class,
                () -> invitationService.resolveInvitation(invitation.token())
        );
    }

    @Test
    void shouldRejectInactiveCampaignInvitation() {
        Campaign campaign = createPrivateCampaign(false);

        IssuedInvitation invitation =
                invitationService.createInvitation(
                        campaign.getId(),
                        Instant.now().plusSeconds(3600)
                );

        assertThrows(
                AccessDeniedException.class,
                () -> invitationService.resolveInvitation(invitation.token())
        );
    }

    @Test
    void shouldRejectExpiredInvitation() {
        Campaign campaign = createPrivateCampaign(true);

        IssuedInvitation invitation =
                invitationService.createInvitation(
                        campaign.getId(),
                        Instant.now().plusSeconds(3600)
                );

        entityManager.flush();

        jdbcTemplate.update("""
                UPDATE invitations
                SET created_at = CURRENT_TIMESTAMP - INTERVAL '2 days',
                    expires_at = CURRENT_TIMESTAMP - INTERVAL '1 day'
                WHERE id = ?
                """,
                invitation.invitationId()
        );

        entityManager.clear();

        assertThrows(
                AccessDeniedException.class,
                () -> invitationService.resolveInvitation(invitation.token())
        );
    }

    @Test
    void shouldRejectInvitationForPublicCampaign() {
        Campaign campaign = campaignRepository.save(
                new Campaign(
                        "Public campaign",
                        "public-invitation-test",
                        CampaignVisibility.PUBLIC,
                        GenerationMode.PROCEDURAL,
                        "terminal"
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> invitationService.createInvitation(
                        campaign.getId(),
                        Instant.now().plusSeconds(3600)
                )
        );
    }

    private Campaign createPrivateCampaign(boolean active) {
        Campaign campaign = new Campaign(
                "Private test campaign",
                null,
                CampaignVisibility.PRIVATE,
                GenerationMode.PROCEDURAL,
                "terminal"
        );

        if (active) {
            campaign.activate();
        }

        return campaignRepository.save(campaign);
    }
}