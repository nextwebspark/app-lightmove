-- The integration event log (docs/architecture/automation-platforms-plan.md §4.2). Every webhook event is written
-- here whether or not an endpoint hears it, in the same transaction as the change that raised it, and kept 30 days:
-- an automation tool polls GET /api/v1/public/events instead of registering a webhook, and a webhook consumer
-- catches up on what it missed. A row carries the envelope a delivery sends, which names records by id and statuses
-- by key, never a note, a document, a task or a contact. Tenant data under forced row-level security.
CREATE TABLE app_lm_integration_event (
    -- The event's own id: the webhook-id header of every delivery of it.
    id           uuid         PRIMARY KEY,
    workspace_id uuid         NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    event_type   varchar(64)  NOT NULL,
    -- The position it is about: whoever may work that position may read it. No foreign key: the log is written at
    -- the end of the change's transaction, which may be the one removing the position, and a key would refuse it.
    position_id  uuid         NOT NULL,
    occurred_at  timestamptz  NOT NULL,
    payload      jsonb        NOT NULL
);

CREATE INDEX app_lm_integration_event_feed_idx
    ON app_lm_integration_event (workspace_id, occurred_at DESC, id DESC);
CREATE INDEX app_lm_integration_event_position_idx ON app_lm_integration_event (position_id);

COMMENT ON TABLE app_lm_integration_event IS
    'Every webhook event of a workspace, as its delivery envelope, kept 30 days for the public event feed. '
    'Tenant data: forced RLS.';

ALTER TABLE app_lm_integration_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_integration_event FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_integration_event
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));

-- The hourly sweep beside the deliveries': events older than 30 days, across every workspace, and nothing else.
CREATE FUNCTION app_lm_purge_old_integration_events(p_before timestamptz)
    RETURNS integer
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
    outside text := current_setting('app.rls_maintenance', true);
    purged integer;
BEGIN
    PERFORM set_config('app.rls_maintenance', 'on', true);
    DELETE FROM app_lm_integration_event WHERE occurred_at < p_before;
    GET DIAGNOSTICS purged = ROW_COUNT;
    PERFORM set_config('app.rls_maintenance', coalesce(outside, ''), true);
    RETURN purged;
END
$$;

REVOKE ALL ON FUNCTION app_lm_purge_old_integration_events(timestamptz) FROM PUBLIC;
