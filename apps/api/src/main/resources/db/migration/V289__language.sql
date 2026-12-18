-- The language Uncava speaks to a person (docs/languages.md): their own choice, else their workspace's, else English.
-- A null is "not chosen". V1's locale held a picker's choice that nothing read, and its 'en' was the default rather
-- than anyone's choice, so it becomes "not chosen": nobody's language changes. Other stored codes are kept, and one
-- that names no language shown in the deployment reads as "not chosen" too.
ALTER TABLE app_lm_user RENAME COLUMN locale TO language;

ALTER TABLE app_lm_user
    ALTER COLUMN language DROP NOT NULL,
    ALTER COLUMN language DROP DEFAULT;

UPDATE app_lm_user SET language = NULL WHERE language = 'en';

ALTER TABLE app_lm_user
    ADD CONSTRAINT app_lm_user_language_chk CHECK (language ~ '^[a-z]{2,3}$');

COMMENT ON COLUMN app_lm_user.language IS
    'The language the person chose for screens and the emails sent to them; null follows their workspace''s.';

ALTER TABLE app_lm_workspace
    ADD COLUMN language varchar(16)
        CONSTRAINT app_lm_workspace_language_chk CHECK (language ~ '^[a-z]{2,3}$');

COMMENT ON COLUMN app_lm_workspace.language IS
    'The language new members start in and candidates are written to unless they have their own; null is English.';
