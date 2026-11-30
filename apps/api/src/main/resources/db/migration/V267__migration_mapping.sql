-- Phase 2, part 2a of docs/data-migration.md (M4): how each source status, user, tag and leftover field of a migration
-- comes into the firm's workspace. Console data, as app_lm_migration is: source keys and Uncava keys, never a value
-- of a record and never a source user's address, which is read from staging to match and not kept.
CREATE TABLE app_lm_migration_mapping (
    migration_id       uuid         NOT NULL REFERENCES app_lm_migration (id) ON DELETE CASCADE,
    kind               varchar(16)  NOT NULL CONSTRAINT app_lm_migration_mapping_kind_chk
        CHECK (kind IN ('STAGE', 'USER', 'TAG', 'FIELD')),
    source_key         varchar(300) NOT NULL,
    target             varchar(64),
    target_detail      varchar(200),
    decided_by_user_id uuid         REFERENCES app_lm_user (id) ON DELETE SET NULL,
    decided_at         timestamptz,
    PRIMARY KEY (migration_id, kind, source_key)
);

COMMENT ON TABLE app_lm_migration_mapping IS
    'A migration''s answer for each source status, user, tag and extra field: proposed (decided_by null) or chosen '
    'by an operator. Platform data: keys only.';
