package app.lightmove.api.core.security.dto;

/**
 * The data processing agreement the session's workspace has not accepted (#1332, B18), asked of a caller who may
 * accept it for the firm. The sheet sends the version back, so a tick names what was read.
 */
public record DpaUpdateResponse(String version, String url) {}
