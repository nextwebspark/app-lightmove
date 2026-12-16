-- Idempotency-Key for the public API's creates (docs/architecture/api-mcp-write-access-plan.md §5.8), and the MCP
-- create tools' idempotency_key: one row per (credential, key), holding a fingerprint of what was asked and, once it
-- ran, the answer, so a retry is answered with that answer rather than a second create. A row lives 24 hours. Tenant
-- data under forced row-level security: what was created leaves only to the workspace that created it.
CREATE TABLE app_lm_idempotency_record (
    workspace_id    uuid         NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    -- The API key, or the OAuth grant behind an MCP token: one caller's keys never meet another's.
    credential_id   uuid         NOT NULL,
    idempotency_key varchar(255) NOT NULL,
    -- SHA-256 of the method, the route and the body: the same key with a different request is refused, never replayed.
    fingerprint     varchar(64)  NOT NULL,
    status          varchar(16)  NOT NULL
        CONSTRAINT app_lm_idempotency_record_status_chk CHECK (status IN ('IN_PROGRESS', 'DONE')),
    response_status int,
    response_body   jsonb,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    expires_at      timestamptz  NOT NULL,
    PRIMARY KEY (credential_id, idempotency_key),
    CONSTRAINT app_lm_idempotency_record_done_chk
        CHECK ((status = 'DONE') = (response_status IS NOT NULL))
);

CREATE INDEX app_lm_idempotency_record_expires_idx ON app_lm_idempotency_record (expires_at);

COMMENT ON TABLE app_lm_idempotency_record IS
    'A public create''s Idempotency-Key and its answer, for 24 hours. Tenant data: forced row-level security.';

ALTER TABLE app_lm_idempotency_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_idempotency_record FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_idempotency_record
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));

-- The hourly sweep's one statement across every workspace: rows past their 24 hours, and nothing else.
CREATE FUNCTION app_lm_purge_expired_idempotency_records(p_at timestamptz)
    RETURNS integer
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
    outside text := current_setting('app.rls_maintenance', true);
    purged integer;
BEGIN
    PERFORM set_config('app.rls_maintenance', 'on', true);
    DELETE FROM app_lm_idempotency_record WHERE expires_at <= p_at;
    GET DIAGNOSTICS purged = ROW_COUNT;
    PERFORM set_config('app.rls_maintenance', coalesce(outside, ''), true);
    RETURN purged;
END
$$;
