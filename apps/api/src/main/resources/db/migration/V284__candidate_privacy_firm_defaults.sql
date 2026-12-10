-- Every workspace names its firm from the start: a new one is seeded at founding (CandidatePrivacySeeding), and this
-- fills the ones already here. A blank legal name takes the workspace's name; a blank privacy contact takes the
-- address of the workspace's earliest-joined active admin. A value an admin saved is never touched, and the notice
-- link is never guessed. Both stay editable in Settings → Data & retention → Candidate privacy.

WITH firm AS (
    SELECT w.id AS workspace_id,
           w.name AS firm_name,
           (SELECT u.email
            FROM app_lm_workspace_member m
            JOIN app_lm_workspace_member_role mr ON mr.member_id = m.id
            JOIN app_lm_role r ON r.id = mr.role_id AND r.scope = 'WORKSPACE' AND r.name = 'ADMIN'
            JOIN app_lm_user u ON u.id = m.user_id AND u.kind = 'PERSON'
            WHERE m.workspace_id = w.id AND m.status = 'ACTIVE'
            ORDER BY m.joined_at NULLS LAST, m.id
            LIMIT 1) AS admin_email
    FROM app_lm_workspace w
    WHERE w.status <> 'DELETED'
)
INSERT INTO app_lm_workspace_candidate_privacy (workspace_id, controller_name, privacy_contact_email)
SELECT workspace_id, left(firm_name, 200), admin_email
FROM firm
ON CONFLICT (workspace_id) DO UPDATE SET
    controller_name = COALESCE(app_lm_workspace_candidate_privacy.controller_name, EXCLUDED.controller_name),
    privacy_contact_email = COALESCE(app_lm_workspace_candidate_privacy.privacy_contact_email,
                                     EXCLUDED.privacy_contact_email)
WHERE app_lm_workspace_candidate_privacy.controller_name IS NULL
   OR app_lm_workspace_candidate_privacy.privacy_contact_email IS NULL;
