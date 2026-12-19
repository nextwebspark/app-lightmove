-- What an answer's model rounds took, and what its person thought of it (docs/assistant-roadmap.md, Phase 0).
-- context_tokens is the first round's prompt, peak_context_tokens the largest round's, cached_tokens the prompt
-- tokens the provider read from its cache over every round. All null on a turn answered before this.
ALTER TABLE app_lm_assistant_turn
    ADD COLUMN rounds              integer,
    ADD COLUMN context_tokens      integer,
    ADD COLUMN peak_context_tokens integer,
    ADD COLUMN cached_tokens       integer,
    ADD COLUMN feedback            varchar(16)
        CONSTRAINT app_lm_assistant_turn_feedback_check CHECK (feedback IN ('HELPFUL', 'UNHELPFUL')),
    ADD COLUMN feedback_reason     varchar(500),
    ADD COLUMN feedback_at         timestamptz;
