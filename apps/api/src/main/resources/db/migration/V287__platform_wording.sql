-- Platform wording: a super admin's edits of the English people read on screens, in emails and in reports. Shipped
-- text is code; an edit is a draft until it is published in a numbered release, and the live label names the
-- release that serves. Platform tables: no workspace, and no reference into a tenant table.

-- The working set: one draft per text. A null text puts the shipped text back when published.
CREATE TABLE app_lm_platform_wording_draft (
    key            varchar(160) PRIMARY KEY,
    text           text,
    shipped_sha256 char(64)     NOT NULL,
    note           varchar(300),
    updated_by     uuid         REFERENCES app_lm_user (id) ON DELETE SET NULL,
    updated_at     timestamptz  NOT NULL DEFAULT now()
);

-- overrides: every edited text in this release, {key: {text, shippedSha256}}. changes: [{key, from, to}].
CREATE TABLE app_lm_platform_wording_release (
    version      integer      PRIMARY KEY CHECK (version > 0),
    overrides    jsonb        NOT NULL,
    changes      jsonb        NOT NULL,
    note         varchar(500) NOT NULL,
    published_by uuid         REFERENCES app_lm_user (id) ON DELETE SET NULL,
    published_at timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE app_lm_platform_wording_label (
    label    varchar(40)  PRIMARY KEY,
    version  integer      NOT NULL REFERENCES app_lm_platform_wording_release (version),
    moved_by uuid         REFERENCES app_lm_user (id) ON DELETE SET NULL,
    moved_at timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE app_lm_platform_wording_label_move (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    label        varchar(40)  NOT NULL,
    from_version integer,
    to_version   integer      NOT NULL,
    reason       varchar(500),
    moved_by     uuid         REFERENCES app_lm_user (id) ON DELETE SET NULL,
    moved_at     timestamptz  NOT NULL DEFAULT now()
);

-- A release is never rewritten and a move never unsaid. UPDATE of the author column alone is let through: erasing an
-- account sets published_by / moved_by null, which must not be refused.
CREATE FUNCTION app_lm_platform_wording_is_append_only() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        IF TG_TABLE_NAME = 'app_lm_platform_wording_release'
           AND (to_jsonb(NEW) - 'published_by') = (to_jsonb(OLD) - 'published_by') THEN
            RETURN NEW;
        END IF;
        IF TG_TABLE_NAME = 'app_lm_platform_wording_label_move'
           AND (to_jsonb(NEW) - 'moved_by') = (to_jsonb(OLD) - 'moved_by') THEN
            RETURN NEW;
        END IF;
    END IF;
    RAISE EXCEPTION '% is append-only (attempted %)', TG_TABLE_NAME, TG_OP
        USING ERRCODE = 'insufficient_privilege';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER app_lm_platform_wording_release_append_only
    BEFORE UPDATE OR DELETE ON app_lm_platform_wording_release
    FOR EACH ROW EXECUTE FUNCTION app_lm_platform_wording_is_append_only();

CREATE TRIGGER app_lm_platform_wording_label_move_append_only
    BEFORE UPDATE OR DELETE ON app_lm_platform_wording_label_move
    FOR EACH ROW EXECUTE FUNCTION app_lm_platform_wording_is_append_only();

-- Release 1 is the shipped wording, so a roll back can always reach it.
INSERT INTO app_lm_platform_wording_release (version, overrides, changes, note)
VALUES (1, '{}'::jsonb, '[]'::jsonb, 'The wording every screen, email and report shipped with');

INSERT INTO app_lm_platform_wording_label (label, version) VALUES ('live', 1);

COMMENT ON TABLE app_lm_platform_wording_draft IS
    'Unpublished edits of shipped wording, one per text. Seen only in the platform console.';
COMMENT ON TABLE app_lm_platform_wording_release IS
    'Published wording releases: the full set of edited texts each serves. Append-only.';
COMMENT ON TABLE app_lm_platform_wording_label IS
    'Which wording release serves: the live label.';

INSERT INTO app_lm_action (scope, name, description)
VALUES ('PLATFORM', 'WORDING_MANAGE', 'Read the wording people see, and save or discard a draft of a text'),
       ('PLATFORM', 'WORDING_PUBLISH', 'Publish the drafts as a wording release, or put an earlier release back')
ON CONFLICT (scope, name) DO NOTHING;

INSERT INTO app_lm_role_action (role_id, action_id)
SELECT r.id, a.id
FROM app_lm_role r
JOIN app_lm_action a ON a.scope = 'PLATFORM' AND a.name IN ('WORDING_MANAGE', 'WORDING_PUBLISH')
WHERE r.scope = 'PLATFORM' AND r.name = 'SUPER_ADMIN'
ON CONFLICT (role_id, action_id) DO NOTHING;
