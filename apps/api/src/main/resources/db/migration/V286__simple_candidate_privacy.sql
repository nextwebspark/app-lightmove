-- Candidate privacy keeps four things: the firm's name, its privacy contact, its notice and one consent switch.
-- The jurisdiction (V267) is gone: a firm the deployment held in consent mode keeps tracking consent, now as its own
-- switch, which it may turn off. The default basis is legitimate interests for every firm, as the card no longer
-- offers another. The firms' own renewal wording (V270's templates) is no longer read and is dropped in a later
-- release, once no running revision reads it.

UPDATE app_lm_workspace_candidate_privacy
SET track_consent = true, privacy_mode = 'CONSENT'
WHERE jurisdiction IN ('UAE', 'UAE_DIFC', 'UAE_ADGM') AND NOT track_consent;

UPDATE app_lm_workspace_candidate_privacy
SET default_lawful_basis = 'LEGITIMATE_INTEREST'
WHERE default_lawful_basis <> 'LEGITIMATE_INTEREST';

ALTER TABLE app_lm_workspace_candidate_privacy DROP COLUMN jurisdiction;

COMMENT ON TABLE app_lm_workspace_privacy_email_template IS 'Unread since V286, which sends Uncava''s wording only; to be dropped.';
