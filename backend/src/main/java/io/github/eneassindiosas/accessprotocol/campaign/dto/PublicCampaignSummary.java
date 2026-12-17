package io.github.eneassindiosas.accessprotocol.campaign.dto;

import io.github.eneassindiosas.accessprotocol.campaign.entity.GenerationMode;

/**
 * Publicly discoverable campaign metadata.
 */
public record PublicCampaignSummary(
        String slug,
        String name,
        String themeKey,
        GenerationMode generationMode
) {
}