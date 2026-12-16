package app.lightmove.api.core.capability;

import java.util.List;

/** One capability as {@code docs/public-api/capabilities.json} records it: what it is, and who may reach it how. */
public record CapabilityDescriptor(
        String name,
        String scope,
        String action,
        CapabilityRisk risk,
        List<CapabilitySurface> surfaces
) {}
