-- #1479 (epic #1467, decision B13): where the firm is regulated. A UAE workspace runs in consent mode until counsel
-- answers whether a LinkedIn profile is data the person made public. Which jurisdictions require consent mode is a
-- deployment setting (lightmove.data-protection.consent-mode-jurisdictions), never this column.
ALTER TABLE app_lm_workspace_candidate_privacy
    ADD COLUMN jurisdiction varchar(16)
        CONSTRAINT app_lm_workspace_candidate_privacy_jurisdiction_chk
            CHECK (jurisdiction IN ('UAE', 'UAE_DIFC', 'UAE_ADGM', 'EU', 'UK', 'KSA', 'QATAR', 'OTHER'));

COMMENT ON COLUMN app_lm_workspace_candidate_privacy.jurisdiction IS
    'Where the firm is regulated (#1479); null until chosen. Seeded UAE from the firm''s company country.';

-- Firms already in the UAE start there. Only the jurisdiction is set: whether it holds consent mode is the deployment's
-- list, applied when the settings are read, and the firm's own basis and choices stay as they are.
INSERT INTO app_lm_workspace_candidate_privacy (workspace_id, jurisdiction)
SELECT id, 'UAE'
FROM app_lm_workspace
WHERE lower(company_country) = 'united arab emirates'
ON CONFLICT (workspace_id) DO UPDATE SET jurisdiction = 'UAE'
WHERE app_lm_workspace_candidate_privacy.jurisdiction IS NULL;
