-- #1475: a consent for a position runs while it is open and twelve months after it closes. Archiving a position now
-- dates its consents; any given for a position already archived before this release still has no date, which would hold
-- the person for good. Date them from the archive, as the listener would have.
UPDATE app_lm_person_consent c
SET valid_until = pr.archived_at + interval '12 months'
FROM app_lm_project pr
WHERE pr.id = c.project_id
  AND pr.archived_at IS NOT NULL
  AND c.purpose = 'MANDATE'
  AND c.status = 'GIVEN'
  AND c.valid_until IS NULL;
