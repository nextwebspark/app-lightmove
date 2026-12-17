-- Webhook subscriptions through an API key (docs/architecture/automation-platforms-plan.md §4.1): an automation tool
-- such as n8n, Zapier or Make registers its own address for the events its key reads, and removes it when the
-- workflow is switched off. A subscription is an app_lm_webhook_endpoint of kind KEY, sent, signed and retried as an
-- admin's endpoint is; it belongs to the key that made it and hears nothing once that key is revoked or expires.

ALTER TABLE app_lm_api_key DROP CONSTRAINT app_lm_api_key_scopes_chk;
ALTER TABLE app_lm_api_key ADD CONSTRAINT app_lm_api_key_scopes_chk CHECK (
    jsonb_typeof(scopes) = 'array'
    AND jsonb_array_length(scopes) > 0
    AND scopes <@ '["projects:read", "companies:read", "candidates:read", "candidates.contacts:read",
                     "candidates.compensation:read", "candidates.demographics:read", "projects:write",
                     "candidates:write", "companies:write", "tasks:read", "tasks:write", "documents:read",
                     "documents:write", "notes:read", "notes:write", "people:read", "people:write",
                     "webhooks:subscribe", "mcp:use"]'::jsonb);

ALTER TABLE app_lm_webhook_endpoint
    -- ADMIN: an admin's endpoint from Settings → Webhooks. KEY: a subscription an API key made for itself.
    ADD COLUMN kind       varchar(8) NOT NULL DEFAULT 'ADMIN'
        CONSTRAINT app_lm_webhook_endpoint_kind_chk CHECK (kind IN ('ADMIN', 'KEY')),
    ADD COLUMN api_key_id uuid REFERENCES app_lm_api_key (id) ON DELETE CASCADE,
    -- Only this position's events. No foreign key, as the event log's position_id has none: an event is recorded at
    -- the end of the change's transaction, which may be the one removing the position.
    ADD COLUMN position_id uuid,
    ADD CONSTRAINT app_lm_webhook_endpoint_key_chk CHECK ((kind = 'KEY') = (api_key_id IS NOT NULL)),
    ADD CONSTRAINT app_lm_webhook_endpoint_position_chk CHECK (position_id IS NULL OR kind = 'KEY');

CREATE INDEX app_lm_webhook_endpoint_api_key_idx ON app_lm_webhook_endpoint (api_key_id)
    WHERE api_key_id IS NOT NULL;

COMMENT ON TABLE app_lm_webhook_endpoint IS
    'An HTTPS address for webhook events, an admin''s or an API key''s own subscription, with its encrypted signing '
    'secret. Tenant data: forced RLS.';

-- The hourly sweep beside the deliveries': subscriptions whose key is revoked or expired, across every workspace.
CREATE FUNCTION app_lm_purge_lapsed_webhook_subscriptions(p_at timestamptz)
    RETURNS integer
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
    outside text := current_setting('app.rls_maintenance', true);
    purged integer;
BEGIN
    PERFORM set_config('app.rls_maintenance', 'on', true);
    DELETE FROM app_lm_webhook_endpoint e
     USING app_lm_api_key k
     WHERE e.kind = 'KEY' AND e.api_key_id = k.id AND (k.revoked_at IS NOT NULL OR k.expires_at <= p_at);
    GET DIAGNOSTICS purged = ROW_COUNT;
    PERFORM set_config('app.rls_maintenance', coalesce(outside, ''), true);
    RETURN purged;
END
$$;

REVOKE ALL ON FUNCTION app_lm_purge_lapsed_webhook_subscriptions(timestamptz) FROM PUBLIC;
