-- Privacy requests (docs/gdpr/privacy-requests.md): every copy, deletion, correction or other request a person made of
-- the firm, from their privacy page or logged by an admin, with its due date one month after it arrived (Art. 12(3)).
-- An export answers a copy, an erasure every request of the person's; anything else is marked answered. Answered rows
-- stay, and an erased person's keep no link to them.
CREATE TABLE app_lm_privacy_request (
    id              uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id    uuid        NOT NULL REFERENCES app_lm_workspace (id) ON DELETE CASCADE,
    person_id       uuid        REFERENCES app_lm_person (id) ON DELETE SET NULL,
    requested_right varchar(16) NOT NULL
        CONSTRAINT app_lm_privacy_request_right_chk CHECK (requested_right IN ('COPY', 'DELETION', 'CORRECTION', 'OTHER')),
    source          varchar(16) NOT NULL
        CONSTRAINT app_lm_privacy_request_source_chk CHECK (source IN ('PRIVACY_PAGE', 'LOGGED')),
    reference       varchar(40),
    received_on     date        NOT NULL,
    due_on          date        NOT NULL,
    logged_by       uuid        REFERENCES app_lm_user (id) ON DELETE SET NULL,
    answered_at     timestamptz,
    answered_by     uuid        REFERENCES app_lm_user (id) ON DELETE SET NULL,
    answered_how    varchar(16)
        CONSTRAINT app_lm_privacy_request_answered_how_chk CHECK (answered_how IN ('EXPORTED', 'ERASED', 'MARKED')),
    reminded_at     timestamptz,
    created_at      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT app_lm_privacy_request_answer_chk CHECK ((answered_at IS NULL) = (answered_how IS NULL)),
    CONSTRAINT app_lm_privacy_request_due_chk CHECK (due_on >= received_on)
);

COMMENT ON TABLE app_lm_privacy_request IS
    'What a person asked the firm to do with their data, its due date and how it was answered. Admins only. '
    'Tenant data: every read filters by workspace_id.';

-- One open request of each kind per person: asking again adds nothing to answer.
CREATE UNIQUE INDEX app_lm_privacy_request_open_uq ON app_lm_privacy_request (person_id, requested_right)
    WHERE answered_at IS NULL;
CREATE INDEX app_lm_privacy_request_open_due_idx ON app_lm_privacy_request (workspace_id, due_on)
    WHERE answered_at IS NULL;
CREATE INDEX app_lm_privacy_request_logged_by_idx ON app_lm_privacy_request (logged_by) WHERE logged_by IS NOT NULL;
CREATE INDEX app_lm_privacy_request_answered_by_idx ON app_lm_privacy_request (answered_by)
    WHERE answered_by IS NOT NULL;

ALTER TABLE app_lm_privacy_request ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_lm_privacy_request FORCE ROW LEVEL SECURITY;
CREATE POLICY app_lm_tenant ON app_lm_privacy_request
    USING (app_lm_tenant_visible(workspace_id))
    WITH CHECK (app_lm_tenant_visible(workspace_id));

-- Its own action rather than WORKSPACE_MANAGE, as PERSON_ERASE and PERSON_SUBJECT_ACCESS are: closing a deletion
-- request without an erasure is a compliance decision, granted on its own. ADMIN alone.
INSERT INTO app_lm_action (scope, name, description)
VALUES ('WORKSPACE', 'PRIVACY_REQUEST_MANAGE', 'See, log and mark answered the privacy requests people made')
ON CONFLICT (scope, name) DO NOTHING;

INSERT INTO app_lm_role_action (role_id, action_id)
SELECT r.id, a.id
FROM app_lm_role r
JOIN app_lm_action a ON a.scope = 'WORKSPACE' AND a.name = 'PRIVACY_REQUEST_MANAGE'
WHERE r.scope = 'WORKSPACE' AND r.name = 'ADMIN'
ON CONFLICT (role_id, action_id) DO NOTHING;

-- The reminder's walk (V191's idiom): an open request not yet reminded, due between the two dates. The scan passes a
-- day either side of its UTC window, so every workspace's own today falls inside: wider than the claim, never
-- narrower.
CREATE FUNCTION app_lm_workspaces_with_privacy_requests_due(p_from date, p_until date)
    RETURNS SETOF uuid
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
    outside text := current_setting('app.rls_maintenance', true);
BEGIN
    PERFORM set_config('app.rls_maintenance', 'on', true);
    RETURN QUERY
        SELECT DISTINCT r.workspace_id FROM app_lm_privacy_request r
         WHERE r.answered_at IS NULL AND r.reminded_at IS NULL AND r.due_on BETWEEN p_from AND p_until;
    PERFORM set_config('app.rls_maintenance', coalesce(outside, ''), true);
END
$$;

REVOKE ALL ON FUNCTION app_lm_workspaces_with_privacy_requests_due(date, date) FROM PUBLIC;

-- The requests the privacy page took in the last 92 days (PersonDataRequests' window), one per person and kind, open:
-- the audit trail that would say one was answered is not this role's to read, so an admin marks those answered on the
-- list. Counted as reminded, so the first scan does not send every admin a line for each. An erased person took their
-- timeline with them.
INSERT INTO app_lm_privacy_request (workspace_id, person_id, requested_right, source, received_on, due_on, reminded_at,
                                    created_at)
SELECT p.workspace_id, a.person_id, upper(a.details ->> 'kind'), 'PRIVACY_PAGE',
       (max(a.occurred_at) AT TIME ZONE 'UTC')::date,
       ((max(a.occurred_at) AT TIME ZONE 'UTC')::date + interval '1 month')::date,
       now(), max(a.occurred_at)
FROM app_lm_person_activity a
JOIN app_lm_person p ON p.id = a.person_id
WHERE a.kind = 'PRIVACY_REQUEST_RECEIVED' AND a.details ->> 'kind' IN ('copy', 'deletion')
  AND a.occurred_at >= now() - interval '92 days'
GROUP BY p.workspace_id, a.person_id, a.details ->> 'kind';

-- A week before one is due, every admin hears of it.
ALTER TABLE app_lm_notification DROP CONSTRAINT app_lm_notification_kind_chk;
ALTER TABLE app_lm_notification
    ADD CONSTRAINT app_lm_notification_kind_chk
        CHECK (kind IN ('TASK_ASSIGNED', 'TASK_DUE_SOON', 'TASK_OVERDUE', 'MENTIONED', 'OUTREACH_REPLIED',
                        'OUTREACH_BOUNCED', 'CALL_BOOKED', 'ADDED_TO_TEAM', 'TASKS_MOVED',
                        'COPY_REQUESTED', 'DELETION_REQUESTED', 'PERSON_OBJECTED', 'CANDIDATE_OPTED_OUT',
                        'CONSENT_ANSWERED', 'PRIVACY_REQUEST_DUE'));
