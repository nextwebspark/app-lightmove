-- #1479 (epic #1467, decision B13): where the firm is regulated. A UAE workspace runs in consent mode until counsel
-- answers whether a LinkedIn profile is data the person made public. Which jurisdictions require consent mode is a
-- deployment setting (lightmove.data-protection.consent-mode-jurisdictions), never this column.
ALTER TABLE app_lm_workspace_candidate_privacy
    ADD COLUMN jurisdiction varchar(16)
        CONSTRAINT app_lm_workspace_candidate_privacy_jurisdiction_chk
            CHECK (jurisdiction IN ('UAE', 'UAE_DIFC', 'UAE_ADGM', 'EU', 'UK', 'KSA', 'QATAR', 'OTHER'));

COMMENT ON COLUMN app_lm_workspace_candidate_privacy.jurisdiction IS
    'Where the firm is regulated (#1479); null until chosen. Seeded UAE from the firm''s company country.';

-- Firms already in the UAE start there. Consent becomes the default basis only where the firm had kept the default.
INSERT INTO app_lm_workspace_candidate_privacy (workspace_id, jurisdiction, privacy_mode, default_lawful_basis)
SELECT id, 'UAE', 'CONSENT', 'CONSENT'
FROM app_lm_workspace
WHERE company_country = 'United Arab Emirates'
ON CONFLICT (workspace_id) DO UPDATE SET
    jurisdiction = 'UAE',
    privacy_mode = 'CONSENT',
    default_lawful_basis = CASE WHEN app_lm_workspace_candidate_privacy.default_lawful_basis = 'LEGITIMATE_INTEREST'
                                THEN 'CONSENT' ELSE app_lm_workspace_candidate_privacy.default_lawful_basis END;
