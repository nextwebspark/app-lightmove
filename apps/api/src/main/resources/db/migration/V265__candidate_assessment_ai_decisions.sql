-- #1469 (counsel C5): every AI-drafted score and report section is confirmed by a person, one at a time, and nothing
-- is submitted while one is still the AI's. What the AI drafted is kept beside what the team decided, staff-only.
--
-- ai_draft_origins names, for each key still in ai_drafted, the prompt version that drafted it and when, so the
-- decision on it is counted against that version. A key drafted before V265 has no entry.
-- ai_declined holds the keys whose AI draft a person cleared: Assess with AI never writes there again.
ALTER TABLE app_lm_candidate_scorecard
    ADD COLUMN ai_draft_origins jsonb NOT NULL DEFAULT '{}'::jsonb
        CONSTRAINT app_lm_candidate_scorecard_ai_draft_origins_chk CHECK (jsonb_typeof(ai_draft_origins) = 'object'),
    ADD COLUMN ai_declined jsonb NOT NULL DEFAULT '[]'::jsonb
        CONSTRAINT app_lm_candidate_scorecard_ai_declined_chk CHECK (jsonb_typeof(ai_declined) = 'array');

-- One person's decision on one AI draft, written in the transaction that adopted it: KEPT as drafted (Confirm),
-- CHANGED or CLEARED by a save, or SCORED, a person scoring a criterion the AI found too little evidence for. draft_key
-- is ai_drafted's key (a criterion's PANEL:name match key, or report:<section>). The texts are the candidate's data —
-- the evidence the AI wrote and the words the team kept — and name no colleague; who decided is an id, named at read.
CREATE TABLE app_lm_candidate_assessment_ai_decision (
    id             uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id   uuid        NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    scorecard_id   uuid        NOT NULL REFERENCES app_lm_candidate_scorecard (id) ON DELETE CASCADE,
    candidate_id   uuid        NOT NULL REFERENCES app_lm_project_candidate (id) ON DELETE CASCADE,
    draft_key      text        NOT NULL,
    prompt_id      varchar(64),
    prompt_version integer,
    ai_score       integer
        CONSTRAINT app_lm_candidate_assessment_ai_decision_ai_score_chk CHECK (ai_score BETWEEN 0 AND 10),
    ai_text        text,
    ai_sources     jsonb       NOT NULL DEFAULT '[]'::jsonb
        CONSTRAINT app_lm_candidate_assessment_ai_decision_sources_chk CHECK (jsonb_typeof(ai_sources) = 'array'),
    drafted_at     timestamptz,
    outcome        varchar(16) NOT NULL
        CONSTRAINT app_lm_candidate_assessment_ai_decision_outcome_chk
            CHECK (outcome IN ('KEPT', 'CHANGED', 'CLEARED', 'SCORED')),
    final_score    integer
        CONSTRAINT app_lm_candidate_assessment_ai_decision_final_score_chk CHECK (final_score BETWEEN 0 AND 10),
    final_text     text,
    decided_by     uuid        REFERENCES app_lm_user (id) ON DELETE SET NULL,
    decided_at     timestamptz NOT NULL
);

CREATE INDEX app_lm_candidate_assessment_ai_decision_scorecard_idx
    ON app_lm_candidate_assessment_ai_decision (scorecard_id, decided_at DESC);
CREATE INDEX app_lm_candidate_assessment_ai_decision_candidate_idx
    ON app_lm_candidate_assessment_ai_decision (candidate_id);

COMMENT ON TABLE app_lm_candidate_assessment_ai_decision IS
    'What the AI drafted on an assessment against what a person kept, changed or cleared. Tenant data, staff-only: '
    'it never rides CandidateResponse; erased with the scorecard. Forced RLS.';

ALTER TABLE app_lm_candidate_assessment_ai_decision ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_candidate_assessment_ai_decision FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_candidate_assessment_ai_decision
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));
