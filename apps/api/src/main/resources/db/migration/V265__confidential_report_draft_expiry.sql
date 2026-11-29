-- Confidential reports (docs/confidential-reports.md): a draft nobody has changed in 30 days expires. One never created
-- goes with its row; one started over a created report goes alone, and the row is the created report again, with no
-- draft to edit until a new one is started — so a created report may now hold no draft.
ALTER TABLE app_lm_confidential_report DROP CONSTRAINT app_lm_confidential_report_draft_chk;
ALTER TABLE app_lm_confidential_report ADD CONSTRAINT app_lm_confidential_report_draft_chk
    CHECK (draft IS NOT NULL OR status IN ('QUEUED', 'RUNNING', 'FAILED', 'CREATED'));

CREATE INDEX app_lm_confidential_report_expiry_idx ON app_lm_confidential_report (workspace_id, updated_at)
    WHERE status IN ('REVIEW', 'FAILED');
