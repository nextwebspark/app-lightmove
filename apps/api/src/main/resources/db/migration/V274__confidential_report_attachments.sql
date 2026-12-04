-- Confidential reports (docs/confidential-reports.md): the person's own documents a report's PDF carries after its last
-- page, untouched. Report settings name the categories a new draft ticks; the draft holds the researcher's choice;
-- a created report pins the versions it was created with, each with its file name, so a later PDF carries the same
-- files and the Assessment card can name one deleted since.
ALTER TABLE app_lm_report_settings
    ADD COLUMN default_attachments jsonb NOT NULL DEFAULT '["CV"]'::jsonb
        CONSTRAINT app_lm_report_settings_attachments_chk CHECK (
            jsonb_typeof(default_attachments) = 'array'
            AND default_attachments
                <@ '["CV", "COVER_LETTER", "REFERENCE", "CERTIFICATE", "ASSESSMENT", "OTHER"]'::jsonb);

ALTER TABLE app_lm_confidential_report
    ADD COLUMN attachments jsonb NOT NULL DEFAULT '[]'::jsonb
        CONSTRAINT app_lm_confidential_report_attachments_chk CHECK (jsonb_typeof(attachments) = 'array');
