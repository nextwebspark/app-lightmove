-- Phase 1 of docs/data-migration.md: what a migration from another platform needs before it writes anything.

-- F3: a colleague who wrote a migrated note, task or file but never joined. app_lm_user is a global identity, so the
-- placeholder never holds the colleague's real address: an address under .invalid (RFC 6761) receives no mail, blocks
-- nobody's later invitation and binds no sign-in to another firm's history. No password, no identity, no membership.
ALTER TABLE app_lm_user DROP CONSTRAINT app_lm_user_kind_chk;
ALTER TABLE app_lm_user ADD CONSTRAINT app_lm_user_kind_chk
    CHECK (kind IN ('PERSON', 'SERVICE', 'FORMER_COLLEAGUE'));

ALTER TABLE app_lm_user DROP CONSTRAINT app_lm_user_service_chk;
ALTER TABLE app_lm_user ADD CONSTRAINT app_lm_user_service_chk CHECK (
    kind = 'PERSON'
    OR (kind = 'SERVICE' AND password_hash IS NULL AND email LIKE '%@service.uncava.invalid')
    OR (kind = 'FORMER_COLLEAGUE' AND password_hash IS NULL AND email LIKE '%@former.uncava.invalid'));

COMMENT ON COLUMN app_lm_user.kind IS
    'PERSON; SERVICE, a workspace key''s or a migration''s own account; or FORMER_COLLEAGUE, the author of migrated '
    'records who never joined. Neither of the last two signs in or holds a membership.';

-- Which workspace a placeholder belongs to, and which source user it stands for, so a re-run finds the same one.
CREATE TABLE app_lm_former_colleague (
    id             uuid         PRIMARY KEY,
    workspace_id   uuid         NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    user_id        uuid         NOT NULL UNIQUE REFERENCES app_lm_user (id),
    source_system  varchar(32)  NOT NULL CONSTRAINT app_lm_former_colleague_source_chk
        CHECK (source_system IN ('INVENIAS', 'BULLHORN', 'CLOCKWORK', 'EZEKIA', 'THRIVE', 'SPREADSHEET',
                                 'LINKEDIN_RECRUITER')),
    source_user_id varchar(200) NOT NULL,
    created_at     timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT app_lm_former_colleague_source_uk UNIQUE (workspace_id, source_system, source_user_id)
);

COMMENT ON TABLE app_lm_former_colleague IS
    'A migrated record''s author who never joined: the workspace and source user behind a FORMER_COLLEAGUE user row. '
    'Tenant data: forced RLS.';

ALTER TABLE app_lm_former_colleague ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_former_colleague FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_former_colleague
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));

-- F1: every migrated record's source id and the row it became, so a re-run or a delta finds it again instead of
-- writing it twice. person_id names the person a row belongs to, so erasing them takes their source ids too; a person's
-- own record names them, which the retention guards rely on. imported_at is the first load and never moves, since a
-- migrated person's retention period runs from it and loading a record again is no contact; last_loaded_at moves.
CREATE TABLE app_lm_migration_record (
    id                  bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workspace_id        uuid         NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    source_system       varchar(32)  NOT NULL CONSTRAINT app_lm_migration_record_source_chk
        CHECK (source_system IN ('INVENIAS', 'BULLHORN', 'CLOCKWORK', 'EZEKIA', 'THRIVE', 'SPREADSHEET',
                                 'LINKEDIN_RECRUITER')),
    source_entity       varchar(32)  NOT NULL,
    source_id           varchar(200) NOT NULL,
    target_entity       varchar(32)  NOT NULL CONSTRAINT app_lm_migration_record_target_chk
        CHECK (target_entity IN ('PERSON', 'CANDIDATE', 'PERSON_NOTE', 'PERSON_DOCUMENT', 'PERSON_CONTACT',
                                 'TASK', 'CANDIDATE_TAG', 'SCORECARD', 'PROJECT', 'TRIAGE_COMPANY', 'USER')),
    target_id           uuid         NOT NULL,
    person_id           uuid         REFERENCES app_lm_person (id) ON DELETE CASCADE,
    original_created_at timestamptz,
    original_updated_at timestamptz,
    imported_at         timestamptz  NOT NULL DEFAULT now(),
    last_loaded_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT app_lm_migration_record_source_uk UNIQUE (workspace_id, source_system, source_entity, source_id),
    CONSTRAINT app_lm_migration_record_person_chk
        CHECK (target_entity <> 'PERSON' OR (person_id IS NOT NULL AND person_id = target_id))
);

CREATE INDEX app_lm_migration_record_target_idx ON app_lm_migration_record (workspace_id, target_entity, target_id);
CREATE INDEX app_lm_migration_record_person_idx ON app_lm_migration_record (person_id) WHERE person_id IS NOT NULL;

COMMENT ON TABLE app_lm_migration_record IS
    'A migrated record''s source system and id, and the Uncava row it became. Ids and dates only. Tenant data: forced RLS.';

ALTER TABLE app_lm_migration_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_migration_record FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_migration_record
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));
