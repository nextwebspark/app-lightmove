-- Confidential reports (docs/confidential-reports.md, "Uploaded templates"): a firm's own Word templates. An upload is
-- checked and cleaned, read once (its layout, then each part matched to what Uncava fills) and tagged; the admin then
-- confirms what the reading was unsure of and publishes it. Replacing the file is a new version, read again. The
-- original (cleaned) and tagged files live in the documents bucket under ws/{workspace}/report-templates/ (a workspace
-- purge's prefix). No person's data: what a template shows of an earlier candidate is cleaned out of its properties,
-- and its text goes to the model with contacts taken out.
CREATE TABLE app_lm_report_template (
    id                  uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id        uuid         NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    name                varchar(120) NOT NULL,
    status              varchar(16)  NOT NULL DEFAULT 'DRAFT'
        CONSTRAINT app_lm_report_template_status_chk CHECK (status IN ('DRAFT', 'READY')),
    language            varchar(8)   NOT NULL DEFAULT 'en',
    default_attachments jsonb        NOT NULL DEFAULT '["CV"]'::jsonb
        CONSTRAINT app_lm_report_template_attachments_chk CHECK (
            jsonb_typeof(default_attachments) = 'array'
            AND default_attachments
                <@ '["CV", "COVER_LETTER", "REFERENCE", "CERTIFICATE", "ASSESSMENT", "OTHER"]'::jsonb),
    current_version_id  uuid,
    created_by          uuid         REFERENCES app_lm_user (id) ON DELETE SET NULL,
    created_at          timestamptz  NOT NULL DEFAULT now(),
    updated_at          timestamptz  NOT NULL DEFAULT now(),
    version             bigint       NOT NULL DEFAULT 0
);

COMMENT ON TABLE app_lm_report_template IS
    'A workspace''s own confidential report template: its name, whether it is published, its language and the '
    'documents a report in it attaches by default. Tenant data: every read filters by workspace_id.';

CREATE INDEX app_lm_report_template_workspace_idx ON app_lm_report_template (workspace_id, created_at);
CREATE INDEX app_lm_report_template_created_by_idx ON app_lm_report_template (created_by) WHERE created_by IS NOT NULL;

CREATE TRIGGER app_lm_report_template_touch BEFORE UPDATE ON app_lm_report_template
    FOR EACH ROW EXECUTE FUNCTION app_lm_touch_updated_at();

ALTER TABLE app_lm_report_template ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_report_template FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_report_template
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));

-- One file of a template: as uploaded (cleaned), what reading it found, and the tagged copy reports are made from.
CREATE TABLE app_lm_report_template_version (
    id                   uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id         uuid         NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    template_id          uuid         NOT NULL REFERENCES app_lm_report_template (id) ON DELETE CASCADE,
    version_no           integer      NOT NULL,
    file_name            varchar(255) NOT NULL,
    size_bytes           bigint       NOT NULL,
    sha256               varchar(64)  NOT NULL,
    original_storage_key text         NOT NULL,
    tagged_storage_key   text,
    tagged_by_hand       boolean      NOT NULL DEFAULT false,
    read_status          varchar(16)  NOT NULL DEFAULT 'QUEUED'
        CONSTRAINT app_lm_report_template_version_read_chk
            CHECK (read_status IN ('QUEUED', 'READING', 'READ', 'FAILED')),
    read_failure         varchar(32)
        CONSTRAINT app_lm_report_template_version_failure_chk
            CHECK (read_failure IN ('UNREADABLE', 'TOO_LARGE', 'AI_UNAVAILABLE', 'NOTHING_FOUND',
                                    'STOPPED_UNEXPECTEDLY')),
    hint                 varchar(500),
    outline              jsonb,
    mapping              jsonb,
    font_warnings        jsonb        NOT NULL DEFAULT '[]'::jsonb,
    requested_by         uuid         REFERENCES app_lm_user (id) ON DELETE SET NULL,
    claim_token          uuid,
    claims               integer      NOT NULL DEFAULT 0,
    heartbeat_at         timestamptz,
    created_at           timestamptz  NOT NULL DEFAULT now(),
    updated_at           timestamptz  NOT NULL DEFAULT now(),
    version              bigint       NOT NULL DEFAULT 0,
    CONSTRAINT app_lm_report_template_version_no_uq UNIQUE (template_id, version_no),
    CONSTRAINT app_lm_report_template_version_failure_status_chk
        CHECK (read_failure IS NULL OR read_status = 'FAILED'),
    CONSTRAINT app_lm_report_template_version_read_complete_chk
        CHECK (read_status <> 'READ' OR (tagged_storage_key IS NOT NULL AND mapping IS NOT NULL))
);

COMMENT ON TABLE app_lm_report_template_version IS
    'One file of a confidential report template, as uploaded and as read and tagged. Tenant data: every read filters by '
    'workspace_id.';

CREATE INDEX app_lm_report_template_version_template_idx ON app_lm_report_template_version (template_id);
CREATE INDEX app_lm_report_template_version_due_idx ON app_lm_report_template_version (workspace_id, created_at)
    WHERE read_status IN ('QUEUED', 'READING');
CREATE INDEX app_lm_report_template_version_requested_by_idx ON app_lm_report_template_version (requested_by)
    WHERE requested_by IS NOT NULL;

CREATE TRIGGER app_lm_report_template_version_touch BEFORE UPDATE ON app_lm_report_template_version
    FOR EACH ROW EXECUTE FUNCTION app_lm_touch_updated_at();

ALTER TABLE app_lm_report_template_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_report_template_version FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_report_template_version
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));

ALTER TABLE app_lm_report_template
    ADD CONSTRAINT app_lm_report_template_current_version_fk
        FOREIGN KEY (current_version_id) REFERENCES app_lm_report_template_version (id) ON DELETE SET NULL;
CREATE INDEX app_lm_report_template_current_version_idx ON app_lm_report_template (current_version_id)
    WHERE current_version_id IS NOT NULL;

-- The template a new report starts in; none is Standard.
ALTER TABLE app_lm_report_settings
    ADD COLUMN default_template_id uuid REFERENCES app_lm_report_template (id) ON DELETE SET NULL;
CREATE INDEX app_lm_report_settings_default_template_idx ON app_lm_report_settings (default_template_id)
    WHERE default_template_id IS NOT NULL;

-- The reading worker's walk (V191's idiom): a version waiting its turn, or one claimed by an instance that stopped
-- beating. Wider than the claim, never narrower.
CREATE FUNCTION app_lm_workspaces_with_report_templates_due(p_stale_before timestamptz)
    RETURNS SETOF uuid
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
    outside text := current_setting('app.rls_maintenance', true);
BEGIN
    PERFORM set_config('app.rls_maintenance', 'on', true);
    RETURN QUERY
        SELECT DISTINCT v.workspace_id FROM app_lm_report_template_version v
         WHERE v.read_status = 'QUEUED' OR (v.read_status = 'READING' AND v.heartbeat_at < p_stale_before);
    PERFORM set_config('app.rls_maintenance', coalesce(outside, ''), true);
END
$$;

REVOKE ALL ON FUNCTION app_lm_workspaces_with_report_templates_due(timestamptz) FROM PUBLIC;
