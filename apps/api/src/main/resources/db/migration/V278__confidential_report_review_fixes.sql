-- Confidential reports (docs/confidential-reports.md): review fixes before the branch reaches main.

-- Unique constraints take main's _uk suffix; GlobalExceptionHandler switches on the report's.
ALTER TABLE app_lm_confidential_report
    RENAME CONSTRAINT app_lm_confidential_report_person_uq TO app_lm_confidential_report_person_uk;
ALTER TABLE app_lm_report_settings
    RENAME CONSTRAINT app_lm_report_settings_workspace_uq TO app_lm_report_settings_workspace_uk;
ALTER TABLE app_lm_report_template_version
    RENAME CONSTRAINT app_lm_report_template_version_no_uq TO app_lm_report_template_version_no_uk;

-- Only a report in a firm's own template pins a template version; the worker branches on the pin.
ALTER TABLE app_lm_confidential_report ADD CONSTRAINT app_lm_confidential_report_template_version_chk
    CHECK (template = 'UPLOADED' OR template_version_id IS NULL);

-- The draft expiry's walk (V191's idiom): a draft in review or failed, unchanged since the cutoff. Wider than its
-- DELETE and UPDATE, never narrower.
CREATE FUNCTION app_lm_workspaces_with_confidential_report_drafts_expired(p_cutoff timestamptz)
    RETURNS SETOF uuid
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
    outside text := current_setting('app.rls_maintenance', true);
BEGIN
    PERFORM set_config('app.rls_maintenance', 'on', true);
    RETURN QUERY
        SELECT DISTINCT r.workspace_id FROM app_lm_confidential_report r
         WHERE r.status IN ('REVIEW', 'FAILED') AND r.draft_changed_at < p_cutoff;
    PERFORM set_config('app.rls_maintenance', coalesce(outside, ''), true);
END
$$;

REVOKE ALL ON FUNCTION app_lm_workspaces_with_confidential_report_drafts_expired(timestamptz) FROM PUBLIC;
