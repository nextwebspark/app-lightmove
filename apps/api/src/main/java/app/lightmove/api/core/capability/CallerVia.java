package app.lightmove.api.core.capability;

/** Which credential a capability call came with, as the audit line and the workspace's write policy read it. */
public enum CallerVia {

    API_KEY_PERSONAL(CapabilitySurface.PUBLIC_API),
    API_KEY_SERVICE(CapabilitySurface.PUBLIC_API),
    MCP_OAUTH(CapabilitySurface.MCP),
    MCP_API_KEY(CapabilitySurface.MCP);

    private final CapabilitySurface surface;

    CallerVia(CapabilitySurface surface) {
        this.surface = surface;
    }

    public CapabilitySurface surface() {
        return surface;
    }
}
