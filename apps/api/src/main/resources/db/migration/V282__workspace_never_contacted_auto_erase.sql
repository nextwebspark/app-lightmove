-- Erasing the never-contacted without review (#1490) is the admin's choice: off for every workspace, existing and new.
ALTER TABLE app_lm_workspace
    ADD COLUMN never_contacted_auto_erase boolean NOT NULL DEFAULT false;
