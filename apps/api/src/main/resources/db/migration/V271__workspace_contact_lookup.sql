-- #1480 (epic #1467, B13/B17): the admin's switch for the paid private email and phone lookup. On for every workspace,
-- existing and new. A UAE workspace reads it as off whatever it says here: the jurisdictions held off are a deployment
-- setting (lightmove.data-protection.contact-lookup-blocked-jurisdictions), applied when the switch is read.
ALTER TABLE app_lm_workspace
    ADD COLUMN contact_lookup_enabled boolean NOT NULL DEFAULT true;

COMMENT ON COLUMN app_lm_workspace.contact_lookup_enabled IS
    'Settings → Data & retention → Contact lookup (#1480): whether Find email and Find phone may run in this workspace.';
