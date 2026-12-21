-- Preserve existing campaigns and sessions while removing fixed generation.
UPDATE campaigns
SET generation_mode = 'PROCEDURAL'
WHERE generation_mode = 'FIXED';

ALTER TABLE campaigns
    DROP CONSTRAINT chk_campaign_generation_mode;

ALTER TABLE campaigns
    ADD CONSTRAINT chk_campaign_generation_mode
        CHECK (generation_mode = 'PROCEDURAL');
