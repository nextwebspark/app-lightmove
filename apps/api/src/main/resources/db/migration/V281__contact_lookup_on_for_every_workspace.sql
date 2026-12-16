-- Contact lookup on for every workspace (2026-12-07): any admin's earlier switch-off is undone; the column default stays true.
UPDATE app_lm_workspace SET contact_lookup_enabled = true WHERE NOT contact_lookup_enabled;
