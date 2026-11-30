-- #1477 (epic #1467 phase 4): a firm's own words for an email Uncava sends in its name. One row per workspace and kind;
-- no row is Uncava's default wording. The frame around the words (the firm named as controller, the answer button, the
-- rights line, the footer) is never stored here, so no edit can remove it.
CREATE TABLE app_lm_workspace_privacy_email_template (
    id            uuid          PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id  uuid          NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    kind          varchar(24)   NOT NULL
        CONSTRAINT app_lm_workspace_privacy_email_template_kind_chk CHECK (kind IN ('CONSENT_RENEWAL')),
    subject       varchar(200)  NOT NULL,
    body          varchar(4000) NOT NULL,
    updated_by    uuid          REFERENCES app_lm_user (id) ON DELETE SET NULL,
    created_at    timestamptz   NOT NULL DEFAULT now(),
    updated_at    timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT app_lm_workspace_privacy_email_template_uk UNIQUE (workspace_id, kind)
);

COMMENT ON TABLE app_lm_workspace_privacy_email_template IS
    'A firm''s own wording for a privacy email sent in its name (#1477); no row is the default wording.';

CREATE TRIGGER app_lm_workspace_privacy_email_template_touch BEFORE UPDATE ON app_lm_workspace_privacy_email_template
    FOR EACH ROW EXECUTE FUNCTION app_lm_touch_updated_at();

ALTER TABLE app_lm_workspace_privacy_email_template ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_workspace_privacy_email_template FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_workspace_privacy_email_template
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));
