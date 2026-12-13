package app.lightmove.api.enrichment.contact.dto;

/**
 * What the drawer offers. {@code offered}: this deployment can look contacts up at all. {@code enabled}: this workspace
 * may, so Find email and Find phone run.
 */
public record ContactLookupConfigResponse(boolean offered, boolean enabled) {}
