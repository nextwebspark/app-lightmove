-- Uncava's standard privacy notice for candidates (docs/gdpr/hosted-privacy-notice.md): a firm that has not linked its
-- own notice uses one Uncava writes in its name, served at /privacy-notice/{key}. The key is random rather than the
-- workspace's slug, so the public page says nothing about which firms use Uncava; it is not a credential, since the
-- notice is meant to be read by anyone the firm emails. app_lm_workspace carries no row-level security, so the page
-- finds its workspace here before it opens that workspace's scope.
ALTER TABLE app_lm_workspace
    ADD COLUMN privacy_notice_key varchar(32) NOT NULL DEFAULT replace(gen_random_uuid()::text, '-', '');

ALTER TABLE app_lm_workspace
    ADD CONSTRAINT app_lm_workspace_privacy_notice_key_uk UNIQUE (privacy_notice_key);

COMMENT ON COLUMN app_lm_workspace.privacy_notice_key IS
    'The random key in the public link to the firm''s standard privacy notice; every workspace gets its own at creation.';
