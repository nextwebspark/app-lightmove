-- #1474 (epic #1467 phase 4): every consent says who, how, when, for which position and under which notice version.

-- A consent for one position (MANDATE) is per position, like a share.
ALTER TABLE app_lm_person_consent DROP CONSTRAINT app_lm_person_consent_purpose_chk;
ALTER TABLE app_lm_person_consent
    ADD CONSTRAINT app_lm_person_consent_purpose_chk
        CHECK (purpose IN ('KEEP_ON_FILE', 'MANDATE', 'SHARE_WITH_CLIENT', 'MARKETING'));
ALTER TABLE app_lm_person_consent DROP CONSTRAINT app_lm_person_consent_share_position_chk;
ALTER TABLE app_lm_person_consent
    ADD CONSTRAINT app_lm_person_consent_position_chk
        CHECK ((purpose IN ('SHARE_WITH_CLIENT', 'MANDATE')) = (project_id IS NOT NULL));

-- How the last answer came, what proves it, and the firm's notice version the person had then. The evidence is a file
-- among the person's documents or their own words; either goes with the person on erasure.
ALTER TABLE app_lm_person_consent
    ADD COLUMN answered_channel varchar(16)
        CONSTRAINT app_lm_person_consent_channel_chk
            CHECK (answered_channel IN ('PRIVACY_PAGE', 'EMAIL', 'PHONE', 'MEETING', 'MESSAGE', 'IN_WRITING')),
    ADD COLUMN evidence_document_id uuid REFERENCES app_lm_person_document (id) ON DELETE SET NULL,
    ADD COLUMN evidence_text varchar(4000),
    ADD COLUMN notice_version varchar(32);

-- The event is the proof, so it carries the same; no foreign key, since its rows never change (V223's trigger).
ALTER TABLE app_lm_person_consent_event
    ADD COLUMN channel varchar(16)
        CONSTRAINT app_lm_person_consent_event_channel_chk
            CHECK (channel IN ('PRIVACY_PAGE', 'EMAIL', 'PHONE', 'MEETING', 'MESSAGE', 'IN_WRITING')),
    ADD COLUMN evidence_document_id uuid,
    ADD COLUMN evidence_text varchar(4000),
    ADD COLUMN notice_version varchar(32);

-- Evidence filed as a document of its own kind.
ALTER TABLE app_lm_person_document DROP CONSTRAINT app_lm_person_document_category_chk;
ALTER TABLE app_lm_person_document
    ADD CONSTRAINT app_lm_person_document_category_chk
        CHECK (category IN ('CV', 'COVER_LETTER', 'REFERENCE', 'CERTIFICATE', 'ASSESSMENT', 'CONSENT_EVIDENCE', 'OTHER'));

-- Each version of the firm's own privacy notice an admin published; the latest is current. A version is never reused.
CREATE TABLE app_lm_workspace_privacy_notice_version (
    id            uuid          PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id  uuid          NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    version       varchar(32)   NOT NULL,
    notice_url    varchar(2048) NOT NULL,
    published_at  timestamptz   NOT NULL DEFAULT now(),
    published_by  uuid          REFERENCES app_lm_user (id) ON DELETE SET NULL,
    CONSTRAINT app_lm_workspace_privacy_notice_version_uk UNIQUE (workspace_id, version)
);
CREATE INDEX app_lm_workspace_privacy_notice_version_latest_idx
    ON app_lm_workspace_privacy_notice_version (workspace_id, published_at DESC);

COMMENT ON TABLE app_lm_workspace_privacy_notice_version IS
    'Versions of the firm''s own candidate privacy notice (#1474); a telling and a consent record the one in force.';

ALTER TABLE app_lm_workspace_privacy_notice_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_workspace_privacy_notice_version FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_workspace_privacy_notice_version
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));

-- The version of the firm's notice the person was last told under.
ALTER TABLE app_lm_person ADD COLUMN privacy_notice_version varchar(32);
