-- Webhooks out (docs/webhooks.md; docs/architecture/api-mcp-write-access-plan.md, Phase 5): an admin registers an
-- HTTPS address and the events it hears about; each event is written as a delivery in the same transaction as the
-- change that raised it, then sent, signed with the endpoint's secret, and retried with backoff. Tenant data under
-- forced row-level security; the dispatcher finds the workspaces with deliveries due through a SECURITY DEFINER
-- resolver and works each one inside its own scope.
CREATE TABLE app_lm_webhook_endpoint (
    id                   uuid          PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id         uuid          NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    url                  varchar(2000) NOT NULL
        CONSTRAINT app_lm_webhook_endpoint_https_chk CHECK (url LIKE 'https://%'),
    -- The event types it hears about, as their tokens (candidate.status_changed, ...).
    events               jsonb         NOT NULL
        CONSTRAINT app_lm_webhook_endpoint_events_chk
            CHECK (jsonb_typeof(events) = 'array' AND jsonb_array_length(events) > 0),
    -- The signing secret, encrypted with lightmove.crypto.keyset under the workspace; never stored or answered raw
    -- after the response that created or rotated it.
    secret_ciphertext    text          NOT NULL,
    status               varchar(16)   NOT NULL DEFAULT 'ACTIVE'
        CONSTRAINT app_lm_webhook_endpoint_status_chk CHECK (status IN ('ACTIVE', 'DISABLED')),
    consecutive_failures integer       NOT NULL DEFAULT 0,
    created_by           uuid          REFERENCES app_lm_user (id) ON DELETE SET NULL,
    created_at           timestamptz   NOT NULL DEFAULT now(),
    updated_at           timestamptz   NOT NULL DEFAULT now(),
    version              bigint        NOT NULL DEFAULT 0
);

CREATE INDEX app_lm_webhook_endpoint_workspace_idx ON app_lm_webhook_endpoint (workspace_id);

CREATE TRIGGER app_lm_webhook_endpoint_touch BEFORE UPDATE ON app_lm_webhook_endpoint
    FOR EACH ROW EXECUTE FUNCTION app_lm_touch_updated_at();

CREATE TABLE app_lm_webhook_delivery (
    id               uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id     uuid         NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    endpoint_id      uuid         NOT NULL REFERENCES app_lm_webhook_endpoint (id) ON DELETE CASCADE,
    -- The event's own id, the webhook-id header: the same on a retry and a redelivery, so a receiver dedupes on it.
    event_id         uuid         NOT NULL,
    event_type       varchar(64)  NOT NULL,
    payload          jsonb        NOT NULL,
    status           varchar(16)  NOT NULL DEFAULT 'PENDING'
        CONSTRAINT app_lm_webhook_delivery_status_chk
            CHECK (status IN ('PENDING', 'SENDING', 'DELIVERED', 'FAILED')),
    attempts         integer      NOT NULL DEFAULT 0,
    -- When it is due; while SENDING, when the claim lapses, so a send cut short by a restart is tried again.
    next_attempt_at  timestamptz  NOT NULL,
    last_status_code integer,
    last_error       varchar(200),
    created_at       timestamptz  NOT NULL DEFAULT now(),
    delivered_at     timestamptz
);

CREATE INDEX app_lm_webhook_delivery_due_idx ON app_lm_webhook_delivery (next_attempt_at)
    WHERE status IN ('PENDING', 'SENDING');
CREATE INDEX app_lm_webhook_delivery_endpoint_idx ON app_lm_webhook_delivery (endpoint_id, created_at DESC);

COMMENT ON TABLE app_lm_webhook_endpoint IS
    'An admin''s HTTPS address for webhook events, with its encrypted signing secret. Tenant data: forced RLS.';
COMMENT ON TABLE app_lm_webhook_delivery IS
    'One event for one endpoint: its signed payload, attempts and outcome, kept 30 days. Tenant data: forced RLS.';

ALTER TABLE app_lm_webhook_endpoint ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_webhook_endpoint FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_webhook_endpoint
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));

ALTER TABLE app_lm_webhook_delivery ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_webhook_delivery FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_webhook_delivery
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));

-- The dispatcher's one look across every workspace: which have a delivery due.
CREATE FUNCTION app_lm_workspaces_with_webhook_deliveries_due(p_at timestamptz)
    RETURNS SETOF uuid
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
    outside text := current_setting('app.rls_maintenance', true);
BEGIN
    PERFORM set_config('app.rls_maintenance', 'on', true);
    RETURN QUERY
        SELECT DISTINCT d.workspace_id FROM app_lm_webhook_delivery d
         WHERE d.status IN ('PENDING', 'SENDING') AND d.next_attempt_at <= p_at;
    PERFORM set_config('app.rls_maintenance', coalesce(outside, ''), true);
END
$$;

-- The hourly sweep: deliveries older than 30 days, across every workspace, and nothing else.
CREATE FUNCTION app_lm_purge_old_webhook_deliveries(p_before timestamptz)
    RETURNS integer
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
    outside text := current_setting('app.rls_maintenance', true);
    purged integer;
BEGIN
    PERFORM set_config('app.rls_maintenance', 'on', true);
    DELETE FROM app_lm_webhook_delivery WHERE created_at < p_before;
    GET DIAGNOSTICS purged = ROW_COUNT;
    PERFORM set_config('app.rls_maintenance', coalesce(outside, ''), true);
    RETURN purged;
END
$$;

REVOKE ALL ON FUNCTION app_lm_workspaces_with_webhook_deliveries_due(timestamptz) FROM PUBLIC;
REVOKE ALL ON FUNCTION app_lm_purge_old_webhook_deliveries(timestamptz) FROM PUBLIC;
