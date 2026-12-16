-- A workspace founded from here on starts with Draft assessments with AI and AI-enrich on capture on; an admin turns
-- either off in Settings. Workspaces that exist keep what they have.
ALTER TABLE app_lm_workspace
    ALTER COLUMN ai_draft_assessments SET DEFAULT true,
    ALTER COLUMN ai_enrich_automatically SET DEFAULT true;
