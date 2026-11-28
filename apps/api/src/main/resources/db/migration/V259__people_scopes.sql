-- people:read and people:write on the public API and MCP (docs/architecture/api-mcp-write-access-plan.md, increment
-- 14): the workspace's tags, and tagging the talent pool's people. A key's alone: OAuth clients keep V217's list.
ALTER TABLE app_lm_api_key DROP CONSTRAINT app_lm_api_key_scopes_chk;
ALTER TABLE app_lm_api_key ADD CONSTRAINT app_lm_api_key_scopes_chk CHECK (
    jsonb_typeof(scopes) = 'array'
    AND jsonb_array_length(scopes) > 0
    AND scopes <@ '["projects:read", "companies:read", "candidates:read", "candidates.contacts:read",
                     "candidates.compensation:read", "candidates.demographics:read", "projects:write",
                     "candidates:write", "companies:write", "tasks:read", "tasks:write", "documents:read",
                     "documents:write", "notes:read", "notes:write", "people:read", "people:write",
                     "mcp:use"]'::jsonb);
