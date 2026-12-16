-- The assistant proposes changes as well as companies (docs/architecture/api-mcp-write-access-plan.md §5.5): each is a
-- capability's change the model named, stored on its turn, and run only when the person confirms it, as them, through
-- the same gate as the public API's writes. proposed_changes is what the model proposed; changes_applied is the
-- person's answer and what became of each change. A child of app_lm_assistant_turn, under its policy.
ALTER TABLE app_lm_assistant_turn
    ADD COLUMN proposed_changes jsonb,
    ADD COLUMN changes_applied  jsonb;
