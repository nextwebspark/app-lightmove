-- What an import row's filing created, as the import knew it: research naming a suppressed profile takes back only
-- that (SuppressedProfileResearch). A person the row founded is erased, a mapping it made is removed, and a mapping
-- held before keeps everything. Null for a company row, and for a row queued before this column, read as held.
ALTER TABLE app_lm_import_enrichment_item ADD COLUMN filing varchar(16)
    CONSTRAINT app_lm_import_enrichment_item_filing_chk
        CHECK (filing IN ('NEW_PERSON', 'NEW_MAPPING', 'HELD_MAPPING'));
