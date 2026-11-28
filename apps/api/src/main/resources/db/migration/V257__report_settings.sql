-- Confidential reports (docs/confidential-reports.md): how a workspace brands the built-in Standard template. The
-- accent colour of its headings, rules and rating bars; whether its last page says "Prepared with Uncava"; and a logo
-- uploaded for reports alone, at print resolution, whose bytes live in the documents bucket under
-- ws/{workspace}/report-settings/ (a workspace purge's prefix). One row per workspace, written on the first save; no row
-- reads as the defaults. Who changed it is the audit trail's (REPORT_BRANDING_UPDATED), not a column here.
CREATE TABLE app_lm_report_settings (
    id                      uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id            uuid         NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    accent_colour           varchar(7)   NOT NULL DEFAULT '#1F2A37'
        CONSTRAINT app_lm_report_settings_accent_chk CHECK (accent_colour ~ '^#[0-9A-F]{6}$'),
    show_credit_line        boolean      NOT NULL DEFAULT true,
    print_logo_storage_key  text,
    print_logo_content_type varchar(16)
        CONSTRAINT app_lm_report_settings_logo_type_chk CHECK (print_logo_content_type IN ('image/png', 'image/jpeg')),
    print_logo_file_name    varchar(255),
    print_logo_width_px     integer,
    print_logo_height_px    integer,
    created_at              timestamptz  NOT NULL DEFAULT now(),
    updated_at              timestamptz  NOT NULL DEFAULT now(),
    version                 bigint       NOT NULL DEFAULT 0,
    CONSTRAINT app_lm_report_settings_workspace_uq UNIQUE (workspace_id),
    CONSTRAINT app_lm_report_settings_logo_chk CHECK (
        (print_logo_storage_key IS NULL AND print_logo_content_type IS NULL AND print_logo_file_name IS NULL
            AND print_logo_width_px IS NULL AND print_logo_height_px IS NULL)
        OR (print_logo_storage_key IS NOT NULL AND print_logo_content_type IS NOT NULL
            AND print_logo_file_name IS NOT NULL AND print_logo_width_px > 0 AND print_logo_height_px > 0))
);

COMMENT ON TABLE app_lm_report_settings IS
    'A workspace''s branding of the Standard confidential report template: accent colour, credit line and print logo. '
    'Tenant data: every read filters by workspace_id.';

CREATE TRIGGER app_lm_report_settings_touch BEFORE UPDATE ON app_lm_report_settings
    FOR EACH ROW EXECUTE FUNCTION app_lm_touch_updated_at();

ALTER TABLE app_lm_report_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_report_settings FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_report_settings
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));

-- Managing the templates a report is written in, Standard's branding first: an admin's, as the rest of Settings is.
INSERT INTO app_lm_action (scope, name, description)
VALUES ('WORKSPACE', 'REPORT_TEMPLATE_MANAGE', 'Manage the confidential report templates and their branding')
ON CONFLICT (scope, name) DO NOTHING;

INSERT INTO app_lm_role_action (role_id, action_id)
SELECT r.id, a.id
FROM app_lm_role r
JOIN app_lm_action a ON a.scope = 'WORKSPACE' AND a.name = 'REPORT_TEMPLATE_MANAGE'
WHERE r.scope = 'WORKSPACE' AND r.name = 'ADMIN'
ON CONFLICT (role_id, action_id) DO NOTHING;
