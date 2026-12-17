package io.github.eneassindiosas.accessprotocol;

import io.github.eneassindiosas.accessprotocol.campaign.dto.PublicCampaignSummary;
import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignVisibility;
import io.github.eneassindiosas.accessprotocol.campaign.entity.GenerationMode;
import io.github.eneassindiosas.accessprotocol.campaign.repository.CampaignRepository;
import io.github.eneassindiosas.accessprotocol.campaign.service.CampaignService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class CampaignServiceIntegrationTests {

    @Autowired
    private CampaignService campaignService;

    @Autowired
    private CampaignRepository campaignRepository;

    @Test
    void shouldExposeOnlyActivePublicCampaigns() {
        createCampaign(
                "Public campaign",
                "public-test",
                CampaignVisibility.PUBLIC,
                true
        );

        createCampaign(
                "Inactive campaign",
                "inactive-test",
                CampaignVisibility.PUBLIC,
                false
        );

        createCampaign(
                "Private campaign",
                null,
                CampaignVisibility.PRIVATE,
                true
        );

        List<PublicCampaignSummary> campaigns =
                campaignService.listPublicCampaigns();

        assertTrue(
                campaigns.stream().anyMatch(
                        campaign -> "public-test".equals(campaign.slug())
                )
        );

        assertFalse(
                campaigns.stream().anyMatch(
                        campaign -> "inactive-test".equals(campaign.slug())
                )
        );

        assertFalse(
                campaigns.stream().anyMatch(
                        campaign -> "Private campaign".equals(campaign.name())
                )
        );
    }

    @Test
    void shouldResolveActivePublicCampaign() {
        Campaign campaign = createCampaign(
                "Public campaign",
                "public-access-test",
                CampaignVisibility.PUBLIC,
                true
        );

        Campaign resolvedCampaign = campaignService.requirePublicCampaign(
                "public-access-test"
        );

        assertEquals(campaign.getId(), resolvedCampaign.getId());
    }

    @Test
    void shouldRejectUnavailableCampaigns() {
        createCampaign(
                "Inactive campaign",
                "inactive-access-test",
                CampaignVisibility.PUBLIC,
                false
        );

        assertThrows(
                AccessDeniedException.class,
                () -> campaignService.requirePublicCampaign(
                        "inactive-access-test"
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> campaignService.requirePublicCampaign(
                        "nonexistent-campaign"
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> campaignService.requirePublicCampaign(null)
        );
    }

    private Campaign createCampaign(
            String name,
            String slug,
            CampaignVisibility visibility,
            boolean active
    ) {
        Campaign campaign = new Campaign(
                name,
                slug,
                visibility,
                GenerationMode.PROCEDURAL,
                "terminal"
        );

        if (active) {
            campaign.activate();
        }

        return campaignRepository.save(campaign);
    }
}