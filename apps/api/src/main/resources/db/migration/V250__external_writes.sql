-- The first writes through the public API and MCP (docs/architecture/api-mcp-write-access-plan.md).
--
-- Two write scopes, a key's alone: candidates:write (an executive's status and stage) and companies:write (a company's
-- stage). A write brings its read, which the application stores beside it. OAuth clients keep V217's read-only list
-- until the consent screen offers writes, and a workspace key holds no write until it acts as a service account.
ALTER TABLE app_lm_api_key DROP CONSTRAINT app_lm_api_key_scopes_chk;
ALTER TABLE app_lm_api_key ADD CONSTRAINT app_lm_api_key_scopes_chk CHECK (
    jsonb_typeof(scopes) = 'array'
    AND jsonb_array_length(scopes) > 0
    AND scopes <@ '["projects:read", "companies:read", "candidates:read", "candidates.contacts:read",
                     "candidates.compensation:read", "candidates.demographics:read", "candidates:write",
                     "companies:write", "mcp:use"]'::jsonb
    AND (kind = 'PERSONAL' OR NOT scopes ?| array['candidates:write', 'companies:write']));

-- Whether the workspace lets those writes in, one door at a time. Off for every workspace, existing and new: a key's
-- scope is its owner's choice, and this is the admin's.
ALTER TABLE app_lm_workspace
    ADD COLUMN public_api_writes_allowed boolean NOT NULL DEFAULT false,
    ADD COLUMN mcp_writes_allowed        boolean NOT NULL DEFAULT false;

COMMENT ON COLUMN app_lm_workspace.public_api_writes_allowed IS
    'Settings → API keys: whether personal keys holding a write scope may change data through the public API.';
COMMENT ON COLUMN app_lm_workspace.mcp_writes_allowed IS
    'Settings → API keys: whether AI apps connected over MCP may change data.';
