-- What the assistant may not do itself (send an email, book a call, look up contacts) it links to instead: the screen in
-- Uncava where the person does it, built by the server from the mandate's own records and never written by the model.
-- Stored on the turn beside its proposed changes, under app_lm_assistant_turn's policy.
ALTER TABLE app_lm_assistant_turn
    ADD COLUMN handoffs jsonb;
