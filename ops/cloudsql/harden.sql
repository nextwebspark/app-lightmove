-- Least-privilege hardening for the LightMove application role.
--
-- Run ONCE, as a superuser, AFTER Flyway has applied the migrations (the tables must exist before
-- their ownership can be reassigned):
--
--   gcloud sql connect bright-gcc --user=postgres --database=lightmove < ops/cloudsql/harden.sql
--
-- Why this is not a Flyway migration: Flyway connects as lm_app, so lm_app owns everything it
-- creates — and a Postgres table owner can always re-grant itself a privilege it just revoked.
-- Dropping privileges from yourself is theatre. It has to come from a role that outranks you.

-- The runtime role and the database are variables, so one file serves every stack:
--   psql -v app_role=uncava_app -v db_name=uncava -f harden.sql
-- Left unset they are the legacy stack's (lm_app on lightmove), so an existing runbook keeps working.
\if :{?app_role}
\else
    \set app_role 'lm_app'
\endif
\if :{?db_name}
\else
    \set db_name 'lightmove'
\endif
-- A DO block is dollar-quoted, so psql does not interpolate into it: the role reaches it as a setting.
SELECT set_config('harden.app_role', :'app_role', false);

-- 1. Cloud SQL grants every gcloud-created user cloudsqlsuperuser, which is far more than an
--    application needs. Take it back.
REVOKE cloudsqlsuperuser FROM :"app_role";

-- 2. The audit trail becomes genuinely append-only: owned by postgres, and lm_app may only add rows
--    and read them back. Even a full SQL-injection foothold in the app cannot erase its own tracks.
ALTER TABLE app_lm_audit_event OWNER TO postgres;
ALTER SEQUENCE app_lm_audit_event_id_seq OWNER TO postgres;

REVOKE ALL     ON app_lm_audit_event        FROM :"app_role";
GRANT  INSERT, SELECT ON app_lm_audit_event TO   :"app_role";
GRANT  USAGE   ON SEQUENCE app_lm_audit_event_id_seq TO :"app_role";

-- Owned by postgres from here on, so only this file can index it: V74 skips the index it cannot
-- create. Supports the position panel's per-target activity read.
CREATE INDEX IF NOT EXISTS app_lm_audit_event_target_idx
    ON app_lm_audit_event (target_type, target_id, id DESC)
    WHERE outcome = 'SUCCESS';

-- The customer audit log's read, one workspace newest first by id (V165 skips it for the same reason).
-- CONCURRENTLY, so audit inserts keep landing while it builds. It cannot run inside a transaction block, so this file
-- is fed to psql as the header says — never with -1/--single-transaction. A concurrent build that failed leaves an
-- INVALID index IF NOT EXISTS would skip forever, so a leftover one is dropped first and built again.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
               WHERE c.relname = 'app_lm_audit_event_workspace_id_idx' AND NOT i.indisvalid) THEN
        DROP INDEX app_lm_audit_event_workspace_id_idx;
    END IF;
END
$$;
CREATE INDEX CONCURRENTLY IF NOT EXISTS app_lm_audit_event_workspace_id_idx
    ON app_lm_audit_event (workspace_id, id DESC);

-- 2b. The contact-credit ledger (V121) is append-only on the same terms: it is what a workspace was charged,
--     and a foothold in the app must not be able to rewrite a balance's history. V121's trigger refuses UPDATE
--     and DELETE for every role; this takes the privilege away besides.
DO $$
BEGIN
    IF to_regclass('public.app_lm_credit_entry') IS NOT NULL THEN
        EXECUTE 'ALTER TABLE app_lm_credit_entry OWNER TO postgres';
        EXECUTE 'ALTER SEQUENCE app_lm_credit_entry_id_seq OWNER TO postgres';
        EXECUTE format('REVOKE ALL ON app_lm_credit_entry FROM %I', current_setting('harden.app_role'));
        EXECUTE format('GRANT  INSERT, SELECT ON app_lm_credit_entry TO %I', current_setting('harden.app_role'));
        EXECUTE format('GRANT  USAGE ON SEQUENCE app_lm_credit_entry_id_seq TO %I', current_setting('harden.app_role'));
    END IF;
END $$;

-- 2d. The prompt registry's versions and label moves (V235, #1316) are append-only on the same terms: which text
--     served, and who put it live, must not be rewritable from a foothold in the app. V235's trigger refuses UPDATE
--     and DELETE; this takes the privilege away besides. A later migration cannot alter these two, as with the others.
DO $$
BEGIN
    IF to_regclass('public.app_lm_platform_prompt_version') IS NOT NULL THEN
        EXECUTE 'ALTER TABLE app_lm_platform_prompt_version OWNER TO postgres';
        EXECUTE format('REVOKE ALL ON app_lm_platform_prompt_version FROM %I', current_setting('harden.app_role'));
        EXECUTE format('GRANT  INSERT, SELECT ON app_lm_platform_prompt_version TO %I', current_setting('harden.app_role'));
        EXECUTE 'ALTER TABLE app_lm_platform_prompt_label_move OWNER TO postgres';
        EXECUTE format('REVOKE ALL ON app_lm_platform_prompt_label_move FROM %I', current_setting('harden.app_role'));
        EXECUTE format('GRANT  INSERT, SELECT ON app_lm_platform_prompt_label_move TO %I', current_setting('harden.app_role'));
    END IF;
END $$;

-- 2e. The record of every application variable change (V241, #1314) is append-only on the same terms: what a limit
--     was, and who moved it, must not be rewritable from a foothold in the app. V241's trigger refuses UPDATE and
--     DELETE; this takes the privilege away besides. The overrides themselves stay lm_app's: it writes them.
DO $$
BEGIN
    IF to_regclass('public.app_lm_platform_setting_change') IS NOT NULL THEN
        EXECUTE 'ALTER TABLE app_lm_platform_setting_change OWNER TO postgres';
        EXECUTE format('REVOKE ALL ON app_lm_platform_setting_change FROM %I', current_setting('harden.app_role'));
        EXECUTE format('GRANT  INSERT, SELECT ON app_lm_platform_setting_change TO %I', current_setting('harden.app_role'));
    END IF;
END $$;

-- 2f. The platform wording's releases and live-label moves (V280) are append-only on the same terms: what every reader
--     was shown, and who published it, must not be rewritable from a foothold in the app. V280's trigger refuses
--     UPDATE and DELETE; this takes the privilege away besides. The drafts and the label stay lm_app's: it writes them.
DO $$
BEGIN
    IF to_regclass('public.app_lm_platform_wording_release') IS NOT NULL THEN
        EXECUTE 'ALTER TABLE app_lm_platform_wording_release OWNER TO postgres';
        EXECUTE format('REVOKE ALL ON app_lm_platform_wording_release FROM %I', current_setting('harden.app_role'));
        EXECUTE format('GRANT  INSERT, SELECT ON app_lm_platform_wording_release TO %I', current_setting('harden.app_role'));
        EXECUTE 'ALTER TABLE app_lm_platform_wording_label_move OWNER TO postgres';
        EXECUTE format('REVOKE ALL ON app_lm_platform_wording_label_move FROM %I', current_setting('harden.app_role'));
        EXECUTE format('GRANT  INSERT, SELECT ON app_lm_platform_wording_label_move TO %I', current_setting('harden.app_role'));
    END IF;
END $$;

-- 2c. Row-level security on the two tables this file owns (V190, #1085). Where they were already postgres's when V190
--     ran, it skipped them with a warning; where they were still lm_app's it applied the same policies, which the
--     ownership change keeps. Either way this leaves both forced with their policies; until it has, every API boot
--     logs that they wait on it (TenantTableGuard.HARDEN_OWNED) rather than refusing, since the deploy has already
--     migrated. The audit trail is never refused a line, and is read in its own workspace, or the account's; the
--     ledger is a plain tenant table.
DO $$
BEGIN
    ALTER TABLE app_lm_audit_event ENABLE ROW LEVEL SECURITY;
    ALTER TABLE app_lm_audit_event FORCE ROW LEVEL SECURITY;
    IF NOT EXISTS (SELECT 1 FROM pg_policy WHERE polrelid = 'app_lm_audit_event'::regclass) THEN
        CREATE POLICY app_lm_tenant_read ON app_lm_audit_event FOR SELECT
            USING (workspace_id IS NULL OR app_lm_tenant_visible(workspace_id));
        CREATE POLICY app_lm_tenant_write ON app_lm_audit_event FOR INSERT WITH CHECK (true);
    END IF;
    IF to_regclass('public.app_lm_credit_entry') IS NOT NULL THEN
        ALTER TABLE app_lm_credit_entry ENABLE ROW LEVEL SECURITY;
        ALTER TABLE app_lm_credit_entry FORCE ROW LEVEL SECURITY;
        IF NOT EXISTS (SELECT 1 FROM pg_policy WHERE polrelid = 'app_lm_credit_entry'::regclass) THEN
            CREATE POLICY app_lm_tenant ON app_lm_credit_entry
                USING (app_lm_tenant_visible(workspace_id))
                WITH CHECK (app_lm_tenant_visible(workspace_id));
        END IF;
    END IF;
END $$;

-- 3. The company universe is reference data: the brightdata pipeline writes it (through
--    the pipeline), the application only reads it. Giving lm_app write access would buy nothing and
--    would let a SQL-injection foothold in the app rewrite every company a consultant sees.
--
--    app_lm_apollo_companies is the universe the product actually reads. It is loaded out of band by
--    the pipeline and is typically already owned by the human who loaded it, which is why the grant is
--    guarded: on a database where postgres does not own it, ALTER TABLE would fail and take the rest
--    of this file with it.
--
--    Ownership, not just the grant. In Postgres an owner is not bound by the grant table: it can
--    re-GRANT itself anything a REVOKE took away, and TRUNCATE, ALTER or DROP the table regardless.
--    Where lm_app owns this table — which is the case on any database where the app created it — the
--    read-only property above is a claim and not a control. Reassign where the connected role is able
--    to, and say so out loud where it cannot, so a database on which the property does not hold is
--    never mistaken for one on which it does.
DO $$
DECLARE
    current_owner text;
BEGIN
    IF to_regclass('public.app_lm_apollo_companies') IS NOT NULL THEN
        SELECT pg_get_userbyid(relowner) INTO current_owner
        FROM pg_class WHERE oid = 'public.app_lm_apollo_companies'::regclass;

        IF current_owner <> 'postgres' THEN
            IF pg_has_role(current_user, current_owner, 'USAGE') THEN
                EXECUTE 'ALTER TABLE app_lm_apollo_companies OWNER TO postgres';
            ELSE
                RAISE NOTICE 'app_lm_apollo_companies is owned by % and this role cannot reassign it. The universe stays writable by its owner: re-run this file as postgres.', current_owner;
            END IF;
        END IF;

        EXECUTE format('REVOKE ALL    ON app_lm_apollo_companies FROM %I', current_setting('harden.app_role'));
        EXECUTE format('GRANT  SELECT ON app_lm_apollo_companies TO   %I', current_setting('harden.app_role'));

        -- Only an owner can index it, so V112 skips this here: the assistant's exact-name lookups.
        IF pg_get_userbyid((SELECT relowner FROM pg_class
                            WHERE oid = 'public.app_lm_apollo_companies'::regclass)) = current_user THEN
            EXECUTE 'CREATE INDEX IF NOT EXISTS app_lm_apollo_companies_name_lower_idx
                         ON app_lm_apollo_companies (lower(company_name))';
        ELSE
            RAISE NOTICE 'app_lm_apollo_companies_name_lower_idx was not created: this role does not own the universe.';
        END IF;
    END IF;
END $$;

--    app_lm_companies is the retired brightdata copy. Nothing has read it since the Apollo universe
--    replaced it and no script refills it — sync-companies.sh is deleted. The table is deliberately
--    left in place rather than dropped; this keeps it locked down for as long as it sits there.
DO $$
BEGIN
    IF to_regclass('public.app_lm_companies') IS NOT NULL THEN
        EXECUTE 'ALTER TABLE app_lm_companies OWNER TO postgres';
        EXECUTE 'ALTER SEQUENCE app_lm_companies_id_seq OWNER TO postgres';
        EXECUTE format('REVOKE ALL    ON app_lm_companies FROM %I', current_setting('harden.app_role'));
        EXECUTE format('GRANT  SELECT ON app_lm_companies TO   %I', current_setting('harden.app_role'));
    END IF;
END $$;

--    app_lm_user_platform_role (V57) says who is a LightMove super admin. grant-platform-role.sh writes
--    it; the application only reads it. Same reasoning and the same ownership rule as the universe
--    above: while lm_app owns the table, read-only is a claim and not a control, so reassign it where
--    this role can and say so where it cannot. Run grant-platform-role.sh as its owner afterwards.
DO $$
DECLARE
    current_owner text;
BEGIN
    IF to_regclass('public.app_lm_user_platform_role') IS NOT NULL THEN
        SELECT pg_get_userbyid(relowner) INTO current_owner
        FROM pg_class WHERE oid = 'public.app_lm_user_platform_role'::regclass;

        IF current_owner <> 'postgres' THEN
            IF pg_has_role(current_user, current_owner, 'USAGE') THEN
                EXECUTE 'ALTER TABLE app_lm_user_platform_role OWNER TO postgres';
            ELSE
                RAISE NOTICE 'app_lm_user_platform_role is owned by % and this role cannot reassign it, so read-only is not yet enforced: until this file is re-run as postgres, the app role as owner could still write the table.', current_owner;
            END IF;
        END IF;

        EXECUTE format('REVOKE ALL    ON app_lm_user_platform_role FROM %I', current_setting('harden.app_role'));
        EXECUTE format('GRANT  SELECT ON app_lm_user_platform_role TO   %I', current_setting('harden.app_role'));
    END IF;
END $$;

-- 4. No CREATE on the public schema: the app reads and writes, migrations are what change shape.
--    (Flyway needs this back during a deploy — see the note at the foot of this file.)
REVOKE CREATE ON SCHEMA public FROM :"app_role";

-- 5. Nobody but the owner should reach this database.
REVOKE ALL ON DATABASE :"db_name" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"db_name" TO :"app_role";

-- ─────────────────────────────────────────────────────────────────────────────
-- Deploy note
--
-- Step 4 means lm_app can no longer run Flyway. That is deliberate: the role your application uses
-- at runtime should not be able to reshape the schema. Give migrations their own role —
--
--   CREATE ROLE lm_migrate LOGIN PASSWORD '...';
--   GRANT CREATE ON SCHEMA public TO lm_migrate;
--
-- — point Flyway at lm_migrate in CI, and leave lm_app for the running service. Until that split
-- exists, skip step 4 or the next `mvnw spring-boot:run` will fail at startup.
--
-- Step 5 also removes lm_app's TEMPORARY privilege on the database, which it inherited from PUBLIC.
-- Nothing in the application wants a temp table. The company-universe sync did, which is one of the
-- reasons it connected as postgres — that script is gone now, and the Apollo universe is loaded out of
-- band by the pipeline rather than by anything in this repo.
-- ─────────────────────────────────────────────────────────────────────────────
