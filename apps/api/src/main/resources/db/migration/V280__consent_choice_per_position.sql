-- Consent as four answers a colleague records (all roles, this role, declined, none), proved by a note. A cleared answer
-- was recorded by mistake; a consent for a position now also covers showing them to that position's client, and an
-- objection hides them from every client.

ALTER TABLE app_lm_person_consent DROP CONSTRAINT app_lm_person_consent_status_chk;
ALTER TABLE app_lm_person_consent
    ADD CONSTRAINT app_lm_person_consent_status_chk
        CHECK (status IN ('REQUESTED', 'GIVEN', 'DECLINED', 'WITHDRAWN', 'EXPIRED', 'CLEARED'));
ALTER TABLE app_lm_person_consent_event DROP CONSTRAINT app_lm_person_consent_event_status_chk;
ALTER TABLE app_lm_person_consent_event
    ADD CONSTRAINT app_lm_person_consent_event_status_chk
        CHECK (status IN ('REQUESTED', 'GIVEN', 'DECLINED', 'WITHDRAWN', 'EXPIRED', 'CLEARED'));

-- The proof of the last answer: the person's note written with it, and the consent evidence files beside it.
ALTER TABLE app_lm_person_consent
    ADD COLUMN evidence_note_id uuid REFERENCES app_lm_person_note (id) ON DELETE SET NULL,
    ADD COLUMN evidence_document_ids uuid[] NOT NULL DEFAULT '{}'
        CONSTRAINT app_lm_person_consent_evidence_documents_chk CHECK (cardinality(evidence_document_ids) <= 10);
CREATE INDEX app_lm_person_consent_evidence_note_idx ON app_lm_person_consent (evidence_note_id)
    WHERE evidence_note_id IS NOT NULL;

-- The event keeps the same as the proof, with no foreign key: V223's trigger forbids the update a SET NULL would be.
ALTER TABLE app_lm_person_consent_event
    ADD COLUMN evidence_note_id uuid,
    ADD COLUMN evidence_document_ids uuid[] NOT NULL DEFAULT '{}'
        CONSTRAINT app_lm_person_consent_event_evidence_documents_chk CHECK (cardinality(evidence_document_ids) <= 10);
CREATE INDEX app_lm_person_consent_event_evidence_note_idx ON app_lm_person_consent_event (evidence_note_id)
    WHERE evidence_note_id IS NOT NULL;
CREATE INDEX app_lm_person_consent_event_evidence_documents_idx ON app_lm_person_consent_event
    USING gin (evidence_document_ids) WHERE cardinality(evidence_document_ids) > 0;

-- One switch replaces the mode; privacy_mode is still written beside it until the next release drops it. Renewal is
-- asked a fixed 30 days before a consent ends.
ALTER TABLE app_lm_workspace_candidate_privacy ADD COLUMN track_consent boolean NOT NULL DEFAULT false;
UPDATE app_lm_workspace_candidate_privacy
SET track_consent = (privacy_mode = 'CONSENT'), consent_renewal_days = 30;

ALTER TABLE app_lm_project_candidate DROP CONSTRAINT app_lm_project_candidate_client_hidden_chk;
ALTER TABLE app_lm_project_candidate
    ADD CONSTRAINT app_lm_project_candidate_client_hidden_chk
        CHECK (client_hidden_reason IN ('PROCESSING_RESTRICTED', 'OBJECTED', 'SHARE_DECLINED', 'SHARE_WITHDRAWN'));

-- V246's rule, widened: an objection hides them from every client, and the last answer on the position's share or
-- consent for it decides there. A re-asked or lapsed request after a no still keeps the no until a yes; a cleared
-- answer was never given, so it hides nobody.
CREATE OR REPLACE FUNCTION app_lm_client_hidden_reason(p_person_id uuid, p_project_id uuid) RETURNS varchar
    LANGUAGE sql STABLE AS $$
    SELECT CASE
        WHEN p.processing_restricted THEN 'PROCESSING_RESTRICTED'
        WHEN p.do_not_contact_source IS NOT NULL THEN 'OBJECTED'
        ELSE (
            SELECT CASE answer.status WHEN 'DECLINED' THEN 'SHARE_DECLINED' WHEN 'WITHDRAWN' THEN 'SHARE_WITHDRAWN' END
            FROM app_lm_person_consent c
            CROSS JOIN LATERAL (
                SELECT c.status, c.answered_at AS answered
                WHERE c.status IN ('GIVEN', 'DECLINED', 'WITHDRAWN', 'CLEARED')
                UNION ALL
                (SELECT e.status, e.occurred_at
                 FROM app_lm_person_consent_event e
                 WHERE c.status NOT IN ('GIVEN', 'DECLINED', 'WITHDRAWN', 'CLEARED')
                   AND e.consent_id = c.id AND e.action IN ('ANSWERED', 'RECORDED')
                   AND e.status IN ('GIVEN', 'DECLINED', 'WITHDRAWN', 'CLEARED')
                 ORDER BY e.occurred_at DESC
                 LIMIT 1)) answer
            WHERE c.person_id = p_person_id AND c.project_id = p_project_id
              AND c.purpose IN ('SHARE_WITH_CLIENT', 'MANDATE')
            ORDER BY answer.answered DESC NULLS LAST
            LIMIT 1)
        END
    FROM app_lm_person p
    WHERE p.id = p_person_id
$$;

-- An objection set or lifted reaches every position, as a restriction does. Hibernate writes every column on any edit
-- of a person, so the WHEN keeps ordinary edits from touching positions.
DROP TRIGGER app_lm_person_refresh_client_hidden ON app_lm_person;
CREATE TRIGGER app_lm_person_refresh_client_hidden
    AFTER UPDATE OF processing_restricted, do_not_contact, do_not_contact_source ON app_lm_person
    FOR EACH ROW WHEN (OLD.processing_restricted IS DISTINCT FROM NEW.processing_restricted
                       OR OLD.do_not_contact IS DISTINCT FROM NEW.do_not_contact
                       OR OLD.do_not_contact_source IS DISTINCT FROM NEW.do_not_contact_source)
    EXECUTE FUNCTION app_lm_person_refresh_client_hidden();

-- A consent for a position now decides beside the share, and the answer's time breaks a tie between the two.
DROP TRIGGER app_lm_person_consent_refresh_client_hidden ON app_lm_person_consent;
CREATE TRIGGER app_lm_person_consent_refresh_client_hidden AFTER INSERT OR UPDATE OF status, answered_at
    ON app_lm_person_consent
    FOR EACH ROW WHEN (NEW.purpose IN ('SHARE_WITH_CLIENT', 'MANDATE'))
    EXECUTE FUNCTION app_lm_person_consent_refresh_client_hidden();

-- Everyone the wider rule can move. Flyway's session reads every workspace (app.rls_maintenance).
UPDATE app_lm_project_candidate pc
SET client_hidden_reason = app_lm_client_hidden_reason(pc.person_id, pc.project_id)
WHERE (pc.person_id IN (SELECT id FROM app_lm_person
                        WHERE processing_restricted OR do_not_contact_source IS NOT NULL)
       OR EXISTS (SELECT 1 FROM app_lm_person_consent c
                  WHERE c.person_id = pc.person_id AND c.project_id = pc.project_id
                    AND c.purpose IN ('SHARE_WITH_CLIENT', 'MANDATE')))
  AND pc.client_hidden_reason IS DISTINCT FROM app_lm_client_hidden_reason(pc.person_id, pc.project_id);
