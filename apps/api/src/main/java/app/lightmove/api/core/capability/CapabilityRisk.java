package app.lightmove.api.core.capability;

/**
 * What a capability does to the workspace, which decides how a caller may reach it. A hint to an MCP client is drawn
 * from it; the decision is never the client's.
 */
public enum CapabilityRisk {

    READ(false, true, false),

    /** Adds something and changes nothing already there. */
    ADDITIVE(true, false, false),

    /** Changes a value in place; asking twice leaves the same result. */
    UPDATE(true, true, true),

    /** Removes something; asks for the target's current version, so a stale view cannot remove what moved since. */
    DESTRUCTIVE(true, true, true);

    private final boolean writes;
    private final boolean idempotent;
    private final boolean destructive;

    CapabilityRisk(boolean writes, boolean idempotent, boolean destructive) {
        this.writes = writes;
        this.idempotent = idempotent;
        this.destructive = destructive;
    }

    public boolean writes() {
        return writes;
    }

    public boolean idempotent() {
        return idempotent;
    }

    /** The MCP spec's {@code destructiveHint}: false only where a call can add and never overwrite. */
    public boolean destructive() {
        return destructive;
    }
}
