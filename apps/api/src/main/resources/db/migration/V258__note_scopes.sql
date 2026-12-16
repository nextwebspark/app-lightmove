-- notes:read and notes:write on the public API and MCP (docs/architecture/api-mcp-write-access-plan.md, increment 13):
-- the notes on a position's companies and executives, read and added. Notes are staff work and personal data, so
-- neither is implied by any other scope. A key's alone: OAuth clients keep V217's list.
ALTER TABLE app_lm_api_key DROP CONSTRAINT app_lm_api_key_scopes_chk;
ALTER TABLE app_lm_api_key ADD CONSTRAINT app_lm_api_key_scopes_chk CHECK (
    jsonb_typeof(scopes) = 'array'
    AND jsonb_array_length(scopes) > 0
    AND scopes <@ '["projects:read", "companies:read", "candidates:read", "candidates.contacts:read",
                     "candidates.compensation:read", "candidates.demographics:read", "projects:write",
                     "candidates:write", "companies:write", "tasks:read", "tasks:write", "documents:read",
                     "documents:write", "notes:read", "notes:write", "mcp:use"]'::jsonb);
