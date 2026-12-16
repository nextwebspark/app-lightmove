package app.lightmove.api.workspace.dto;

/** Whether the workspace lets data be changed through its members' API keys, and through connected AI apps. */
public record ExternalWritesResponse(boolean publicApi, boolean mcp) {}
