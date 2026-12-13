-- Candidate privacy keeps four things: the firm's name, its privacy contact, its notice and one consent switch.
-- The jurisdiction (V267) no longer decides anything: a firm the deployment held in consent mode keeps tracking consent,
-- now as its own switch, which it may turn off. The default basis is legitimate interests for every firm, as the card
-- no longer offers another. The jurisdiction column and the firms' own renewal wording (V270's templates) are no longer
-- read; both are dropped in a later release, once no running revision reads them.

UPDATE app_lm_workspace_candidate_privacy
SET track_consent = true, privacy_mode = 'CONSENT'
WHERE jurisdiction IN ('UAE', 'UAE_DIFC', 'UAE_ADGM') AND NOT track_consent;

-- A person with no basis of their own was told the firm's default; they keep it as their own before the default moves.
UPDATE app_lm_person p
SET lawful_basis = s.default_lawful_basis, lawful_basis_set_by = s.updated_by, lawful_basis_set_at = now()
FROM app_lm_workspace_candidate_privacy s
WHERE p.workspace_id = s.workspace_id AND p.lawful_basis IS NULL
  AND s.default_lawful_basis <> 'LEGITIMATE_INTEREST';

UPDATE app_lm_workspace_candidate_privacy
SET default_lawful_basis = 'LEGITIMATE_INTEREST'
WHERE default_lawful_basis <> 'LEGITIMATE_INTEREST';

-- A firm's own link that no version names gets one, as a save now records for every new link.
INSERT INTO app_lm_workspace_privacy_notice_version (workspace_id, version, notice_url, published_by)
SELECT s.workspace_id, to_char(now() AT TIME ZONE 'UTC', 'YYYY-MM-DD'), s.notice_url, s.updated_by
FROM app_lm_workspace_candidate_privacy s
WHERE s.notice_url IS NOT NULL
  AND s.notice_url IS DISTINCT FROM (
      SELECT v.notice_url FROM app_lm_workspace_privacy_notice_version v
      WHERE v.workspace_id = s.workspace_id ORDER BY v.published_at DESC, v.id DESC LIMIT 1)
ON CONFLICT (workspace_id, version) DO NOTHING;

COMMENT ON COLUMN app_lm_workspace_candidate_privacy.jurisdiction IS 'Unread since V286; to be dropped.';
COMMENT ON TABLE app_lm_workspace_privacy_email_template IS 'Unread since V286, which sends Uncava''s wording only; to be dropped.';
