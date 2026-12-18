-- The language Uncava speaks to a person (docs/languages.md): their own choice, else their workspace's, else English.
-- A null is "not chosen". It is a new column rather than a rename of V1's locale, which the revision still serving
-- during a deploy reads and writes; locale keeps its default for that revision's inserts and goes in a later migration.
-- Locale held a picker's choice that nothing read, and its 'en' was the default rather than anyone's choice, so only
-- another code is carried over; one naming no language shown in the deployment reads as "not chosen" too.
ALTER TABLE app_lm_user
    ADD COLUMN language varchar(16)
        CONSTRAINT app_lm_user_language_chk CHECK (language ~ '^[a-z]{2,3}$');

UPDATE app_lm_user SET language = locale WHERE locale <> 'en';

COMMENT ON COLUMN app_lm_user.language IS
    'The language the person chose for screens and the emails sent to them; null follows their workspace''s.';
COMMENT ON COLUMN app_lm_user.locale IS
    'Retired by V289 for language; kept only for the revision serving during that deploy.';

ALTER TABLE app_lm_workspace
    ADD COLUMN language varchar(16)
        CONSTRAINT app_lm_workspace_language_chk CHECK (language ~ '^[a-z]{2,3}$');

COMMENT ON COLUMN app_lm_workspace.language IS
    'The language new members start in and candidates are written to unless they have their own; null is English.';
