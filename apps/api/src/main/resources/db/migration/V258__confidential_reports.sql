-- Confidential reports (docs/confidential-reports.md): the report a researcher creates on one candidate for one position.
-- One row per person per position, holding the latest: a draft a background job fills from the record, the CV, the
-- assessment and the calls (QUEUED → RUNNING → REVIEW), the values the researcher settled, and once created the person
-- document it was filed as (CREATED). Re-creating renders the kept draft again into a new version of that document.
-- The claim columns are the worker's (EvalRunWorker's idiom): a claim token on every write, a heartbeat before each
-- model call, and a stale claim taken again, three times at most. ai_read_cv and ai_wrote_evaluation outlive the draft
-- that set them, so a subject access export still names the model's part in a document a later draft replaced.
CREATE TABLE app_lm_confidential_report (
    id                  uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id        uuid         NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    project_id          uuid         NOT NULL REFERENCES app_lm_project (id) ON DELETE CASCADE,
    person_id           uuid         NOT NULL REFERENCES app_lm_person (id) ON DELETE CASCADE,
    candidate_id        uuid         NOT NULL REFERENCES app_lm_project_candidate (id) ON DELETE CASCADE,
    template            varchar(16)  NOT NULL DEFAULT 'STANDARD'
        CONSTRAINT app_lm_confidential_report_template_chk CHECK (template IN ('STANDARD')),
    cv_version_id       uuid         REFERENCES app_lm_person_document_version (id) ON DELETE SET NULL,
    status              varchar(16)  NOT NULL DEFAULT 'QUEUED'
        CONSTRAINT app_lm_confidential_report_status_chk
            CHECK (status IN ('QUEUED', 'RUNNING', 'REVIEW', 'CREATED', 'FAILED')),
    failure             varchar(32)
        CONSTRAINT app_lm_confidential_report_failure_chk
            CHECK (failure IN ('CV_UNREADABLE', 'AI_UNAVAILABLE', 'PROCESSING_RESTRICTED', 'STOPPED_UNEXPECTEDLY')),
    draft               jsonb,
    person_document_id  uuid         REFERENCES app_lm_person_document (id) ON DELETE SET NULL,
    requested_by        uuid         REFERENCES app_lm_user (id) ON DELETE SET NULL,
    claim_token         uuid,
    claims              integer      NOT NULL DEFAULT 0,
    heartbeat_at        timestamptz,
    ai_read_cv          boolean      NOT NULL DEFAULT false,
    ai_wrote_evaluation boolean      NOT NULL DEFAULT false,
    created_at          timestamptz  NOT NULL DEFAULT now(),
    updated_at          timestamptz  NOT NULL DEFAULT now(),
    version             bigint       NOT NULL DEFAULT 0,
    CONSTRAINT app_lm_confidential_report_person_uq UNIQUE (project_id, person_id),
    CONSTRAINT app_lm_confidential_report_failure_status_chk CHECK (failure IS NULL OR status = 'FAILED'),
    CONSTRAINT app_lm_confidential_report_draft_chk CHECK (draft IS NOT NULL OR status IN ('QUEUED', 'RUNNING', 'FAILED'))
);

COMMENT ON TABLE app_lm_confidential_report IS
    'The latest confidential report on one person for one position: its draft, its job state and the document it was '
    'filed as. Staff only. Tenant data: every read filters by workspace_id.';

CREATE INDEX app_lm_confidential_report_due_idx ON app_lm_confidential_report (workspace_id, created_at)
    WHERE status IN ('QUEUED', 'RUNNING');
CREATE INDEX app_lm_confidential_report_person_idx ON app_lm_confidential_report (person_id);

CREATE TRIGGER app_lm_confidential_report_touch BEFORE UPDATE ON app_lm_confidential_report
    FOR EACH ROW EXECUTE FUNCTION app_lm_touch_updated_at();

ALTER TABLE app_lm_confidential_report ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_confidential_report FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_confidential_report
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));

-- The worker's walk (V191's idiom): a report waiting its turn, or one claimed by an instance that stopped beating.
-- Wider than the claim, never narrower.
CREATE FUNCTION app_lm_workspaces_with_confidential_reports_due(p_stale_before timestamptz)
    RETURNS SETOF uuid
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
    outside text := current_setting('app.rls_maintenance', true);
BEGIN
    PERFORM set_config('app.rls_maintenance', 'on', true);
    RETURN QUERY
        SELECT DISTINCT r.workspace_id FROM app_lm_confidential_report r
         WHERE r.status = 'QUEUED' OR (r.status = 'RUNNING' AND r.heartbeat_at < p_stale_before);
    PERFORM set_config('app.rls_maintenance', coalesce(outside, ''), true);
END
$$;

REVOKE ALL ON FUNCTION app_lm_workspaces_with_confidential_reports_due(timestamptz) FROM PUBLIC;

-- A created report is one of the person's documents, filed under its own category.
ALTER TABLE app_lm_person_document DROP CONSTRAINT app_lm_person_document_category_chk;
ALTER TABLE app_lm_person_document ADD CONSTRAINT app_lm_person_document_category_chk
    CHECK (category IN ('CV', 'COVER_LETTER', 'REFERENCE', 'CERTIFICATE', 'ASSESSMENT', 'OTHER', 'CONFIDENTIAL_REPORT'));
