package app.lightmove.api.core.capability;

/** The doors a capability may be offered through. The SPA is none of them: it keeps its own controllers. */
public enum CapabilitySurface {
    PUBLIC_API,
    MCP
}
