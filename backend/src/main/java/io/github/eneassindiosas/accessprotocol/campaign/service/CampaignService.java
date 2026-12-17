package io.github.eneassindiosas.accessprotocol.campaign.service;

import io.github.eneassindiosas.accessprotocol.campaign.dto.PublicCampaignSummary;
import io.github.eneassindiosas.accessprotocol.campaign.entity.Campaign;
import io.github.eneassindiosas.accessprotocol.campaign.entity.CampaignVisibility;
import io.github.eneassindiosas.accessprotocol.campaign.repository.CampaignRepository;

import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * Provides public campaign discovery and access resolution.
 */
@Service
@Transactional(readOnly = true)
public class CampaignService {

    private static final String CAMPAIGN_UNAVAILABLE =
            "The public campaign is unavailable.";

    private final CampaignRepository campaignRepository;

    public CampaignService(CampaignRepository campaignRepository) {
        this.campaignRepository = campaignRepository;
    }

    public List<PublicCampaignSummary> listPublicCampaigns() {
        return campaignRepository
                .findAllByVisibilityAndActiveTrueOrderByNameAsc(
                        CampaignVisibility.PUBLIC
                )
                .stream()
                .map(this::toPublicSummary)
                .toList();
    }

    /**
     * Resolves an active public campaign for session creation.
     * Private campaigns must be resolved through invitation validation.
     */
    public Campaign requirePublicCampaign(@Nullable String slug) {
        if (slug == null || slug.isBlank() || slug.length() > 80) {
            throw new AccessDeniedException(CAMPAIGN_UNAVAILABLE);
        }

        return campaignRepository
                .findBySlugAndVisibilityAndActiveTrue(
                        slug,
                        CampaignVisibility.PUBLIC
                )
                .orElseThrow(() ->
                        new AccessDeniedException(CAMPAIGN_UNAVAILABLE)
                );
    }

    private PublicCampaignSummary toPublicSummary(Campaign campaign) {
        return new PublicCampaignSummary(
                Objects.requireNonNull(
                        campaign.getSlug(),
                        "Public campaigns must have a slug."
                ),
                campaign.getName(),
                campaign.getThemeKey(),
                campaign.getGenerationMode()
        );
    }
}