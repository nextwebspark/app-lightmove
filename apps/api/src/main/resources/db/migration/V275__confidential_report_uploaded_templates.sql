-- Confidential reports in a firm's own template (docs/confidential-reports.md, "Reports in an uploaded template"):
-- the template version a report was started in, pinned so a later file never changes a draft under way (null once
-- that template is deleted: the report is started again in another), and whether the AI wrote the parts it asks for.
ALTER TABLE app_lm_confidential_report DROP CONSTRAINT app_lm_confidential_report_template_chk;
ALTER TABLE app_lm_confidential_report ADD CONSTRAINT app_lm_confidential_report_template_chk
    CHECK (template IN ('STANDARD', 'UPLOADED'));
ALTER TABLE app_lm_confidential_report
    ADD COLUMN template_version_id uuid REFERENCES app_lm_report_template_version (id) ON DELETE SET NULL;
ALTER TABLE app_lm_confidential_report ADD COLUMN ai_wrote_template_parts boolean NOT NULL DEFAULT false;

CREATE INDEX app_lm_confidential_report_template_version_idx ON app_lm_confidential_report (template_version_id)
    WHERE template_version_id IS NOT NULL;
