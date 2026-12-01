-- V253's sweep reaches past row-level security into every workspace's idempotency records, and was left executable
-- by PUBLIC. Every cross-workspace SECURITY DEFINER function is its owner's alone, as V260's purge already is.
REVOKE ALL ON FUNCTION app_lm_purge_expired_idempotency_records(timestamptz) FROM PUBLIC;
