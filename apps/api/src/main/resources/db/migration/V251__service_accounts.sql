-- A workspace key acts as a service account of its own (docs/architecture/api-mcp-write-access-plan.md §5.6), so a
-- change it makes is attributed to something every created_by, activity line and audit event can name: a user row of
-- kind SERVICE, named after the key. It has no password, no identity, no session, an address that can receive no mail
-- (.invalid, RFC 6761) and no membership, so it is in no roster, seat count, picker or digest, and nothing signs in as it.
ALTER TABLE app_lm_user
    ADD COLUMN kind varchar(16) NOT NULL DEFAULT 'PERSON'
        CONSTRAINT app_lm_user_kind_chk CHECK (kind IN ('PERSON', 'SERVICE'));

ALTER TABLE app_lm_user
    ADD CONSTRAINT app_lm_user_service_chk CHECK (
        kind = 'PERSON' OR (password_hash IS NULL AND email LIKE '%@service.uncava.invalid'));

COMMENT ON COLUMN app_lm_user.kind IS
    'PERSON, or SERVICE: a workspace key''s own account, never signed in, holding no membership.';

ALTER TABLE app_lm_api_key ADD COLUMN service_user_id uuid REFERENCES app_lm_user (id);

-- Every workspace key made before this migration gets its account. Flyway's session reads every workspace.
INSERT INTO app_lm_user (email, full_name, status, email_verified_at, kind)
SELECT 'key-' || k.id || '@service.uncava.invalid', left(k.name, 80) || ' (workspace key)', 'ACTIVE', now(), 'SERVICE'
FROM app_lm_api_key k
WHERE k.kind = 'SERVICE';

UPDATE app_lm_api_key k
SET service_user_id = u.id
FROM app_lm_user u
WHERE k.kind = 'SERVICE' AND u.email = 'key-' || k.id || '@service.uncava.invalid';

ALTER TABLE app_lm_api_key ADD CONSTRAINT app_lm_api_key_service_user_chk
    CHECK ((kind = 'SERVICE') = (service_user_id IS NOT NULL));

CREATE UNIQUE INDEX app_lm_api_key_service_user_uk ON app_lm_api_key (service_user_id)
    WHERE service_user_id IS NOT NULL;

-- A workspace key may now hold V250's write scopes.
ALTER TABLE app_lm_api_key DROP CONSTRAINT app_lm_api_key_scopes_chk;
ALTER TABLE app_lm_api_key ADD CONSTRAINT app_lm_api_key_scopes_chk CHECK (
    jsonb_typeof(scopes) = 'array'
    AND jsonb_array_length(scopes) > 0
    AND scopes <@ '["projects:read", "companies:read", "candidates:read", "candidates.contacts:read",
                     "candidates.compensation:read", "candidates.demographics:read", "candidates:write",
                     "companies:write", "mcp:use"]'::jsonb);
